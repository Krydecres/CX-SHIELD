package com.cxshield.backend.pos;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.BranchAccessGuard;
import com.cxshield.backend.pos.PosIntegrationRepository.IntegrationRow;
import com.cxshield.backend.pos.PosSurveyRepository.BillRow;
import com.cxshield.backend.pos.PosSurveyRepository.BrandRow;
import com.cxshield.backend.pos.PosSurveyRepository.SettingsRow;
import com.cxshield.backend.pos.PosSurveyRepository.TransactionRef;

/**
 * Khảo sát sau thanh toán (E10.2): QR động in trên bill và tin Zalo ZNS (dự phòng SMS) gửi khi hoá đơn từ POS
 * về hệ thống.
 * <ul>
 * <li>QR trên bill trỏ tới {@code {FRONTEND_URL}/s/{bill_prefix}.{mã hoá đơn}}. Mẫu in của POS chỉ cần chèn biến mã
 * hoá đơn; khách quét thì phiên khảo sát gắn với hoá đơn đó.</li>
 * <li>Tin ZNS đưa vào hàng đợi {@code outbound_messages}; bộ hẹn giờ của E9.1 gửi qua nhà cung cấp thật khi có khoá
 * (ZALO_ZNS_TOKEN / ZALO_ZNS_TEMPLATE_ID), thất bại thì chuyển SMS nếu bật dự phòng.</li>
 * </ul>
 */
@Service
public class PosSurveyService {

	public static final List<String> MODES = List.of("NONE", "BILL_QR", "ZNS", "BOTH");
	static final String DEFAULT_TEMPLATE = "{brand} cảm ơn bạn đã ghé {branch}. Mời bạn đánh giá trải nghiệm "
			+ "(hoá đơn {invoice}): {link}";
	static final String DENIED = "Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được cấu hình khảo sát sau thanh toán.";
	private static final String ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789";
	private static final Logger log = LoggerFactory.getLogger(PosSurveyService.class);

	private final BranchAccessGuard guard;
	private final PosIntegrationRepository integrationRepository;
	private final PosSurveyRepository repository;
	private final String frontendUrl;
	private final boolean znsConfigured;
	private final boolean smsConfigured;
	private final SecureRandom random;
	private final Clock clock;

	@Autowired
	public PosSurveyService(BranchAccessGuard guard, PosIntegrationRepository integrationRepository,
			PosSurveyRepository repository, @Value("${cxshield.frontend.url:http://localhost:3000}") String frontendUrl,
			@Value("${cxshield.messaging.zalo-zns-token:}") String znsToken,
			@Value("${cxshield.messaging.zalo-zns-template-id:}") String znsTemplateId,
			@Value("${cxshield.messaging.sms-api-key:}") String smsKey,
			@Value("${cxshield.messaging.sms-api-url:}") String smsUrl) {
		this(guard, integrationRepository, repository, frontendUrl, !blank(znsToken) && !blank(znsTemplateId),
				!blank(smsKey) && !blank(smsUrl), new SecureRandom(), Clock.systemUTC());
	}

	PosSurveyService(BranchAccessGuard guard, PosIntegrationRepository integrationRepository,
			PosSurveyRepository repository, String frontendUrl, boolean znsConfigured, boolean smsConfigured,
			SecureRandom random, Clock clock) {
		this.guard = guard;
		this.integrationRepository = integrationRepository;
		this.repository = repository;
		this.frontendUrl = frontendUrl == null ? "" : frontendUrl.replaceAll("/+$", "");
		this.znsConfigured = znsConfigured;
		this.smsConfigured = smsConfigured;
		this.random = random;
		this.clock = clock;
	}

	// ------------------------------------------------------------------ DTO

	public record SurveySettingsRequest(String surveyMode, Integer delayMinutes, Boolean smsFallback,
			String messageTemplate) {
	}

	public record SurveySettingsResponse(String surveyMode, int delayMinutes, boolean smsFallback,
			String messageTemplate, String billUrlPattern, String sampleInvoiceCode, String sampleUrl,
			boolean znsConfigured, boolean smsConfigured) {
	}

	/** Phiên khảo sát mở từ QR trên bill. */
	public record BillSession(UUID businessId, UUID branchId, UUID qrCodeId, String qrCode, UUID transactionId,
			String tableCode) {
	}

	// ------------------------------------------------------------------ Cấu hình (D5-08)

	public SurveySettingsResponse get(String token, UUID userId, UUID businessId, UUID branchId, UUID integrationId) {
		guard.requireManager(token, userId, businessId, branchId, DENIED);
		IntegrationRow integration = requireIntegration(branchId, integrationId);
		return response(ensureSettings(integration), integration);
	}

	public SurveySettingsResponse save(String token, UUID userId, UUID businessId, UUID branchId, UUID integrationId,
			SurveySettingsRequest request) {
		guard.requireManager(token, userId, businessId, branchId, DENIED);
		IntegrationRow integration = requireIntegration(branchId, integrationId);
		ensureSettings(integration);
		if (request == null) {
			throw ApiException.badRequest("POS_SURVEY_INVALID", "Thiếu cấu hình khảo sát.");
		}
		String mode = request.surveyMode() == null ? "" : request.surveyMode().trim().toUpperCase(Locale.ROOT);
		if (!MODES.contains(mode)) {
			throw ApiException.badRequest("POS_SURVEY_MODE_INVALID", "Hình thức khảo sát không hợp lệ.");
		}
		int delay = request.delayMinutes() == null ? 0 : request.delayMinutes();
		if (delay < 0 || delay > 1440) {
			throw ApiException.badRequest("POS_SURVEY_DELAY_INVALID", "Thời gian chờ gửi tin từ 0 đến 1440 phút.");
		}
		String template = request.messageTemplate() == null ? null : request.messageTemplate().trim();
		if (template != null && !template.isEmpty()) {
			if (!template.contains("{link}")) {
				throw ApiException.badRequest("POS_SURVEY_TEMPLATE_INVALID",
						"Nội dung tin phải có {link} để khách mở được khảo sát.");
			}
			if (template.length() > 500) {
				throw ApiException.badRequest("POS_SURVEY_TEMPLATE_INVALID", "Nội dung tin tối đa 500 ký tự.");
			}
		}
		Map<String, Object> columns = new LinkedHashMap<>();
		columns.put("survey_mode", mode);
		columns.put("delay_minutes", delay);
		columns.put("sms_fallback", request.smsFallback() == null || request.smsFallback());
		columns.put("message_template", template == null || template.isEmpty() ? null : template);
		columns.put("updated_at", clock.instant());
		repository.updateSettings(integrationId, columns);
		return response(repository.findSettings(integrationId).orElseThrow(), integration);
	}

	SettingsRow ensureSettings(IntegrationRow integration) {
		Optional<SettingsRow> existing = repository.findSettings(integration.id());
		if (existing.isPresent()) {
			return existing.get();
		}
		String prefix = randomPrefix();
		UUID qrId = repository.createBillQrCode(integration.branchId(), "bill-" + prefix,
				"Hoá đơn POS · " + (integration.connectionName() == null ? integration.provider() : integration.connectionName()));
		Map<String, Object> columns = new LinkedHashMap<>();
		columns.put("integration_id", integration.id());
		columns.put("bill_prefix", prefix);
		columns.put("bill_qr_code_id", qrId);
		repository.insertSettings(columns);
		return repository.findSettings(integration.id())
			.orElse(new SettingsRow(integration.id(), "BILL_QR", 0, true, null, prefix, qrId));
	}

	private SurveySettingsResponse response(SettingsRow row, IntegrationRow integration) {
		String sample = integrationRepository.findTransactions(integration.id(), 1).stream()
			.findFirst()
			.map(PosIntegrationRepository.TransactionRow::invoiceCode)
			.orElse("HD000001");
		return new SurveySettingsResponse(row.surveyMode(), row.delayMinutes(), row.smsFallback(),
				row.messageTemplate() == null ? DEFAULT_TEMPLATE : row.messageTemplate(),
				frontendUrl + "/s/" + row.billPrefix() + ".{MÃ_HOÁ_ĐƠN}", sample, billUrl(row.billPrefix(), sample),
				znsConfigured, smsConfigured);
	}

	String billUrl(String prefix, String invoiceCode) {
		return frontendUrl + "/s/" + prefix + "." + URLEncoder.encode(invoiceCode, StandardCharsets.UTF_8);
	}

	// ------------------------------------------------------------------ Hoá đơn mới từ POS

	/**
	 * Gọi sau khi lưu một hoá đơn: nếu bật ZNS và hoá đơn có SĐT khách thì đưa tin khảo sát vào hàng đợi (mỗi hoá đơn
	 * chỉ một lần). Lỗi ở đây không chặn việc nhận hoá đơn.
	 */
	public void onInvoiceSaved(IntegrationRow integration, String invoiceCode, String customerPhone,
			String customerName, Instant paidAt) {
		try {
			SettingsRow settings = ensureSettings(integration);
			if (!"ZNS".equals(settings.surveyMode()) && !"BOTH".equals(settings.surveyMode())) {
				return;
			}
			if (customerPhone == null || customerPhone.isBlank()) {
				return;
			}
			TransactionRef tx = repository.findTransaction(integration.id(), invoiceCode).orElse(null);
			if (tx == null || tx.surveyStatus() != null) {
				return;
			}
			Instant now = clock.instant();
			Instant base = paidAt == null || paidAt.isAfter(now) ? now : paidAt;
			Instant scheduled = base.plus(Duration.ofMinutes(settings.delayMinutes()));
			if (scheduled.isBefore(now)) {
				scheduled = now;
			}
			BrandRow brand = repository.findBrand(integration.id()).orElse(new BrandRow("", ""));
			String content = render(settings.messageTemplate() == null ? DEFAULT_TEMPLATE : settings.messageTemplate(),
					brand, customerName, invoiceCode, billUrl(settings.billPrefix(), invoiceCode));
			UUID customerId = repository.findOrCreateCustomer(integration.businessId(), customerPhone, customerName);
			repository.enqueueMessage(customerId, tx.id(), "ZALO", content, scheduled, settings.smsFallback());
			repository.markTransaction(tx.id(), "ZALO", "SCHEDULED");
		}
		catch (RuntimeException ex) {
			log.warn("Không lên lịch được tin khảo sát cho hoá đơn của kết nối {}: {}", integration.id(),
					ex.getClass().getSimpleName());
		}
	}

	static String render(String template, BrandRow brand, String customerName, String invoiceCode, String link) {
		return template.replace("{brand}", nz(brand.brandName()))
			.replace("{branch}", nz(brand.branchName()))
			.replace("{customer}", customerName == null || customerName.isBlank() ? "quý khách" : customerName)
			.replace("{invoice}", nz(invoiceCode))
			.replace("{link}", link)
			.replaceAll("\\s+", " ")
			.trim();
	}

	// ------------------------------------------------------------------ Khách quét QR trên bill

	/** Mã có dạng {@code prefix.mãHoáĐơn}; trả về rỗng nếu không phải mã bill hoặc kết nối đã tắt QR trên bill. */
	public Optional<BillSession> resolveBillCode(String code) {
		if (code == null) {
			return Optional.empty();
		}
		int dot = code.indexOf('.');
		if (dot < 4 || dot == code.length() - 1) {
			return Optional.empty();
		}
		String prefix = code.substring(0, dot).toLowerCase(Locale.ROOT);
		String invoice = code.substring(dot + 1);
		Optional<BillRow> bill = repository.findBill(prefix, invoice);
		if (bill.isEmpty() || bill.get().billQrCodeId() == null || "NONE".equals(bill.get().surveyMode())) {
			return Optional.empty();
		}
		BillRow row = bill.get();
		if (row.transactionId() != null) {
			try {
				repository.markTransaction(row.transactionId(), null, "OPENED");
			}
			catch (RuntimeException ex) {
				log.warn("Không cập nhật được trạng thái khảo sát hoá đơn: {}", ex.getClass().getSimpleName());
			}
		}
		return Optional.of(new BillSession(row.businessId(), row.branchId(), row.billQrCodeId(), row.qrCode(),
				row.transactionId(), row.tableCode()));
	}

	/** Khách đã chấm sao từ phiên gắn hoá đơn. */
	public void markRated(UUID transactionId) {
		try {
			repository.markTransaction(transactionId, null, "RATED");
		}
		catch (RuntimeException ex) {
			log.warn("Không cập nhật được trạng thái khảo sát hoá đơn: {}", ex.getClass().getSimpleName());
		}
	}

	// ------------------------------------------------------------------ Tiện ích

	private IntegrationRow requireIntegration(UUID branchId, UUID integrationId) {
		return integrationRepository.findById(branchId, integrationId)
			.orElseThrow(() -> ApiException.notFound("POS_INTEGRATION_NOT_FOUND", "Không tìm thấy kết nối POS."));
	}

	private String randomPrefix() {
		StringBuilder sb = new StringBuilder(8);
		for (int i = 0; i < 8; i++) {
			sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
		}
		return sb.toString();
	}

	private static boolean blank(String value) {
		return value == null || value.isBlank();
	}

	private static String nz(String value) {
		return value == null ? "" : value;
	}

}
