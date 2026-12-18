package com.cxshield.backend.urgent;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.BranchAccessGuard;
import com.cxshield.backend.urgent.UrgentAlertRepository.AlertRow;
import com.cxshield.backend.urgent.UrgentAlertRepository.FeedbackInfo;
import com.cxshield.backend.urgent.UrgentAlertRepository.SettingsRow;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Cảnh báo khẩn tại bàn (E26.2 · X4-03): khi khách bấm "yêu cầu gọi lại" hoặc chi nhánh vượt ngưỡng khủng hoảng,
 * gửi SMS Flash (hiện ngay trên màn hình điện thoại) và / hoặc gọi điện tới số của quản lý. Mỗi lần gửi ghi một
 * dòng notifications (type URGENT_SMS_FLASH / URGENT_CALL); nhân viên xác nhận đã xử lý trên X4-03 (URGENT_ACK).
 */
@Service
public class UrgentAlertService {

	static final String DENIED = "Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được cấu hình cảnh báo khẩn.";
	static final int MAX_PHONES = 5;
	private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM").withZone(VIETNAM);
	private static final Logger log = LoggerFactory.getLogger(UrgentAlertService.class);

	private final BranchAccessGuard guard;
	private final UrgentAlertRepository repository;
	private final UrgentMessenger messenger;
	private final Clock clock;

	@Autowired
	public UrgentAlertService(BranchAccessGuard guard, UrgentAlertRepository repository, UrgentMessenger messenger) {
		this(guard, repository, messenger, Clock.systemUTC());
	}

	UrgentAlertService(BranchAccessGuard guard, UrgentAlertRepository repository, UrgentMessenger messenger,
			Clock clock) {
		this.guard = guard;
		this.repository = repository;
		this.messenger = messenger;
		this.clock = clock;
	}

	// ------------------------------------------------------------------ DTO

	public record UrgentSettings(boolean enabled, List<String> phones, boolean smsFlash, boolean voiceCall,
			boolean onUrgentCallback, boolean onCrisis, boolean smsConfigured, boolean voiceConfigured) {
	}

	/**
	 * Dữ liệu chủ cơ sở gửi lên khi lưu cấu hình. Chỉ gồm các trường sửa được; {@code smsConfigured} và
	 * {@code voiceConfigured} do máy chủ tự tính nên không bắt buộc (gửi kèm cũng bị bỏ qua). Trường bỏ trống
	 * lấy giá trị mặc định như khi chi nhánh chưa cấu hình.
	 */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record UrgentSettingsRequest(Boolean enabled, List<String> phones, Boolean smsFlash, Boolean voiceCall,
			Boolean onUrgentCallback, Boolean onCrisis) {

		public UrgentSettings toSettings() {
			return new UrgentSettings(Boolean.TRUE.equals(enabled), phones == null ? List.of() : phones,
					smsFlash == null || smsFlash, Boolean.TRUE.equals(voiceCall),
					onUrgentCallback == null || onUrgentCallback, onCrisis == null || onCrisis, false, false);
		}
	}

	public record Delivery(String channel, String recipient, boolean sent, String error) {
	}

	public record UrgentAlert(UUID feedbackId, String customerPhone, String comment, boolean urgentCallback,
			boolean crisis, Integer starRating, String tableCode, Instant submittedAt, long sentCount,
			long failedCount, String errors, Instant acknowledgedAt, String acknowledgedBy) {
	}

	// ------------------------------------------------------------------ Cấu hình

	public UrgentSettings getSettings(String token, UUID userId, UUID businessId, UUID branchId) {
		guard.requireManager(token, userId, businessId, branchId, DENIED);
		return toSettings(repository.findSettings(branchId).orElse(null));
	}

	public UrgentSettings saveSettings(String token, UUID userId, UUID businessId, UUID branchId,
			UrgentSettings request) {
		guard.requireManager(token, userId, businessId, branchId, DENIED);
		if (request == null) {
			throw ApiException.badRequest("URGENT_INVALID", "Thiếu cấu hình cảnh báo khẩn.");
		}
		List<String> phones = normalizePhones(request.phones());
		if (request.enabled() && phones.isEmpty()) {
			throw ApiException.badRequest("URGENT_PHONE_REQUIRED", "Nhập ít nhất một số điện thoại nhận cảnh báo.");
		}
		if (request.enabled() && !request.smsFlash() && !request.voiceCall()) {
			throw ApiException.badRequest("URGENT_CHANNEL_REQUIRED", "Chọn SMS Flash, cuộc gọi hoặc cả hai.");
		}
		Map<String, Object> columns = new LinkedHashMap<>();
		columns.put("branch_id", branchId);
		columns.put("is_enabled", request.enabled());
		columns.put("phones", phones);
		columns.put("sms_flash", request.smsFlash());
		columns.put("voice_call", request.voiceCall());
		columns.put("on_urgent_callback", request.onUrgentCallback());
		columns.put("on_crisis", request.onCrisis());
		columns.put("updated_at", clock.instant());
		repository.saveSettings(columns);
		return toSettings(repository.findSettings(branchId).orElse(null));
	}

	/** Gửi thử tới các số đã lưu để kiểm tra nhà cung cấp. */
	public List<Delivery> test(String token, UUID userId, UUID businessId, UUID branchId) {
		guard.requireManager(token, userId, businessId, branchId, DENIED);
		SettingsRow settings = repository.findSettings(branchId)
			.orElseThrow(() -> ApiException.badRequest("URGENT_NOT_CONFIGURED", "Lưu cấu hình cảnh báo khẩn trước."));
		if (settings.phones() == null || settings.phones().isEmpty()) {
			throw ApiException.badRequest("URGENT_PHONE_REQUIRED", "Chưa có số điện thoại nhận cảnh báo.");
		}
		String text = "[CX-SHIELD] Tin thử cảnh báo khẩn. Hệ thống sẽ báo như thế này khi khách cần hỗ trợ gấp.";
		return send(settings, businessId, branchId, null, text, text);
	}

	private UrgentSettings toSettings(SettingsRow row) {
		if (row == null) {
			return new UrgentSettings(false, List.of(), true, false, true, true, messenger.smsConfigured(),
					messenger.voiceConfigured());
		}
		return new UrgentSettings(row.enabled(), row.phones() == null ? List.of() : row.phones(), row.smsFlash(),
				row.voiceCall(), row.onUrgentCallback(), row.onCrisis(), messenger.smsConfigured(),
				messenger.voiceConfigured());
	}

	static List<String> normalizePhones(List<String> raw) {
		LinkedHashSet<String> result = new LinkedHashSet<>();
		if (raw != null) {
			for (String value : raw) {
				if (value == null || value.isBlank()) {
					continue;
				}
				String digits = value.replaceAll("[\\s.\\-()]", "");
				if (digits.startsWith("+84")) {
					digits = "0" + digits.substring(3);
				}
				else if (digits.startsWith("84") && digits.length() == 11) {
					digits = "0" + digits.substring(2);
				}
				if (!digits.matches("0\\d{9}")) {
					throw ApiException.badRequest("URGENT_PHONE_INVALID", "Số điện thoại không hợp lệ: " + value);
				}
				result.add(digits);
			}
		}
		if (result.size() > MAX_PHONES) {
			throw ApiException.badRequest("URGENT_PHONE_LIMIT", "Tối đa " + MAX_PHONES + " số điện thoại.");
		}
		return new ArrayList<>(result);
	}

	// ------------------------------------------------------------------ Kích hoạt

	/**
	 * Gọi từ luồng cảnh báo góp ý (AlertDispatcher) khi khách yêu cầu gọi lại hoặc vượt ngưỡng khủng hoảng.
	 * Không ném lỗi ra ngoài.
	 */
	public void trigger(UUID feedbackId, boolean urgentCallback, boolean crisis) {
		try {
			if (!repository.isEnabled()) {
				return;
			}
			FeedbackInfo feedback = repository.findFeedback(feedbackId).orElse(null);
			if (feedback == null) {
				return;
			}
			SettingsRow settings = repository.findSettings(feedback.branchId()).orElse(null);
			if (settings == null || !settings.enabled() || settings.phones() == null || settings.phones().isEmpty()) {
				return;
			}
			boolean wanted = (urgentCallback && settings.onUrgentCallback()) || (crisis && settings.onCrisis());
			if (!wanted) {
				return;
			}
			send(settings, feedback.businessId(), feedback.branchId(), feedbackId, smsText(feedback, crisis),
					voiceText(feedback, crisis));
		}
		catch (RuntimeException ex) {
			log.error("Không gửi được cảnh báo khẩn cho góp ý {}: {}", feedbackId, ex.getClass().getSimpleName());
		}
	}

	static String smsText(FeedbackInfo f, boolean crisis) {
		StringBuilder text = new StringBuilder(crisis ? "[KHỦNG HOẢNG] " : "[KHẨN] ");
		text.append(f.urgentCallback() ? "Khách yêu cầu gọi lại" : "Góp ý tiêu cực");
		text.append(" tại ").append(f.branchName());
		if (f.tableCode() != null && !f.tableCode().isBlank()) {
			text.append(", bàn ").append(f.tableCode());
		}
		if (f.starRating() != null) {
			text.append(", ").append(f.starRating()).append(" sao");
		}
		if (f.customerPhone() != null) {
			text.append(". SĐT khách: ").append(f.customerPhone());
		}
		if (f.comment() != null && !f.comment().isBlank()) {
			String c = f.comment().trim();
			text.append(". \"").append(c.length() > 80 ? c.substring(0, 80) + "…" : c).append('"');
		}
		if (f.submittedAt() != null) {
			text.append(" (").append(TIME.format(f.submittedAt())).append(')');
		}
		return text.toString();
	}

	static String voiceText(FeedbackInfo f, boolean crisis) {
		String where = f.tableCode() == null || f.tableCode().isBlank() ? "" : " bàn " + f.tableCode();
		return "Cảnh báo " + (crisis ? "khủng hoảng" : "khẩn") + " từ CX SHIELD. "
				+ (f.urgentCallback() ? "Khách" + where + " yêu cầu gọi lại gấp" : "Có góp ý tiêu cực" + where)
				+ " tại chi nhánh " + f.branchName() + ". Vui lòng mở ứng dụng để xử lý.";
	}

	private List<Delivery> send(SettingsRow settings, UUID businessId, UUID branchId, UUID feedbackId, String sms,
			String voice) {
		List<Delivery> deliveries = new ArrayList<>();
		for (String phone : settings.phones()) {
			if (settings.smsFlash()) {
				deliveries.add(deliver(businessId, branchId, feedbackId, "URGENT_SMS_FLASH", phone, sms,
						() -> messenger.sendFlashSms(phone, sms)));
			}
			if (settings.voiceCall()) {
				deliveries.add(deliver(businessId, branchId, feedbackId, "URGENT_CALL", phone, voice,
						() -> messenger.call(phone, voice)));
			}
		}
		return deliveries;
	}

	private Delivery deliver(UUID businessId, UUID branchId, UUID feedbackId, String type, String phone,
			String content, Runnable action) {
		String error = null;
		try {
			action.run();
		}
		catch (UrgentMessenger.SendException ex) {
			error = ex.getMessage();
		}
		catch (RuntimeException ex) {
			error = "Lỗi hệ thống khi gửi.";
		}
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("business_id", businessId);
		values.put("branch_id", branchId);
		values.put("feedback_id", feedbackId);
		values.put("recipient", mask(phone));
		values.put("type", type);
		values.put("title", "URGENT_CALL".equals(type) ? "Cuộc gọi cảnh báo khẩn" : "SMS Flash cảnh báo khẩn");
		values.put("content", content);
		values.put("severity", 3);
		values.put("status", error == null ? "SENT" : "FAILED");
		if (error == null) {
			values.put("sent_at", clock.instant().toString());
		}
		else {
			values.put("error_message", error.length() > 300 ? error.substring(0, 300) : error);
		}
		try {
			repository.insertNotification(values);
		}
		catch (RuntimeException ex) {
			log.error("Không lưu được notifications cảnh báo khẩn: {}", ex.getClass().getSimpleName());
		}
		return new Delivery("URGENT_CALL".equals(type) ? "CALL" : "SMS_FLASH", mask(phone), error == null, error);
	}

	static String mask(String phone) {
		return phone == null || phone.length() < 7 ? "***" : phone.substring(0, 3) + "****" + phone.substring(phone.length() - 3);
	}

	// ------------------------------------------------------------------ X4-03

	public List<UrgentAlert> list(String token, UUID userId, UUID businessId, UUID branchId, boolean openOnly,
			int days) {
		guard.requireMember(token, userId, businessId, branchId);
		int window = Math.max(1, Math.min(days, 90));
		return repository.findAlerts(branchId, clock.instant().minus(Duration.ofDays(window)), openOnly, 100)
			.stream()
			.map(UrgentAlertService::toAlert)
			.toList();
	}

	public void acknowledge(String token, UUID userId, UUID businessId, UUID branchId, UUID feedbackId, String note) {
		guard.requireMember(token, userId, businessId, branchId);
		if (!repository.feedbackInBranch(feedbackId, branchId)) {
			throw ApiException.notFound("URGENT_NOT_FOUND", "Không tìm thấy cảnh báo khẩn.");
		}
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("business_id", businessId);
		values.put("branch_id", branchId);
		values.put("feedback_id", feedbackId);
		values.put("user_id", userId);
		// notifications.recipient bắt buộc (NOT NULL): ghi người xác nhận đã xử lý.
		values.put("recipient", userId.toString());
		values.put("type", "URGENT_ACK");
		values.put("title", "Đã xử lý cảnh báo khẩn");
		values.put("content", note == null || note.isBlank() ? "Đã liên hệ khách." : note.trim());
		values.put("severity", 1);
		values.put("status", "DELIVERED");
		values.put("read_at", clock.instant());
		repository.insertNotification(values);
	}

	private static UrgentAlert toAlert(AlertRow r) {
		return new UrgentAlert(r.feedbackId(), r.customerPhone(), r.comment(), r.urgentCallback(), r.crisis(),
				r.starRating(), r.tableCode(), r.submittedAt(), r.sentCount(), r.failedCount(), r.errors(),
				r.acknowledgedAt(), r.acknowledgedBy());
	}

}
