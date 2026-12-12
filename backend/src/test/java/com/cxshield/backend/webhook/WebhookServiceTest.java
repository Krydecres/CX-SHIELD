package com.cxshield.backend.webhook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.alert.WebhookUrlValidator;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.webhook.WebhookRepository.WebhookRow;
import com.cxshield.backend.webhook.dto.WebhookDtos.WebhookRequest;
import com.cxshield.backend.webhook.dto.WebhookDtos.WebhookResponse;

class WebhookServiceTest {

	private AccountRepository accountRepository;
	private WebhookRepository webhookRepository;
	private WebhookUrlValidator urlValidator;
	private WebhookSecretCipher secretCipher;
	private WebhookDispatcher dispatcher;
	private WebhookService service;

	private final UUID businessId = UUID.randomUUID();
	private final UUID branchId = UUID.randomUUID();
	private final UUID userId = UUID.randomUUID();
	private final Instant now = Instant.parse("2026-12-02T05:00:00Z");

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		webhookRepository = mock(WebhookRepository.class);
		urlValidator = new WebhookUrlValidator();
		secretCipher = new WebhookSecretCipher("");
		dispatcher = mock(WebhookDispatcher.class);
		service = new WebhookService(accountRepository, webhookRepository, urlValidator, secretCipher, dispatcher,
				Clock.fixed(now, ZoneOffset.UTC));
	}

	@Test
	void listWebhooks_forbiddenWhenNoBusinessAccess() {
		when(accountRepository.findBranches("tok", businessId)).thenReturn(List.of());
		assertThrows(ApiException.class, () -> service.listWebhooks("tok", businessId, branchId));
	}

	@Test
	void listWebhooks_forbiddenWhenBranchBelongsToOtherBusiness() {
		when(accountRepository.findBranches("tok", businessId))
				.thenReturn(List.of(new BranchRow(UUID.randomUUID(), businessId, "Other Branch", null, null, null, null, null)));
		assertThrows(ApiException.class, () -> service.listWebhooks("tok", businessId, branchId));
	}

	@Test
	void createWebhook_rejectsLocalhostSsrfUrl() {
		mockValidAccess();
		WebhookRequest req = new WebhookRequest("Local", WebhookTargetType.SLACK, "http://127.0.0.1:8080/hook", null,
				null, List.of("new_review"), true);
		assertThrows(ApiException.class, () -> service.createWebhook("tok", userId, businessId, branchId, req));
	}

	@Test
	void createWebhook_masksUrlAndNeverReturnsSecret() {
		mockValidAccess();
		UUID webhookId = UUID.randomUUID();
		when(webhookRepository.insertWebhook(eq(businessId), eq(branchId), eq("Slack CSKH"),
				eq(WebhookTargetType.SLACK), eq("https://hooks.slack.com/services/T000/B000/SECRET"), any(), any(),
				eq(List.of("new_review")), eq(true), eq(userId), eq(now)))
				.thenReturn(new WebhookRow(webhookId, businessId, branchId, "Slack CSKH", "SLACK",
						"https://hooks.slack.com/services/T000/B000/SECRET", null, null, List.of("new_review"), true,
						userId, now, now));

		WebhookResponse res = service.createWebhook("tok", userId, businessId, branchId,
				new WebhookRequest("Slack CSKH", WebhookTargetType.SLACK,
						"https://hooks.slack.com/services/T000/B000/SECRET", null, null, List.of("new_review"), true));

		assertEquals(webhookId, res.id());
		assertFalse(res.endpointUrlMasked().contains("SECRET"));
		assertTrue(res.endpointUrlMasked().startsWith("https://hooks.slack.com"));
	}

	@Test
	void updateToggleDeleteAndTest_coverSuccessAndNotFoundBranches() {
		mockValidAccess();
		UUID webhookId = UUID.randomUUID();
		WebhookRow existing = new WebhookRow(webhookId, businessId, branchId, "CC", "CALL_CENTER",
				"https://hooks.slack.com/services/T000/B000/HOOK", "X-Auth-Token", "existing-cipher",
				List.of("new_review"), true, userId, now, now);

		when(webhookRepository.findById(businessId, branchId, webhookId)).thenReturn(Optional.of(existing));
		when(webhookRepository.updateWebhook(eq(webhookId), eq("CC Updated"), eq(WebhookTargetType.CALL_CENTER),
				eq("https://hooks.slack.com/services/T000/B000/HOOK"), eq("X-Auth-Token"), eq("existing-cipher"),
				eq(List.of("voucher_used")), eq(false), eq(now)))
				.thenReturn(new WebhookRow(webhookId, businessId, branchId, "CC Updated", "CALL_CENTER",
						"https://hooks.slack.com/services/T000/B000/HOOK", "X-Auth-Token", "existing-cipher",
						List.of("voucher_used"), false, userId, now, now));

		WebhookResponse updated = service.updateWebhook("tok", businessId, branchId, webhookId,
				new WebhookRequest("CC Updated", WebhookTargetType.CALL_CENTER,
						"https://hooks.slack.com/services/T000/B000/HOOK", "X-Auth-Token", "   ",
						List.of("voucher_used"), false));
		assertEquals("CC Updated", updated.name());
		assertTrue(updated.hasAuthSecret());
		assertFalse(updated.isActive());

		when(webhookRepository.updateActive(webhookId, true, now)).thenReturn(existing);
		WebhookResponse toggled = service.toggleWebhook("tok", businessId, branchId, webhookId, true);
		assertTrue(toggled.isActive());

		service.deleteWebhook("tok", businessId, branchId, webhookId);
		org.mockito.Mockito.verify(webhookRepository).deleteWebhook(businessId, branchId, webhookId);

		when(dispatcher.deliverSingle(eq(existing), eq("new_review"), any(), any())).thenReturn(
				new WebhookRepository.WebhookDeliveryRow(UUID.randomUUID(), webhookId, businessId, branchId,
						"new_review", "test-1", java.util.Map.of(), "SUCCESS", 200, 1, null, now, now));
		var testDelivery = service.sendTestDelivery("tok", businessId, branchId, webhookId);
		assertEquals("SUCCESS", testDelivery.status());

		UUID missingId = UUID.randomUUID();
		when(webhookRepository.findById(businessId, branchId, missingId)).thenReturn(Optional.empty());
		assertThrows(ApiException.class, () -> service.updateWebhook("tok", businessId, branchId, missingId,
				new WebhookRequest("N", WebhookTargetType.SLACK, "https://hooks.slack.com/a", null, null,
						List.of("new_review"), true)));
		assertThrows(ApiException.class, () -> service.toggleWebhook("tok", businessId, branchId, missingId, false));
		assertThrows(ApiException.class, () -> service.deleteWebhook("tok", businessId, branchId, missingId));
		assertThrows(ApiException.class, () -> service.sendTestDelivery("tok", businessId, branchId, missingId));
	}

	@Test
	void createWebhook_rejectsInvalidOrBlockedAuthHeaders() {
		mockValidAccess();
		WebhookRequest badChars = new WebhookRequest("CC", WebhookTargetType.CALL_CENTER,
				"https://hooks.slack.com/services/T000/B000/HOOK", "Bad Header!", null, List.of("new_review"), true);
		assertThrows(ApiException.class, () -> service.createWebhook("tok", userId, businessId, branchId, badChars));

		WebhookRequest blockedHeader = new WebhookRequest("CC", WebhookTargetType.CALL_CENTER,
				"https://hooks.slack.com/services/T000/B000/HOOK", "Host", null, List.of("new_review"), true);
		assertThrows(ApiException.class,
				() -> service.createWebhook("tok", userId, businessId, branchId, blockedHeader));
	}

	@Test
	void secretCipher_validatesKeyAndRoundTrips() {
		WebhookSecretCipher emptyCipher = new WebhookSecretCipher("");
		assertThrows(ApiException.class, () -> emptyCipher.encrypt("secret"));

		String shortKey = java.util.Base64.getEncoder().encodeToString(new byte[16]);
		assertThrows(IllegalArgumentException.class, () -> new WebhookSecretCipher(shortKey));

		byte[] raw32 = new byte[32];
		for (int i = 0; i < 32; i++) {
			raw32[i] = (byte) (i + 1);
		}
		WebhookSecretCipher validCipher = new WebhookSecretCipher(java.util.Base64.getEncoder().encodeToString(raw32));
		String encrypted = validCipher.encrypt("my-webhook-secret");
		assertEquals("my-webhook-secret", validCipher.decrypt(encrypted));
	}

	private void mockValidAccess() {
		when(accountRepository.findBranches("tok", businessId))
				.thenReturn(List.of(new BranchRow(branchId, businessId, "Branch", null, null, null, null, null)));
	}

}
