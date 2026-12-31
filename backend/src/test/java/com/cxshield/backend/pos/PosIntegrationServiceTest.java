package com.cxshield.backend.pos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.pos.KiotVietClient.InvoicePage;
import com.cxshield.backend.pos.KiotVietClient.KiotVietException;
import com.cxshield.backend.pos.PosIntegrationRepository.IntegrationRow;
import com.cxshield.backend.pos.dto.PosDtos.PosIntegrationRequest;
import com.cxshield.backend.pos.dto.PosDtos.PosIntegrationWithTokenResponse;
import com.cxshield.backend.pos.dto.PosDtos.PosSyncResponse;
import com.cxshield.backend.webhook.WebhookSecretCipher;
import com.fasterxml.jackson.databind.ObjectMapper;

class PosIntegrationServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-17T03:00:00Z");
	private static final String TOKEN = "jwt";
	private static final ObjectMapper JSON = new ObjectMapper();

	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final UUID branchId = UUID.randomUUID();
	private final UUID integrationId = UUID.randomUUID();

	private AccountRepository accountRepository;
	private PosIntegrationRepository repository;
	private KiotVietClient kiotViet;
	private WebhookSecretCipher cipher;
	private PosIntegrationService service;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		repository = mock(PosIntegrationRepository.class);
		kiotViet = mock(KiotVietClient.class);
		cipher = new WebhookSecretCipher(Base64.getEncoder().encodeToString(new byte[32]));
		service = newService("http://localhost:8080");
		grantRole("OWNER");
		when(accountRepository.findBranches(TOKEN, businessId)).thenReturn(List.of(
				new BranchRow(branchId, businessId, "CN01", "Chi nhánh 1", null, null, "ACTIVE", null)));
	}

	private PosIntegrationService newService(String publicBaseUrl) {
		return new PosIntegrationService(accountRepository, repository, kiotViet, cipher, null, publicBaseUrl,
				Duration.ofHours(24), new SecureRandom(), Clock.fixed(NOW, ZoneOffset.UTC));
	}

	private void grantRole(String role) {
		when(accountRepository.findActiveMemberships(TOKEN, userId)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role), null)));
	}

	private IntegrationRow row(String provider, String status, String retailer, String clientId, String secret,
			String externalBranchId, String webhookSecret, String webhookId, Instant lastSyncedAt) {
		return new IntegrationRow(integrationId, branchId, businessId, provider, "Quầy chính", clientId,
				secret == null ? null : cipher.encrypt(secret), "http://localhost:8080/x", Map.of(), status, null, NOW,
				NOW, retailer, externalBranchId, "hash", "cxpos_abcdefgh", webhookSecret == null ? null
						: cipher.encrypt(webhookSecret), webhookId, lastSyncedAt, null);
	}

	private PosIntegrationRequest request(String provider, String retailer, String clientId, String secret) {
		return new PosIntegrationRequest(provider, "Quầy chính", clientId, secret, retailer, null, null, null);
	}

	// ---------------------------------------------------------------- Quản trị

	@Test
	void createGeneratesHashedTokenAndWebhookUrl() {
		IntegrationRow saved = row("OTHER", "PENDING", null, null, null, null, null, null, null);
		when(repository.insert(anyMap())).thenReturn(saved);

		PosIntegrationWithTokenResponse response = service.create(TOKEN, userId, businessId, branchId,
				request("other", null, null, null));

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository).insert(captor.capture());
		Map<String, Object> columns = captor.getValue();
		assertThat(response.inboundToken()).startsWith("cxpos_");
		assertThat(columns.get("inbound_token_hash")).isEqualTo(PosIntegrationService.sha256Hex(response.inboundToken()));
		assertThat(columns.get("webhook_url")).isEqualTo("http://localhost:8080/api/v1/public/pos/webhooks/{mã-webhook}");
		assertThat(response.webhookUrl())
				.isEqualTo("http://localhost:8080/api/v1/public/pos/webhooks/" + response.inboundToken());
		assertThat(columns.get("provider")).isEqualTo("OTHER");
		assertThat(columns.get("status")).isEqualTo("PENDING");
		assertThat(columns).doesNotContainValue(response.inboundToken());
	}

	@Test
	void createKiotVietEncryptsSecretAndRequiresRetailer() {
		assertThatThrownBy(() -> service.create(TOKEN, userId, businessId, branchId,
				request("KIOTVIET", null, "cid", "sec")))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("tên gian hàng");

		when(repository.insert(anyMap())).thenReturn(row("KIOTVIET", "PENDING", "shop", "cid", "sec", null, null,
				null, null));
		service.create(TOKEN, userId, businessId, branchId, request("KIOTVIET", "shop", "cid", "sec-plain"));

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository).insert(captor.capture());
		String stored = (String) captor.getValue().get("client_secret");
		assertThat(stored).isNotEqualTo("sec-plain");
		assertThat(cipher.decrypt(stored)).isEqualTo("sec-plain");
	}

	@Test
	void cashierCannotConfigure() {
		grantRole("CASHIER");

		assertThatThrownBy(() -> service.list(TOKEN, userId, businessId, branchId))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("Chủ cơ sở hoặc Quản lý chi nhánh");
	}

	@Test
	void outsiderAndOtherBranchAreRejected() {
		when(accountRepository.findActiveMemberships(TOKEN, userId)).thenReturn(List.of());
		assertThatThrownBy(() -> service.list(TOKEN, userId, businessId, branchId)).isInstanceOf(ApiException.class);

		grantRole("BRANCH_MANAGER");
		UUID otherBranch = UUID.randomUUID();
		assertThatThrownBy(() -> service.list(TOKEN, userId, businessId, otherBranch))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("chi nhánh");
	}

	@Test
	void updateKeepsSecretWhenBlankAndRejectsUnknownMappingKey() {
		IntegrationRow existing = row("KIOTVIET", "CONNECTED", "shop", "cid", "sec", null, null, null, null);
		when(repository.findById(branchId, integrationId)).thenReturn(Optional.of(existing));

		service.update(TOKEN, userId, businessId, branchId, integrationId, request("KIOTVIET", "shop", "cid2", ""));

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository).update(eq(integrationId), captor.capture());
		assertThat(captor.getValue()).doesNotContainKey("client_secret").containsEntry("client_id", "cid2");

		PosIntegrationRequest badMapping = new PosIntegrationRequest("OTHER", null, null, null, null, null,
				Map.of("hacker", "x"), null);
		assertThatThrownBy(() -> service.update(TOKEN, userId, businessId, branchId, integrationId, badMapping))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("hacker");
	}

	@Test
	void registerWebhookRequiresPublicHttpsUrl() {
		when(repository.findById(branchId, integrationId))
				.thenReturn(Optional.of(row("KIOTVIET", "CONNECTED", "shop", "cid", "sec", null, null, null, null)));

		assertThatThrownBy(() -> service.registerWebhook(TOKEN, userId, businessId, branchId, integrationId))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("POS_PUBLIC_BASE_URL");
		verify(kiotViet, never()).registerWebhook(any(), anyString(), anyString(), anyString());
	}

	@Test
	void registerWebhookStoresKiotVietIdAndEncryptedSecret() {
		service = newService("https://api.cxshield.vn/");
		when(repository.findById(branchId, integrationId))
				.thenReturn(Optional.of(row("KIOTVIET", "CONNECTED", "shop", "cid", "sec", null, null, null, null)));
		when(kiotViet.registerWebhook(any(), anyString(), anyString(), anyString())).thenReturn("wh-77");

		PosIntegrationWithTokenResponse response = service.registerWebhook(TOKEN, userId, businessId, branchId,
				integrationId);

		ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
		verify(kiotViet).registerWebhook(any(), url.capture(), anyString(), anyString());
		assertThat(url.getValue()).isEqualTo("https://api.cxshield.vn/api/v1/public/pos/webhooks/"
				+ response.inboundToken());
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository, times(2)).update(eq(integrationId), captor.capture());
		Map<String, Object> stored = captor.getAllValues().get(1);
		assertThat(stored).containsEntry("external_webhook_id", "wh-77").containsEntry("status", "CONNECTED");
		assertThat(cipher.decrypt((String) stored.get("webhook_secret"))).isNotBlank();
	}

	// ---------------------------------------------------------------- Webhook

	@Test
	void webhookRejectsMissingUnknownAndDisabledToken() {
		assertThat(service.handleWebhook(" ", null, "{}").httpStatus()).isEqualTo(401);

		when(repository.findByInboundTokenHash(anyString())).thenReturn(Optional.empty());
		assertThat(service.handleWebhook("cxpos_x", null, "{}").httpStatus()).isEqualTo(401);

		when(repository.findByInboundTokenHash(anyString()))
				.thenReturn(Optional.of(row("OTHER", "DISABLED", null, null, null, null, null, null, null)));
		assertThat(service.handleWebhook("cxpos_x", null, "{}").httpStatus()).isEqualTo(403);
		verify(repository, never()).upsertTransaction(anyMap());
	}

	@Test
	void webhookSavesInvoicesAndSkipsOtherPosBranch() {
		when(repository.findByInboundTokenHash(PosIntegrationService.sha256Hex("cxpos_ok")))
				.thenReturn(Optional.of(row("OTHER", "PENDING", null, null, null, "CN-A", null, null, null)));
		String body = """
				[{"invoice_code":"A1","amount":100000,"branch_id":"CN-A","customer_phone":"0912345678"},
				 {"invoice_code":"B1","amount":50000,"branch_id":"CN-B"},
				 {"amount":1}]
				""";

		PosIntegrationService.WebhookResult result = service.handleWebhook("cxpos_ok", null, body);

		assertThat(result.httpStatus()).isEqualTo(200);
		assertThat(result.body()).containsEntry("saved", 1).containsEntry("skipped", 2);
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository).upsertTransaction(captor.capture());
		assertThat(captor.getValue()).containsEntry("invoice_code", "A1").containsEntry("amount", 100_000L)
				.containsEntry("source", "WEBHOOK").containsEntry("customer_phone", "0912345678");
		verify(repository).update(eq(integrationId), eq(Map.of("last_connected_at", NOW, "status", "CONNECTED",
				"last_error", "")));
	}

	@Test
	void webhookAssignsShiftByPaidTimeAndCashierByStaffCode() {
		UUID morning = UUID.randomUUID();
		when(repository.findByInboundTokenHash(anyString()))
				.thenReturn(Optional.of(row("OTHER", "CONNECTED", null, null, null, null, null, null, null)));
		when(repository.findShifts(branchId)).thenReturn(List.of(
				new com.cxshield.backend.shift.ShiftRepository.ShiftRow(morning, branchId, "Ca sáng", "06:00", "14:00",
						null, null)));

		// 09:15 giờ Việt Nam = 02:15Z.
		service.handleWebhook("cxpos_ok", null, """
				[{"invoice_code":"S1","amount":1,"paid_at":"2026-12-17T02:15:00Z","cashier_code":"TN01"},
				 {"invoice_code":"S2","amount":1,"paid_at":"2026-12-17T15:00:00Z"}]
				""");

		verify(repository).assignShiftAndCashier(integrationId, "S1", businessId, morning, "TN01");
		verify(repository, never()).assignShiftAndCashier(eq(integrationId), eq("S2"), any(), any(), any());
	}

	@Test
	void resendWithoutPaidAtKeepsStoredTimeAndNewInvoiceUsesNow() {
		Instant stored = Instant.parse("2026-12-17T08:30:00Z");
		when(repository.findByInboundTokenHash(anyString()))
				.thenReturn(Optional.of(row("OTHER", "CONNECTED", null, null, null, null, null, null, null)));
		when(repository.findPaidAt(integrationId, "OLD")).thenReturn(Optional.of(stored));
		when(repository.findPaidAt(integrationId, "NEW")).thenReturn(Optional.empty());

		service.handleWebhook("cxpos_ok", null, "[{\"invoice_code\":\"OLD\",\"amount\":1},{\"invoice_code\":\"NEW\",\"amount\":2}]");

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository, times(2)).upsertTransaction(captor.capture());
		assertThat(captor.getAllValues().get(0)).containsEntry("paid_at", stored);
		assertThat(captor.getAllValues().get(1)).containsEntry("paid_at", NOW);
	}

	@Test
	void webhookInvalidJsonReturns422() {
		when(repository.findByInboundTokenHash(anyString()))
				.thenReturn(Optional.of(row("OTHER", "CONNECTED", null, null, null, null, null, null, null)));

		assertThat(service.handleWebhook("cxpos_ok", null, "not json").httpStatus()).isEqualTo(422);
	}

	@Test
	void webhookVerifiesKiotVietSignatureWhenSecretRegistered() throws Exception {
		String secret = Base64.getEncoder().encodeToString("super-secret-key".getBytes(StandardCharsets.UTF_8));
		when(repository.findByInboundTokenHash(anyString()))
				.thenReturn(Optional.of(row("KIOTVIET", "CONNECTED", "shop", "cid", "sec", null, secret, "wh", null)));
		String body = """
				{"Id":"e","Attempt":1,"Notifications":[{"Action":"invoice.update.1","Data":[
				 {"Id":1,"Code":"HD1","PurchaseDate":"2026-12-17T08:00:00","TotalPayment":10000,"Status":1}]}]}
				""";

		assertThat(service.handleWebhook("cxpos_ok", "sha256=deadbeef", body).httpStatus()).isEqualTo(401);

		Mac mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
		String signature = HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
		PosIntegrationService.WebhookResult ok = service.handleWebhook("cxpos_ok", "sha256=" + signature, body);

		assertThat(ok.httpStatus()).isEqualTo(200);
		assertThat(ok.body()).containsEntry("saved", 1);
	}

	// ---------------------------------------------------------------- Đồng bộ KiotViet

	@Test
	void syncPullsAllPagesAndRecordsSyncTime() throws Exception {
		IntegrationRow integration = row("KIOTVIET", "CONNECTED", "shop", "cid", "sec", null, null, null, null);
		when(repository.findById(branchId, integrationId)).thenReturn(Optional.of(integration));
		when(kiotViet.listInvoices(any(), eq(NOW.minus(Duration.ofHours(24))), eq(null), eq(0), anyInt()))
				.thenReturn(new InvoicePage(2, List.of(JSON.readTree("""
						{"id":1,"code":"HD1","purchaseDate":"2026-12-17T08:00:00","totalPayment":20000,"status":1,
						 "invoiceDelivery":{"contactNumber":"0912000111"}}
						"""))));
		when(kiotViet.listInvoices(any(), any(), eq(null), eq(1), anyInt()))
				.thenReturn(new InvoicePage(2, List.of(JSON.readTree("""
						{"id":2,"code":"HD2","purchaseDate":"2026-12-17T08:05:00","totalPayment":30000,"status":2}
						"""))));

		PosSyncResponse result = service.syncNow(TOKEN, userId, businessId, branchId, integrationId);

		assertThat(result.received()).isEqualTo(2);
		assertThat(result.saved()).isEqualTo(1);
		assertThat(result.skipped()).isEqualTo(1);
		verify(repository, times(1)).upsertTransaction(anyMap());
		verify(repository).update(eq(integrationId), eq(Map.of("status", "CONNECTED", "last_error", "",
				"last_synced_at", NOW, "last_connected_at", NOW)));
	}

	@Test
	void syncLooksUpCustomerPhoneWhenInvoiceHasNone() throws Exception {
		IntegrationRow integration = row("KIOTVIET", "CONNECTED", "shop", "cid", "sec", null, null, null,
				NOW.minusSeconds(3600));
		when(repository.findById(branchId, integrationId)).thenReturn(Optional.of(integration));
		when(kiotViet.listInvoices(any(), any(), any(), anyInt(), anyInt()))
				.thenReturn(new InvoicePage(1, List.of(JSON.readTree("""
						{"id":3,"code":"HD3","totalPayment":50000,"status":1,"customerCode":"KH01"}
						"""))));
		when(kiotViet.customerPhone(any(), eq("KH01"))).thenReturn("0933 111 222");

		service.syncNow(TOKEN, userId, businessId, branchId, integrationId);

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository).upsertTransaction(captor.capture());
		assertThat(captor.getValue()).containsEntry("customer_phone", "0933111222").containsEntry("source", "SYNC");
	}

	@Test
	void syncErrorMarksIntegrationAndReturnsBadGateway() {
		when(repository.findById(branchId, integrationId))
				.thenReturn(Optional.of(row("KIOTVIET", "CONNECTED", "shop", "cid", "sec", null, null, null, null)));
		when(kiotViet.listInvoices(any(), any(), any(), anyInt(), anyInt()))
				.thenThrow(new KiotVietException("KiotViet từ chối quyền truy cập."));

		assertThatThrownBy(() -> service.syncNow(TOKEN, userId, businessId, branchId, integrationId))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("từ chối");
		verify(repository).update(integrationId, Map.of("status", "ERROR", "last_error",
				"KiotViet từ chối quyền truy cập."));
	}

	@Test
	void syncRejectsProviderWithoutApi() {
		when(repository.findById(branchId, integrationId))
				.thenReturn(Optional.of(row("SAPO", "CONNECTED", null, null, null, null, null, null, null)));

		assertThatThrownBy(() -> service.syncNow(TOKEN, userId, businessId, branchId, integrationId))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("webhook");
	}

	@Test
	void publicUrlCheck() {
		assertThat(PosIntegrationService.isPublicUrl("https://api.cxshield.vn/x")).isTrue();
		assertThat(PosIntegrationService.isPublicUrl("http://api.cxshield.vn/x")).isFalse();
		assertThat(PosIntegrationService.isPublicUrl("https://localhost:8080/x")).isFalse();
		assertThat(PosIntegrationService.isPublicUrl("https://192.168.1.5/x")).isFalse();
	}

}
