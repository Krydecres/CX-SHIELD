package com.cxshield.backend.webhook;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import com.cxshield.backend.alert.WebhookUrlValidator;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.webhook.WebhookRepository.WebhookDeliveryRow;
import com.cxshield.backend.webhook.WebhookRepository.WebhookRow;

@Service
public class WebhookDispatcher {

	private static final Logger log = LoggerFactory.getLogger(WebhookDispatcher.class);
	static final int MAX_ATTEMPTS = 3;
	private static final int MAX_ERROR_LENGTH = 300;
	private static final long DEFAULT_BACKOFF_MS = 500L;

	private final WebhookRepository webhookRepository;
	private final WebhookUrlValidator urlValidator;
	private final WebhookSecretCipher secretCipher;
	private final WebhookPayloadFormatter formatter;
	private final RestClient restClient;
	private final Executor executor;
	private final Clock clock;
	private final long backoffMs;

	@Autowired
	public WebhookDispatcher(WebhookRepository webhookRepository, WebhookUrlValidator urlValidator,
			WebhookSecretCipher secretCipher, WebhookPayloadFormatter formatter,
			@Qualifier("alertExecutor") Executor executor) {
		this(webhookRepository, urlValidator, secretCipher, formatter, defaultRestClient(), executor,
				Clock.systemUTC(), DEFAULT_BACKOFF_MS);
	}

	WebhookDispatcher(WebhookRepository webhookRepository, WebhookUrlValidator urlValidator,
			WebhookSecretCipher secretCipher, WebhookPayloadFormatter formatter, RestClient restClient,
			Executor executor, Clock clock, long backoffMs) {
		this.webhookRepository = webhookRepository;
		this.urlValidator = urlValidator;
		this.secretCipher = secretCipher;
		this.formatter = formatter;
		this.restClient = restClient;
		this.executor = executor;
		this.clock = clock;
		this.backoffMs = backoffMs;
	}

	private static RestClient defaultRestClient() {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory() {
			@Override
			protected void prepareConnection(HttpURLConnection connection, String httpMethod) throws IOException {
				super.prepareConnection(connection, httpMethod);
				connection.setInstanceFollowRedirects(false);
			}
		};
		factory.setConnectTimeout(Duration.ofSeconds(3));
		factory.setReadTimeout(Duration.ofSeconds(5));
		return RestClient.builder().requestFactory(factory).build();
	}

	public void dispatchAsync(UUID branchId, String eventType, String eventId, Map<String, Object> data) {
		executor.execute(() -> {
			try {
				dispatch(branchId, eventType, eventId, data);
			}
			catch (RuntimeException ex) {
				log.error("Lỗi khi dispatch webhook cho chi nhánh {} sự kiện {}: {}", branchId, eventType,
						ex.getClass().getSimpleName());
			}
		});
	}

	void dispatch(UUID branchId, String eventType, String eventId, Map<String, Object> data) {
		List<WebhookRow> webhooks = webhookRepository.findActiveByBranch(branchId);
		for (WebhookRow webhook : webhooks) {
			if (webhook.events() == null || !webhook.events().contains(eventType)) {
				continue;
			}
			if (webhookRepository.existsDelivery(webhook.id(), eventType, eventId)) {
				continue;
			}
			deliverSingle(webhook, eventType, eventId, data);
		}
	}

	public WebhookDeliveryRow deliverSingle(WebhookRow webhook, String eventType, String eventId,
			Map<String, Object> data) {
		Instant now = clock.instant();
		WebhookTargetType targetType = WebhookTargetType.valueOf(webhook.targetType());
		Map<String, Object> payload = formatter.format(targetType, eventType, eventId, webhook.businessId(),
				webhook.branchId(), now, data);

		try {
			urlValidator.validate(webhook.endpointUrl());
		}
		catch (ApiException ex) {
			return recordDeliverySafe(webhook, eventType, eventId, payload, "FAILED", null, 0, ex.getMessage(), now,
					null);
		}

		String authSecret;
		try {
			authSecret = secretCipher.decrypt(webhook.secretCiphertext());
		}
		catch (RuntimeException ex) {
			return recordDeliverySafe(webhook, eventType, eventId, payload, "FAILED", null, 0,
					truncate(ex.getMessage()), now, null);
		}

		int attempt = 0;
		Integer lastHttpStatus = null;
		String lastError = null;

		while (attempt < MAX_ATTEMPTS) {
			attempt++;
			try {
				RestClient.RequestBodySpec spec = restClient.post()
						.uri(webhook.endpointUrl())
						.contentType(MediaType.APPLICATION_JSON);
				if (webhook.authHeaderName() != null && !webhook.authHeaderName().isBlank() && authSecret != null) {
					spec = spec.header(webhook.authHeaderName(), authSecret);
				}
				ResponseEntity<Void> response = spec.body(payload).retrieve().toBodilessEntity();
				int status = response.getStatusCode().value();
				return recordDeliverySafe(webhook, eventType, eventId, payload, "SUCCESS", status, attempt, null, now,
						clock.instant());
			}
			catch (HttpClientErrorException ex) {
				// Lỗi 4xx: không retry
				lastHttpStatus = ex.getStatusCode().value();
				lastError = "HTTP " + lastHttpStatus;
				break;
			}
			catch (HttpServerErrorException ex) {
				lastHttpStatus = ex.getStatusCode().value();
				lastError = "HTTP " + lastHttpStatus;
			}
			catch (ResourceAccessException ex) {
				lastHttpStatus = null;
				lastError = truncate(ex.getMessage());
			}
			catch (RuntimeException ex) {
				lastHttpStatus = null;
				lastError = truncate(ex.getClass().getSimpleName());
			}

			if (attempt < MAX_ATTEMPTS && backoffMs > 0) {
				sleepBackoff(backoffMs * attempt);
			}
		}

		return recordDeliverySafe(webhook, eventType, eventId, payload, "FAILED", lastHttpStatus, attempt, lastError,
				now, null);
	}

	private WebhookDeliveryRow recordDeliverySafe(WebhookRow webhook, String eventType, String eventId,
			Map<String, Object> payload, String status, Integer httpStatus, int attemptCount, String errorMessage,
			Instant createdAt, Instant deliveredAt) {
		try {
			return webhookRepository.insertDelivery(webhook.id(), webhook.businessId(), webhook.branchId(), eventType,
					eventId, payload, status, httpStatus, attemptCount, truncate(errorMessage), createdAt, deliveredAt);
		}
		catch (RuntimeException ex) {
			log.error("Không thể ghi webhook_deliveries cho webhook {}: {}", webhook.id(),
					ex.getClass().getSimpleName());
			return new WebhookDeliveryRow(null, webhook.id(), webhook.businessId(), webhook.branchId(), eventType,
					eventId, payload, status, httpStatus, attemptCount, truncate(errorMessage), createdAt, deliveredAt);
		}
	}

	private static void sleepBackoff(long millis) {
		try {
			Thread.sleep(millis);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}

	private static String truncate(String text) {
		if (text == null) {
			return null;
		}
		return text.length() <= MAX_ERROR_LENGTH ? text : text.substring(0, MAX_ERROR_LENGTH);
	}

}
