package com.cxshield.backend.pos;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.reward.LoyaltyAwardService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.shift.ShiftMatcher;
import com.cxshield.backend.pos.KiotVietClient.Credentials;
import com.cxshield.backend.pos.KiotVietClient.InvoicePage;
import com.cxshield.backend.pos.KiotVietClient.KiotVietException;
import com.cxshield.backend.pos.PosIntegrationRepository.IntegrationRow;
import com.cxshield.backend.pos.PosIntegrationRepository.TransactionRow;
import com.cxshield.backend.pos.PosPayloadMapper.ExtractResult;
import com.cxshield.backend.pos.PosPayloadMapper.PosInvoice;
import com.cxshield.backend.pos.dto.PosDtos.PosConnectionTestResponse;
import com.cxshield.backend.pos.dto.PosDtos.PosExternalBranch;
import com.cxshield.backend.pos.dto.PosDtos.PosIntegrationRequest;
import com.cxshield.backend.pos.dto.PosDtos.PosIntegrationResponse;
import com.cxshield.backend.pos.dto.PosDtos.PosIntegrationWithTokenResponse;
import com.cxshield.backend.pos.dto.PosDtos.PosProviderResponse;
import com.cxshield.backend.pos.dto.PosDtos.PosSyncResponse;
import com.cxshield.backend.pos.dto.PosDtos.PosTransactionResponse;
import com.cxshield.backend.webhook.WebhookSecretCipher;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Nghiệp vụ kết nối POS (E10.1 · SCRUM-284): cấu hình theo chi nhánh, cấp URL + mã webhook, nhận hoá đơn từ
 * webhook, kéo hoá đơn từ KiotViet và đăng ký webhook KiotViet.
 */
@Service
public class PosIntegrationService {

	static final String STATUS_PENDING = "PENDING";
	static final String STATUS_CONNECTED = "CONNECTED";
	static final String STATUS_ERROR = "ERROR";
	static final String STATUS_DISABLED = "DISABLED";

	static final String SOURCE_WEBHOOK = "WEBHOOK";
	static final String SOURCE_SYNC = "SYNC";
	static final String SOURCE_TEST = "TEST";

	static final String TOKEN_PREFIX = "cxpos_";
	static final String WEBHOOK_PATH = "/api/v1/public/pos/webhooks/";

	private static final Logger log = LoggerFactory.getLogger(PosIntegrationService.class);
	private static final ObjectMapper JSON = new ObjectMapper();
	private static final Set<String> WRITE_ROLES = Set.of("OWNER", "BRANCH_MANAGER");
	private static final int MAX_SYNC_PAGES = 20;
	private static final int MAX_MESSAGES = 10;
	private static final int MAX_CUSTOMER_LOOKUPS = 20;

	private final AccountRepository accountRepository;
	private final PosIntegrationRepository repository;
	private final KiotVietClient kiotVietClient;
	private final WebhookSecretCipher cipher;
	private final AuditLogService auditLogService;
	private final String publicBaseUrl;
	private final Duration initialSyncWindow;
	private final SecureRandom secureRandom;
	private final Clock clock;

	private PosSurveyService surveyService;
	private LoyaltyAwardService loyaltyAwardService;

	/** SCRUM-285: lên lịch tin khảo sát sau thanh toán; không bắt buộc để test đơn vị không cần. */
	@Autowired(required = false)
	void setSurveyService(PosSurveyService surveyService) {
		this.surveyService = surveyService;
	}

	@Autowired(required = false)
	void setLoyaltyAwardService(LoyaltyAwardService loyaltyAwardService) {
		this.loyaltyAwardService = loyaltyAwardService;
	}

	@Autowired
	public PosIntegrationService(AccountRepository accountRepository, PosIntegrationRepository repository,
			KiotVietClient kiotVietClient, WebhookSecretCipher cipher,
			@Autowired(required = false) AuditLogService auditLogService,
			@Value("${cxshield.pos.public-base-url:http://localhost:8080}") String publicBaseUrl,
			@Value("${cxshield.pos.initial-sync-hours:24}") long initialSyncHours) {
		this(accountRepository, repository, kiotVietClient, cipher, auditLogService, publicBaseUrl,
				Duration.ofHours(Math.max(1, initialSyncHours)), new SecureRandom(), Clock.systemUTC());
	}

	PosIntegrationService(AccountRepository accountRepository, PosIntegrationRepository repository,
			KiotVietClient kiotVietClient, WebhookSecretCipher cipher, AuditLogService auditLogService,
			String publicBaseUrl, Duration initialSyncWindow, SecureRandom secureRandom, Clock clock) {
		this.accountRepository = accountRepository;
		this.repository = repository;
		this.kiotVietClient = kiotVietClient;
		this.cipher = cipher;
		this.auditLogService = auditLogService;
		this.publicBaseUrl = trimTrailingSlash(publicBaseUrl);
		this.initialSyncWindow = initialSyncWindow;
		this.secureRandom = secureRandom;
		this.clock = clock;
	}

	// ------------------------------------------------------------------ Danh mục

	public List<PosProviderResponse> providers() {
		return Arrays.stream(PosProvider.values())
				.map(p -> new PosProviderResponse(p.name(), p.label(), p.supportsApi(), p.defaultMapping()))
				.toList();
	}

	// ------------------------------------------------------------------ Quản trị (OWNER / BRANCH_MANAGER)

	public List<PosIntegrationResponse> list(String token, UUID userId, UUID businessId, UUID branchId) {
		authorize(token, userId, businessId, branchId);
		return repository.findByBranch(branchId).stream().map(this::toResponse).toList();
	}

	public PosIntegrationWithTokenResponse create(String token, UUID userId, UUID businessId, UUID branchId,
			PosIntegrationRequest request) {
		authorize(token, userId, businessId, branchId);
		PosProvider provider = PosProvider.parse(request.provider());
		validateApiFields(provider, request, true);
		String inboundToken = newInboundToken();
		Map<String, Object> columns = new LinkedHashMap<>();
		columns.put("branch_id", branchId);
		columns.put("provider", provider.name());
		columns.put("connection_name", blankToNull(request.connectionName()) == null ? provider.label()
				: request.connectionName().trim());
		columns.put("client_id", blankToNull(request.clientId()));
		columns.put("client_secret", cipher.encrypt(blankToNull(request.clientSecret())));
		columns.put("external_account", blankToNull(request.externalAccount()));
		columns.put("external_branch_id", blankToNull(request.externalBranchId()));
		columns.put("field_mapping", normalizeMapping(provider, request.fieldMapping()));
		columns.put("status", Boolean.FALSE.equals(request.enabled()) ? STATUS_DISABLED : STATUS_PENDING);
		columns.put("inbound_token_hash", sha256Hex(inboundToken));
		columns.put("inbound_token_prefix", inboundToken.substring(0, 14));
		columns.put("webhook_url", webhookUrlTemplate());
		IntegrationRow created = repository.insert(columns);
		audit(token, userId, businessId, "CREATE", created.id(), null, auditSnapshot(created));
		return new PosIntegrationWithTokenResponse(toResponse(created), inboundToken, webhookUrl(inboundToken));
	}

	public PosIntegrationResponse update(String token, UUID userId, UUID businessId, UUID branchId,
			UUID integrationId, PosIntegrationRequest request) {
		authorize(token, userId, businessId, branchId);
		IntegrationRow existing = require(branchId, integrationId);
		PosProvider provider = PosProvider.parse(request.provider());
		boolean keepSecret = blankToNull(request.clientSecret()) == null && existing.clientSecret() != null;
		validateApiFields(provider, request, !keepSecret);
		Map<String, Object> columns = new LinkedHashMap<>();
		columns.put("provider", provider.name());
		columns.put("connection_name", blankToNull(request.connectionName()) == null ? provider.label()
				: request.connectionName().trim());
		columns.put("client_id", blankToNull(request.clientId()));
		if (!keepSecret) {
			columns.put("client_secret", cipher.encrypt(blankToNull(request.clientSecret())));
		}
		columns.put("external_account", blankToNull(request.externalAccount()));
		columns.put("external_branch_id", blankToNull(request.externalBranchId()));
		columns.put("field_mapping", normalizeMapping(provider, request.fieldMapping()));
		if (Boolean.FALSE.equals(request.enabled())) {
			columns.put("status", STATUS_DISABLED);
		}
		else if (STATUS_DISABLED.equals(existing.status()) || !existing.provider().equals(provider.name())) {
			columns.put("status", STATUS_PENDING);
		}
		repository.update(integrationId, columns);
		IntegrationRow updated = require(branchId, integrationId);
		audit(token, userId, businessId, "UPDATE", integrationId, auditSnapshot(existing), auditSnapshot(updated));
		return toResponse(updated);
	}

	public void delete(String token, UUID userId, UUID businessId, UUID branchId, UUID integrationId) {
		authorize(token, userId, businessId, branchId);
		IntegrationRow existing = require(branchId, integrationId);
		if (existing.externalWebhookId() != null && credentials(existing).isPresent()) {
			try {
				kiotVietClient.deleteWebhook(credentials(existing).get(), existing.externalWebhookId());
			}
			catch (KiotVietException ex) {
				log.warn("Không huỷ được webhook KiotViet {} khi xoá kết nối {}: {}", existing.externalWebhookId(),
						integrationId, ex.getMessage());
			}
		}
		repository.delete(branchId, integrationId);
		audit(token, userId, businessId, "DELETE", integrationId, auditSnapshot(existing), null);
	}

	/** Cấp lại mã webhook: mã cũ hết hiệu lực ngay; nếu đã đăng ký webhook KiotViet thì phải đăng ký lại. */
	public PosIntegrationWithTokenResponse regenerateToken(String token, UUID userId, UUID businessId, UUID branchId,
			UUID integrationId) {
		authorize(token, userId, businessId, branchId);
		IntegrationRow existing = require(branchId, integrationId);
		String inboundToken = newInboundToken();
		Map<String, Object> columns = new LinkedHashMap<>();
		columns.put("inbound_token_hash", sha256Hex(inboundToken));
		columns.put("inbound_token_prefix", inboundToken.substring(0, 14));
		columns.put("webhook_url", webhookUrlTemplate());
		repository.update(integrationId, columns);
		audit(token, userId, businessId, "REGENERATE_TOKEN", integrationId, null, null);
		IntegrationRow updated = require(branchId, integrationId);
		if (existing.externalWebhookId() != null) {
			try {
				registerWebhookInternal(updated, inboundToken);
				updated = require(branchId, integrationId);
			}
			catch (ApiException | KiotVietException ex) {
				repository.update(integrationId, Map.of("last_error",
						"Đã cấp mã mới nhưng chưa đăng ký lại webhook KiotViet: " + ex.getMessage()));
				updated = require(branchId, integrationId);
			}
		}
		return new PosIntegrationWithTokenResponse(toResponse(updated), inboundToken, webhookUrl(inboundToken));
	}

	public PosConnectionTestResponse testConnection(String token, UUID userId, UUID businessId, UUID branchId,
			UUID integrationId) {
		authorize(token, userId, businessId, branchId);
		IntegrationRow integration = require(branchId, integrationId);
		PosProvider provider = PosProvider.parse(integration.provider());
		if (!provider.supportsApi()) {
			return new PosConnectionTestResponse(true, provider.label()
					+ " không có API kéo dữ liệu: cấu hình POS gửi webhook tới URL của kết nối này.", List.of());
		}
		Credentials credentials = credentials(integration).orElseThrow(() -> ApiException.badRequest(
				"POS_CREDENTIALS_MISSING", "Thiếu tên gian hàng, Client ID hoặc Client Secret của KiotViet."));
		try {
			List<PosExternalBranch> branches = kiotVietClient.listBranches(credentials).stream()
					.map(b -> new PosExternalBranch(b.id(), b.name()))
					.toList();
			repository.update(integrationId, Map.of("status", STATUS_CONNECTED, "last_error", "",
					"last_connected_at", clock.instant()));
			return new PosConnectionTestResponse(true,
					"Kết nối KiotViet thành công, tìm thấy " + branches.size() + " chi nhánh.", branches);
		}
		catch (KiotVietException ex) {
			repository.update(integrationId, Map.of("status", STATUS_ERROR, "last_error", ex.getMessage()));
			return new PosConnectionTestResponse(false, ex.getMessage(), List.of());
		}
	}

	public PosSyncResponse syncNow(String token, UUID userId, UUID businessId, UUID branchId, UUID integrationId) {
		authorize(token, userId, businessId, branchId);
		IntegrationRow integration = require(branchId, integrationId);
		if (STATUS_DISABLED.equals(integration.status())) {
			throw ApiException.badRequest("POS_DISABLED", "Kết nối đang tắt, bật lại trước khi đồng bộ.");
		}
		return sync(integration);
	}

	/** Đăng ký webhook invoice.update trên KiotViet trỏ về URL công khai của hệ thống. */
	public PosIntegrationWithTokenResponse registerWebhook(String token, UUID userId, UUID businessId,
			UUID branchId, UUID integrationId) {
		authorize(token, userId, businessId, branchId);
		IntegrationRow integration = require(branchId, integrationId);
		// Mã webhook chỉ lưu dạng băm, nên cấp mã mới để gửi kèm URL cho KiotViet.
		String inboundToken = newInboundToken();
		repository.update(integrationId, Map.of("inbound_token_hash", sha256Hex(inboundToken),
				"inbound_token_prefix", inboundToken.substring(0, 14), "webhook_url", webhookUrlTemplate()));
		IntegrationRow refreshed = require(branchId, integrationId);
		try {
			registerWebhookInternal(refreshed, inboundToken);
		}
		catch (KiotVietException ex) {
			repository.update(integrationId, Map.of("status", STATUS_ERROR, "last_error", ex.getMessage()));
			throw new ApiException(HttpStatus.BAD_GATEWAY, "KIOTVIET_ERROR", ex.getMessage());
		}
		audit(token, userId, businessId, "REGISTER_WEBHOOK", integrationId, null, null);
		return new PosIntegrationWithTokenResponse(toResponse(require(branchId, integrationId)), inboundToken,
				webhookUrl(inboundToken));
	}

	/** Tạo một hoá đơn thử (nguồn TEST) để kiểm tra luồng lưu và hiển thị. */
	public PosTransactionResponse createTestInvoice(String token, UUID userId, UUID businessId, UUID branchId,
			UUID integrationId) {
		authorize(token, userId, businessId, branchId);
		IntegrationRow integration = require(branchId, integrationId);
		Instant now = clock.instant();
		String code = "TEST-" + now.toEpochMilli();
		PosInvoice invoice = new PosInvoice(code, code, "BAN-01", now, 150_000, null, "Khách thử", null, null,
				JSON.createObjectNode().put("note", "Hoá đơn thử tạo từ màn D5-08"));
		saveInvoice(integration, invoice, SOURCE_TEST);
		repository.update(integrationId, Map.of("last_connected_at", now));
		return repository.findTransactions(integrationId, 50).stream()
				.filter(row -> code.equals(row.invoiceCode()))
				.findFirst()
				.map(PosIntegrationService::toTransactionResponse)
				.orElseThrow(() -> new IllegalStateException("Không đọc lại được hoá đơn thử."));
	}

	public List<PosTransactionResponse> listTransactions(String token, UUID userId, UUID businessId, UUID branchId,
			UUID integrationId, int limit) {
		authorize(token, userId, businessId, branchId);
		require(branchId, integrationId);
		int safeLimit = Math.max(1, Math.min(limit, 200));
		return repository.findTransactions(integrationId, safeLimit).stream()
				.map(PosIntegrationService::toTransactionResponse)
				.toList();
	}

	// ------------------------------------------------------------------ Webhook công khai

	/** Kết quả xử lý webhook: mã HTTP trả cho POS và nội dung. */
	public record WebhookResult(int httpStatus, Map<String, Object> body) {
	}

	public WebhookResult handleWebhook(String inboundToken, String signatureHeader, String rawBody) {
		if (inboundToken == null || inboundToken.isBlank()) {
			return new WebhookResult(401, Map.of("code", "POS_TOKEN_MISSING", "message", "Thiếu mã webhook."));
		}
		Optional<IntegrationRow> found = repository.findByInboundTokenHash(sha256Hex(inboundToken.trim()));
		if (found.isEmpty()) {
			return new WebhookResult(401, Map.of("code", "POS_TOKEN_INVALID", "message", "Mã webhook không hợp lệ."));
		}
		IntegrationRow integration = found.get();
		if (STATUS_DISABLED.equals(integration.status())) {
			return new WebhookResult(403, Map.of("code", "POS_DISABLED", "message", "Kết nối POS đang tắt."));
		}
		if (!signatureValid(integration, signatureHeader, rawBody)) {
			return new WebhookResult(401,
					Map.of("code", "POS_SIGNATURE_INVALID", "message", "Chữ ký webhook không hợp lệ."));
		}
		JsonNode root;
		try {
			root = JSON.readTree(rawBody == null ? "" : rawBody);
		}
		catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
			return new WebhookResult(422, Map.of("code", "POS_PAYLOAD_INVALID", "message", "Nội dung không phải JSON."));
		}
		Instant now = clock.instant();
		ExtractResult extracted = PosPayloadMapper.extract(root, effectiveMapping(integration), now);
		Counter counter = new Counter();
		counter.skipped.addAll(extracted.skipped());
		LookupBudget lookups = new LookupBudget();
		for (PosInvoice invoice : extracted.invoices()) {
			saveFiltered(integration, invoice, SOURCE_WEBHOOK, counter, lookups);
		}
		Map<String, Object> update = new HashMap<>();
		update.put("last_connected_at", now);
		update.put("status", STATUS_CONNECTED);
		update.put("last_error", "");
		repository.update(integration.id(), update);
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("received", extracted.invoices().size() + extracted.skipped().size());
		body.put("saved", counter.saved);
		body.put("skipped", counter.skipped.size());
		body.put("messages", limit(counter.skipped));
		return new WebhookResult(200, body);
	}

	// ------------------------------------------------------------------ Đồng bộ định kỳ

	/** Job gọi: đồng bộ mọi kết nối KiotViet đủ thông tin. Lỗi từng kết nối không làm dừng job. */
	public int syncAllKiotViet() {
		int synced = 0;
		for (IntegrationRow integration : repository.findSyncable(PosProvider.KIOTVIET.name())) {
			try {
				sync(integration);
				synced++;
			}
			catch (RuntimeException ex) {
				log.warn("Đồng bộ POS {} thất bại: {}", integration.id(), ex.getMessage());
			}
		}
		return synced;
	}

	PosSyncResponse sync(IntegrationRow integration) {
		PosProvider provider = PosProvider.parse(integration.provider());
		if (!provider.supportsApi()) {
			throw ApiException.badRequest("POS_SYNC_UNSUPPORTED",
					provider.label() + " không có API kéo hoá đơn; hoá đơn được nhận qua webhook.");
		}
		Credentials credentials = credentials(integration).orElseThrow(() -> ApiException.badRequest(
				"POS_CREDENTIALS_MISSING", "Thiếu tên gian hàng, Client ID hoặc Client Secret của KiotViet."));
		Instant startedAt = clock.instant();
		Instant from = integration.lastSyncedAt() != null ? integration.lastSyncedAt().minus(Duration.ofMinutes(5))
				: startedAt.minus(initialSyncWindow);
		Map<String, String> mapping = new LinkedHashMap<>(effectiveMapping(integration));
		mapping.put("items", ""); // Mỗi phần tử "data" của API đã là một hoá đơn.
		Counter counter = new Counter();
		LookupBudget lookups = new LookupBudget();
		int received = 0;
		try {
			int currentItem = 0;
			for (int page = 0; page < MAX_SYNC_PAGES; page++) {
				InvoicePage result = kiotVietClient.listInvoices(credentials, from, integration.externalBranchId(),
						currentItem, KiotVietClient.MAX_PAGE_SIZE);
				for (JsonNode item : result.data()) {
					received++;
					ExtractResult extracted = PosPayloadMapper.extract(item, mapping, startedAt);
					counter.skipped.addAll(extracted.skipped());
					for (PosInvoice invoice : extracted.invoices()) {
						saveFiltered(integration, invoice, SOURCE_SYNC, counter, lookups);
					}
				}
				currentItem += result.data().size();
				if (result.data().isEmpty() || currentItem >= result.total()) {
					break;
				}
			}
		}
		catch (KiotVietException ex) {
			repository.update(integration.id(), Map.of("status", STATUS_ERROR, "last_error", ex.getMessage()));
			throw new ApiException(HttpStatus.BAD_GATEWAY, "KIOTVIET_ERROR", ex.getMessage());
		}
		repository.update(integration.id(), Map.of("status", STATUS_CONNECTED, "last_error", "",
				"last_synced_at", startedAt, "last_connected_at", startedAt));
		return new PosSyncResponse(received, counter.saved, counter.skipped.size(), limit(counter.skipped), startedAt);
	}

	// ------------------------------------------------------------------ Nội bộ

	private void registerWebhookInternal(IntegrationRow integration, String inboundToken) {
		PosProvider provider = PosProvider.parse(integration.provider());
		if (!provider.supportsApi()) {
			throw ApiException.badRequest("POS_WEBHOOK_UNSUPPORTED",
					provider.label() + " không hỗ trợ đăng ký webhook qua API; dán URL webhook vào phần mềm POS.");
		}
		String url = webhookUrl(inboundToken);
		if (!isPublicUrl(url)) {
			throw ApiException.badRequest("POS_PUBLIC_URL_REQUIRED",
					"KiotViet chỉ gửi webhook tới địa chỉ HTTPS công khai. Đặt biến POS_PUBLIC_BASE_URL thành địa chỉ "
							+ "công khai của backend (hiện là " + publicBaseUrl + "); trong lúc chờ có thể bấm "
							+ "\"Đồng bộ ngay\" để kéo hoá đơn.");
		}
		Credentials credentials = credentials(integration).orElseThrow(() -> ApiException.badRequest(
				"POS_CREDENTIALS_MISSING", "Thiếu tên gian hàng, Client ID hoặc Client Secret của KiotViet."));
		if (integration.externalWebhookId() != null) {
			kiotVietClient.deleteWebhook(credentials, integration.externalWebhookId());
		}
		byte[] secretBytes = new byte[24];
		secureRandom.nextBytes(secretBytes);
		String secret = Base64.getEncoder().encodeToString(secretBytes);
		String webhookId = kiotVietClient.registerWebhook(credentials, url, secret,
				"CX-SHIELD: " + (integration.connectionName() == null ? "POS" : integration.connectionName()));
		repository.update(integration.id(), Map.of("external_webhook_id", webhookId, "webhook_secret",
				cipher.encrypt(secret), "status", STATUS_CONNECTED, "last_error", "",
				"last_connected_at", clock.instant()));
	}

	private void saveFiltered(IntegrationRow integration, PosInvoice invoice, String source, Counter counter,
			LookupBudget lookups) {
		String branchFilter = blankToNull(integration.externalBranchId());
		if (branchFilter != null && invoice.externalBranchId() != null
				&& !branchFilter.equals(invoice.externalBranchId())) {
			counter.skipped.add("Hoá đơn " + invoice.invoiceCode() + ": thuộc chi nhánh POS khác ("
					+ invoice.externalBranchId() + ").");
			return;
		}
		PosInvoice enriched = enrichPhone(integration, invoice, lookups);
		saveInvoice(integration, enriched, source);
		counter.saved++;
	}

	/** KiotViet không gửi SĐT khách trong hoá đơn: tra theo mã khách (giới hạn số lần mỗi lượt). */
	private PosInvoice enrichPhone(IntegrationRow integration, PosInvoice invoice, LookupBudget lookups) {
		if (invoice.customerPhone() != null || !PosProvider.KIOTVIET.name().equals(integration.provider())
				|| lookups.remaining <= 0) {
			return invoice;
		}
		String customerCode = PosPayloadMapper.text(invoice.raw(), "CustomerCode");
		if (customerCode == null) {
			return invoice;
		}
		Optional<Credentials> credentials = credentials(integration);
		if (credentials.isEmpty()) {
			return invoice;
		}
		lookups.remaining--;
		try {
			String phone = PosPayloadMapper.normalizePhone(kiotVietClient.customerPhone(credentials.get(),
					customerCode));
			if (phone == null) {
				return invoice;
			}
			return new PosInvoice(invoice.externalId(), invoice.invoiceCode(), invoice.tableCode(), invoice.paidAt(),
					invoice.amount(), phone, invoice.customerName(), invoice.status(), invoice.externalBranchId(),
					invoice.raw());
		}
		catch (KiotVietException ex) {
			return invoice;
		}
	}

	private void saveInvoice(IntegrationRow integration, PosInvoice invoice, String source) {
		Map<String, Object> columns = new LinkedHashMap<>();
		columns.put("integration_id", integration.id());
		columns.put("invoice_code", invoice.invoiceCode());
		columns.put("external_id", invoice.externalId());
		columns.put("table_code", invoice.tableCode());
		// POS không gửi giờ thanh toán: giữ giờ đã lưu (gửi lại / cập nhật), hoá đơn mới lấy giờ nhận.
		Instant paidAt = invoice.paidAt() != null ? invoice.paidAt()
				: repository.findPaidAt(integration.id(), invoice.invoiceCode()).orElse(clock.instant());
		columns.put("paid_at", paidAt);
		columns.put("amount", invoice.amount());
		columns.put("customer_phone", invoice.customerPhone());
		columns.put("customer_name", invoice.customerName());
		columns.put("source", source);
		columns.put("raw_payload", invoice.raw() == null ? Map.of() : JSON.convertValue(invoice.raw(), Map.class));
		columns.put("updated_at", clock.instant());
		repository.upsertTransaction(columns);
		if (loyaltyAwardService != null && invoice.customerPhone() != null && !SOURCE_TEST.equals(source)) {
			repository.findTransaction(integration.id(), invoice.invoiceCode())
					.ifPresent(row -> loyaltyAwardService.awardPayment(integration.businessId(), row.id(), invoice.amount()));
		}
		if (surveyService != null) {
			surveyService.onInvoiceSaved(integration, invoice.invoiceCode(), invoice.customerPhone(),
					invoice.customerName(), paidAt);
		}
		String cashierCode = invoice.raw() == null ? null
				: PosPayloadMapper.text(invoice.raw(), effectiveMapping(integration).get("cashierCode"));
		UUID shiftId = ShiftMatcher.match(repository.findShifts(integration.branchId()), paidAt);
		if (shiftId != null || cashierCode != null) {
			repository.assignShiftAndCashier(integration.id(), invoice.invoiceCode(), integration.businessId(), shiftId,
					cashierCode);
		}
	}

	private boolean signatureValid(IntegrationRow integration, String header, String rawBody) {
		if (integration.webhookSecret() == null || header == null || header.isBlank()) {
			// Không có chữ ký: mã trong URL đã xác thực nguồn gửi.
			return true;
		}
		String secret = cipher.decrypt(integration.webhookSecret());
		String provided = header.trim();
		int equals = provided.indexOf('=');
		if (provided.toLowerCase(Locale.ROOT).startsWith("sha256=") && equals > 0) {
			provided = provided.substring(equals + 1);
		}
		byte[] body = (rawBody == null ? "" : rawBody).getBytes(StandardCharsets.UTF_8);
		List<byte[]> keys = new ArrayList<>();
		keys.add(secret.getBytes(StandardCharsets.UTF_8));
		try {
			keys.add(Base64.getDecoder().decode(secret));
		}
		catch (IllegalArgumentException ignored) {
			// Secret không phải Base64.
		}
		for (byte[] key : keys) {
			byte[] mac = hmacSha256(key, body);
			if (constantTimeEquals(provided, HexFormat.of().formatHex(mac))
					|| constantTimeEquals(provided, Base64.getEncoder().encodeToString(mac))) {
				return true;
			}
		}
		return false;
	}

	private void authorize(String token, UUID userId, UUID businessId, UUID branchId) {
		MembershipRow membership = accountRepository.findActiveMemberships(token, userId).stream()
				.filter(m -> businessId.equals(m.businessId()))
				.findFirst()
				.orElseThrow(() -> ApiException.forbidden("Bạn không thuộc cơ sở này hoặc không có quyền truy cập."));
		String role = membership.roleName() == null ? "" : membership.roleName().trim().toUpperCase(Locale.ROOT);
		if (!WRITE_ROLES.contains(role)) {
			throw ApiException.forbidden("Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được cấu hình kết nối POS.");
		}
		if (accountRepository.findBranches(token, businessId).stream().noneMatch(b -> b.id().equals(branchId))) {
			throw ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh hoặc bạn không có quyền truy cập.");
		}
	}

	private IntegrationRow require(UUID branchId, UUID integrationId) {
		return repository.findById(branchId, integrationId)
				.orElseThrow(() -> ApiException.notFound("POS_INTEGRATION_NOT_FOUND", "Không tìm thấy kết nối POS."));
	}

	private void validateApiFields(PosProvider provider, PosIntegrationRequest request, boolean secretRequired) {
		if (!provider.supportsApi()) {
			return;
		}
		if (blankToNull(request.externalAccount()) == null) {
			throw ApiException.badRequest("POS_RETAILER_REQUIRED",
					"Nhập tên gian hàng KiotViet (phần đứng trước .kiotviet.vn trong địa chỉ cửa hàng).");
		}
		if (blankToNull(request.clientId()) == null) {
			throw ApiException.badRequest("POS_CLIENT_ID_REQUIRED", "Nhập Client ID lấy từ Thiết lập > Kết nối API.");
		}
		if (secretRequired && blankToNull(request.clientSecret()) == null) {
			throw ApiException.badRequest("POS_CLIENT_SECRET_REQUIRED",
					"Nhập Client Secret lấy từ Thiết lập > Kết nối API.");
		}
	}

	private Map<String, String> normalizeMapping(PosProvider provider, Map<String, String> requested) {
		Map<String, String> mapping = provider.defaultMapping();
		if (requested == null) {
			return mapping;
		}
		Set<String> allowed = Set.of(PosProvider.MAPPING_KEYS);
		for (Map.Entry<String, String> entry : requested.entrySet()) {
			if (!allowed.contains(entry.getKey())) {
				throw ApiException.badRequest("POS_MAPPING_KEY_INVALID", "Trường ánh xạ không hợp lệ: " + entry.getKey());
			}
			String value = entry.getValue() == null ? "" : entry.getValue().trim();
			if (value.length() > 200) {
				throw ApiException.badRequest("POS_MAPPING_TOO_LONG", "Đường dẫn trường " + entry.getKey() + " quá dài.");
			}
			mapping.put(entry.getKey(), value);
		}
		if (mapping.getOrDefault("invoiceCode", "").isBlank() || mapping.getOrDefault("amount", "").isBlank()) {
			throw ApiException.badRequest("POS_MAPPING_REQUIRED", "Bảng ánh xạ phải có Mã hoá đơn và Số tiền.");
		}
		return mapping;
	}

	private Map<String, String> effectiveMapping(IntegrationRow integration) {
		PosProvider provider = PosProvider.parse(integration.provider());
		Map<String, String> mapping = provider.defaultMapping();
		if (integration.fieldMapping() != null) {
			integration.fieldMapping().forEach((key, value) -> {
				if (value != null) {
					mapping.put(key, value.toString());
				}
			});
		}
		return mapping;
	}

	private Optional<Credentials> credentials(IntegrationRow integration) {
		if (integration.externalAccount() == null || integration.clientId() == null
				|| integration.clientSecret() == null) {
			return Optional.empty();
		}
		return Optional.of(new Credentials(integration.externalAccount(), integration.clientId(),
				cipher.decrypt(integration.clientSecret())));
	}

	private PosIntegrationResponse toResponse(IntegrationRow row) {
		PosProvider provider = PosProvider.parse(row.provider());
		return new PosIntegrationResponse(row.id(), row.branchId(), provider.name(), provider.label(),
				provider.supportsApi(), row.connectionName(), row.clientId(), row.clientSecret() != null,
				row.externalAccount(), row.externalBranchId(), row.webhookUrl(), row.inboundTokenPrefix(),
				row.externalWebhookId() != null, effectiveMapping(row), row.status() == null ? STATUS_PENDING : row.status(),
				blankToNull(row.lastError()), row.lastConnectedAt(), row.lastSyncedAt(),
				repository.countTransactions(row.id()), row.createdAt(), row.updatedAt());
	}

	private static PosTransactionResponse toTransactionResponse(TransactionRow row) {
		return new PosTransactionResponse(row.id(), row.invoiceCode(), row.externalId(), row.tableCode(), row.paidAt(),
				row.amount(), row.customerPhone(), row.customerName(), row.source(), row.surveyStatus(),
				row.createdAt());
	}

	private void audit(String token, UUID userId, UUID businessId, String action, UUID integrationId,
			Map<String, Object> before, Map<String, Object> after) {
		if (auditLogService == null) {
			return;
		}
		try {
			auditLogService.recordForUser(token, businessId, userId, action, "POS_INTEGRATION",
					integrationId.toString(), null, before, after, null);
		}
		catch (RuntimeException ex) {
			log.warn("Không ghi được nhật ký thao tác kết nối POS: {}", ex.getMessage());
		}
	}

	private static Map<String, Object> auditSnapshot(IntegrationRow row) {
		Map<String, Object> snapshot = new LinkedHashMap<>();
		snapshot.put("provider", row.provider());
		snapshot.put("connection_name", row.connectionName());
		snapshot.put("external_account", row.externalAccount());
		snapshot.put("external_branch_id", row.externalBranchId());
		snapshot.put("status", row.status());
		return snapshot;
	}

	private String newInboundToken() {
		byte[] bytes = new byte[24];
		secureRandom.nextBytes(bytes);
		return TOKEN_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	/** URL lưu trong CSDL / trả trong danh sách: không chứa mã bí mật. */
	String webhookUrlTemplate() {
		return publicBaseUrl + WEBHOOK_PATH + "{mã-webhook}";
	}

	String webhookUrl(String inboundToken) {
		return publicBaseUrl + WEBHOOK_PATH + inboundToken;
	}

	static boolean isPublicUrl(String url) {
		try {
			URI uri = URI.create(url);
			String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
			return "https".equalsIgnoreCase(uri.getScheme()) && !host.isEmpty() && !host.equals("localhost")
					&& !host.startsWith("127.") && !host.equals("0.0.0.0") && !host.endsWith(".local")
					&& !host.startsWith("10.") && !host.startsWith("192.168.");
		}
		catch (IllegalArgumentException ex) {
			return false;
		}
	}

	static String sha256Hex(String value) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
					.digest(value.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 not available", ex);
		}
	}

	private static byte[] hmacSha256(byte[] key, byte[] body) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(key, "HmacSHA256"));
			return mac.doFinal(body);
		}
		catch (java.security.GeneralSecurityException ex) {
			throw new IllegalStateException("HmacSHA256 not available", ex);
		}
	}

	private static boolean constantTimeEquals(String a, String b) {
		return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
	}

	private static List<String> limit(List<String> messages) {
		return messages.size() <= MAX_MESSAGES ? List.copyOf(messages) : List.copyOf(messages.subList(0, MAX_MESSAGES));
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private static String trimTrailingSlash(String url) {
		String value = url == null || url.isBlank() ? "http://localhost:8080" : url.trim();
		return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
	}

	private static final class Counter {

		private int saved;
		private final List<String> skipped = new ArrayList<>();

	}

	private static final class LookupBudget {

		private int remaining = MAX_CUSTOMER_LOOKUPS;

	}

}
