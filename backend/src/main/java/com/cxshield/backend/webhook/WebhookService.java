package com.cxshield.backend.webhook;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.alert.WebhookUrlValidator;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.webhook.WebhookRepository.WebhookDeliveryRow;
import com.cxshield.backend.webhook.WebhookRepository.WebhookRow;
import com.cxshield.backend.webhook.dto.WebhookDtos.WebhookDeliveryResponse;
import com.cxshield.backend.webhook.dto.WebhookDtos.WebhookRequest;
import com.cxshield.backend.webhook.dto.WebhookDtos.WebhookResponse;

@Service
public class WebhookService {

	private static final int MAX_LOG_LIMIT = 100;

	private final AccountRepository accountRepository;
	private final WebhookRepository webhookRepository;
	private final WebhookUrlValidator urlValidator;
	private final WebhookSecretCipher secretCipher;
	private final WebhookDispatcher dispatcher;
	private final Clock clock;

	@Autowired
	public WebhookService(AccountRepository accountRepository, WebhookRepository webhookRepository,
			WebhookUrlValidator urlValidator, WebhookSecretCipher secretCipher, WebhookDispatcher dispatcher) {
		this(accountRepository, webhookRepository, urlValidator, secretCipher, dispatcher, Clock.systemUTC());
	}

	WebhookService(AccountRepository accountRepository, WebhookRepository webhookRepository,
			WebhookUrlValidator urlValidator, WebhookSecretCipher secretCipher, WebhookDispatcher dispatcher,
			Clock clock) {
		this.accountRepository = accountRepository;
		this.webhookRepository = webhookRepository;
		this.urlValidator = urlValidator;
		this.secretCipher = secretCipher;
		this.dispatcher = dispatcher;
		this.clock = clock;
	}

	public List<WebhookResponse> listWebhooks(String token, UUID businessId, UUID branchId) {
		requireAccess(token, businessId, branchId);
		return webhookRepository.findByBranch(businessId, branchId).stream()
				.map(WebhookService::toResponse)
				.toList();
	}

	public WebhookResponse createWebhook(String token, UUID userId, UUID businessId, UUID branchId,
			WebhookRequest request) {
		requireAccess(token, businessId, branchId);
		urlValidator.validate(request.endpointUrl());
		List<String> events = normalizeEvents(request.events());
		String authHeader = normalizeHeader(request.targetType(), request.authHeaderName());
		String secretCiphertext = secretCipher.encrypt(request.authSecret());
		boolean active = request.isActive() == null || request.isActive();

		WebhookRow row = webhookRepository.insertWebhook(businessId, branchId, request.name().trim(),
				request.targetType(), request.endpointUrl().trim(), authHeader, secretCiphertext, events, active,
				userId, clock.instant());
		return toResponse(row);
	}

	public WebhookResponse updateWebhook(String token, UUID businessId, UUID branchId, UUID webhookId,
			WebhookRequest request) {
		requireAccess(token, businessId, branchId);
		WebhookRow existing = webhookRepository.findById(businessId, branchId, webhookId)
				.orElseThrow(() -> ApiException.notFound("WEBHOOK_NOT_FOUND", "Không tìm thấy webhook."));
		urlValidator.validate(request.endpointUrl());
		List<String> events = normalizeEvents(request.events());
		String authHeader = normalizeHeader(request.targetType(), request.authHeaderName());
		String secretCiphertext = (request.authSecret() != null && !request.authSecret().isBlank())
				? secretCipher.encrypt(request.authSecret())
				: existing.secretCiphertext();
		boolean active = request.isActive() != null ? request.isActive() : existing.isActive();

		WebhookRow updated = webhookRepository.updateWebhook(webhookId, request.name().trim(), request.targetType(),
				request.endpointUrl().trim(), authHeader, secretCiphertext, events, active, clock.instant());
		return toResponse(updated);
	}

	public WebhookResponse toggleWebhook(String token, UUID businessId, UUID branchId, UUID webhookId,
			boolean isActive) {
		requireAccess(token, businessId, branchId);
		webhookRepository.findById(businessId, branchId, webhookId)
				.orElseThrow(() -> ApiException.notFound("WEBHOOK_NOT_FOUND", "Không tìm thấy webhook."));
		WebhookRow updated = webhookRepository.updateActive(webhookId, isActive, clock.instant());
		return toResponse(updated);
	}

	public void deleteWebhook(String token, UUID businessId, UUID branchId, UUID webhookId) {
		requireAccess(token, businessId, branchId);
		webhookRepository.findById(businessId, branchId, webhookId)
				.orElseThrow(() -> ApiException.notFound("WEBHOOK_NOT_FOUND", "Không tìm thấy webhook."));
		webhookRepository.deleteWebhook(businessId, branchId, webhookId);
	}

	public List<WebhookDeliveryResponse> listDeliveries(String token, UUID businessId, UUID branchId, int limit) {
		requireAccess(token, businessId, branchId);
		int safeLimit = Math.max(1, Math.min(limit, MAX_LOG_LIMIT));
		return webhookRepository.findDeliveriesByBranch(businessId, branchId, safeLimit).stream()
				.map(WebhookService::toDeliveryResponse)
				.toList();
	}

	public WebhookDeliveryResponse sendTestDelivery(String token, UUID businessId, UUID branchId, UUID webhookId) {
		requireAccess(token, businessId, branchId);
		WebhookRow webhook = webhookRepository.findById(businessId, branchId, webhookId)
				.orElseThrow(() -> ApiException.notFound("WEBHOOK_NOT_FOUND", "Không tìm thấy webhook."));
		String eventId = "test-" + UUID.randomUUID();
		WebhookDeliveryRow row = dispatcher.deliverSingle(webhook, "new_review", eventId,
				Map.of("star_rating", 5, "test", true));
		return toDeliveryResponse(row);
	}

	private void requireAccess(String token, UUID businessId, UUID branchId) {
		List<BranchRow> branches = accountRepository.findBranches(token, businessId);
		if (branches.isEmpty()) {
			throw ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở hoặc bạn không có quyền truy cập.");
		}
		if (branches.stream().noneMatch(branch -> branch.id().equals(branchId))) {
			throw ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh hoặc bạn không có quyền truy cập.");
		}
	}

	private static List<String> normalizeEvents(List<String> events) {
		try {
			return events.stream()
					.map(WebhookEventType::fromCode)
					.map(WebhookEventType::code)
					.distinct()
					.toList();
		}
		catch (IllegalArgumentException ex) {
			throw ApiException.unprocessable("INVALID_WEBHOOK_EVENT", ex.getMessage());
		}
	}

	private static String normalizeHeader(WebhookTargetType targetType, String authHeaderName) {
		if (targetType != WebhookTargetType.CALL_CENTER || authHeaderName == null || authHeaderName.isBlank()) {
			return null;
		}
		String trimmed = authHeaderName.trim();
		if (!trimmed.matches("[A-Za-z0-9-]+")) {
			throw ApiException.unprocessable("INVALID_AUTH_HEADER", "Tên header xác thực chỉ được chứa chữ cái, số và dấu gạch ngang.");
		}
		String lower = trimmed.toLowerCase(java.util.Locale.ROOT);
		if (List.of("host", "content-length", "transfer-encoding", "connection", "cookie", "set-cookie", "origin",
				"referer", "x-forwarded-for").contains(lower)) {
			throw ApiException.unprocessable("INVALID_AUTH_HEADER", "Không được phép cấu hình header hệ thống: " + trimmed);
		}
		return trimmed;
	}

	private static WebhookResponse toResponse(WebhookRow row) {
		return new WebhookResponse(
				row.id(),
				row.businessId(),
				row.branchId(),
				row.name(),
				WebhookTargetType.valueOf(row.targetType()),
				maskUrl(row.endpointUrl()),
				row.authHeaderName(),
				row.secretCiphertext() != null && !row.secretCiphertext().isBlank(),
				row.events() != null ? row.events() : List.of(),
				row.isActive(),
				row.createdAt(),
				row.updatedAt());
	}

	private static WebhookDeliveryResponse toDeliveryResponse(WebhookDeliveryRow row) {
		return new WebhookDeliveryResponse(
				row.id(),
				row.webhookId(),
				row.eventType(),
				row.eventId(),
				row.status(),
				row.httpStatus(),
				row.attemptCount(),
				row.errorMessage(),
				row.createdAt(),
				row.deliveredAt());
	}

	static String maskUrl(String url) {
		if (url == null || url.isBlank()) {
			return "";
		}
		try {
			URI uri = URI.create(url.trim());
			String base = uri.getScheme() + "://" + uri.getHost();
			if (uri.getPort() > 0) {
				base += ":" + uri.getPort();
			}
			String path = uri.getPath();
			if (path == null || path.length() <= 12) {
				return base + "/***";
			}
			return base + path.substring(0, 12) + "...";
		}
		catch (IllegalArgumentException ex) {
			return "***";
		}
	}

}
