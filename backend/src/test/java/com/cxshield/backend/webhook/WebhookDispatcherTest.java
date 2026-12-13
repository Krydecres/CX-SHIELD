package com.cxshield.backend.webhook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.InetAddress;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.cxshield.backend.alert.WebhookUrlValidator;
import com.cxshield.backend.webhook.WebhookRepository.WebhookDeliveryRow;
import com.cxshield.backend.webhook.WebhookRepository.WebhookRow;

class WebhookDispatcherTest {

	private WebhookRepository webhookRepository;
	private MockRestServiceServer server;
	private WebhookDispatcher dispatcher;
	private final Instant now = Instant.parse("2026-12-02T05:00:00Z");

	@BeforeEach
	void setUp() {
		webhookRepository = mock(WebhookRepository.class);
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		WebhookUrlValidator validator = new WebhookUrlValidator() {
			@Override
			public void validate(String url) {
				// Bypass DNS lookup in unit test
			}
		};
		dispatcher = new WebhookDispatcher(webhookRepository, validator, new WebhookSecretCipher(""),
				new WebhookPayloadFormatter(), builder.build(), Runnable::run, Clock.fixed(now, ZoneOffset.UTC), 0L);

		when(webhookRepository.insertDelivery(any(), any(), any(), any(), any(), any(), any(), any(), anyInt(), any(),
				any(), any())).thenAnswer(inv -> new WebhookDeliveryRow(UUID.randomUUID(), inv.getArgument(0),
						inv.getArgument(1), inv.getArgument(2), inv.getArgument(3), inv.getArgument(4),
						inv.getArgument(5), inv.getArgument(6), inv.getArgument(7), inv.getArgument(8),
						inv.getArgument(9), inv.getArgument(10), inv.getArgument(11)));
	}

	@Test
	void deliverSingle_http2xxSucceedsOnFirstAttempt() {
		WebhookRow webhook = sampleWebhook();
		server.expect(times(1), requestTo(webhook.endpointUrl()))
				.andExpect(method(HttpMethod.POST))
				.andRespond(withSuccess());

		WebhookDeliveryRow row = dispatcher.deliverSingle(webhook, "new_review", "ev-1", Map.of("star_rating", 5));

		server.verify();
		assertEquals("SUCCESS", row.status());
		assertEquals(200, row.httpStatus());
		assertEquals(1, row.attemptCount());
	}

	@Test
	void deliverSingle_http4xxDoesNotRetry() {
		WebhookRow webhook = sampleWebhook();
		server.expect(times(1), requestTo(webhook.endpointUrl()))
				.andRespond(withBadRequest());

		WebhookDeliveryRow row = dispatcher.deliverSingle(webhook, "new_review", "ev-2", Map.of("star_rating", 5));

		server.verify();
		assertEquals("FAILED", row.status());
		assertEquals(400, row.httpStatus());
		assertEquals(1, row.attemptCount());
	}

	@Test
	void deliverSingle_http5xxRetriesMaxThreeTimes() {
		WebhookRow webhook = sampleWebhook();
		server.expect(times(3), requestTo(webhook.endpointUrl()))
				.andRespond(withServerError());

		WebhookDeliveryRow row = dispatcher.deliverSingle(webhook, "new_review", "ev-3", Map.of("star_rating", 5));

		server.verify();
		assertEquals("FAILED", row.status());
		assertEquals(500, row.httpStatus());
		assertEquals(3, row.attemptCount());
		verify(webhookRepository).insertDelivery(eq(webhook.id()), any(), any(), eq("new_review"), eq("ev-3"), any(),
				eq("FAILED"), eq(500), eq(3), any(), any(), any());
	}

	private WebhookRow sampleWebhook() {
		return new WebhookRow(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "Slack", "SLACK",
				"https://hooks.slack.com/services/T000/B000/XXX", null, null, List.of("new_review"), true,
				UUID.randomUUID(), now, now);
	}

}
