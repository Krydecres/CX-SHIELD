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

	private void mockValidAccess() {
		when(accountRepository.findBranches("tok", businessId))
				.thenReturn(List.of(new BranchRow(branchId, businessId, "Branch", null, null, null, null, null)));
	}

}
