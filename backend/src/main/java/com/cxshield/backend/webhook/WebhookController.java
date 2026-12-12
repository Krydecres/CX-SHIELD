package com.cxshield.backend.webhook;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.webhook.dto.WebhookDtos.ToggleWebhookRequest;
import com.cxshield.backend.webhook.dto.WebhookDtos.WebhookDeliveryResponse;
import com.cxshield.backend.webhook.dto.WebhookDtos.WebhookRequest;
import com.cxshield.backend.webhook.dto.WebhookDtos.WebhookResponse;

import jakarta.validation.Valid;

/**
 * API quản lý Webhook & Delivery Logs theo chi nhánh (E23.2 · D5-13).
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/branches/{branchId}/webhooks")
public class WebhookController {

	private final WebhookService webhookService;

	public WebhookController(WebhookService webhookService) {
		this.webhookService = webhookService;
	}

	@GetMapping
	public List<WebhookResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId) {
		return webhookService.listWebhooks(jwt.getTokenValue(), businessId, branchId);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public WebhookResponse create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @Valid @RequestBody WebhookRequest request) {
		return webhookService.createWebhook(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId,
				branchId, request);
	}

	@PutMapping("/{webhookId}")
	public WebhookResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID webhookId, @Valid @RequestBody WebhookRequest request) {
		return webhookService.updateWebhook(jwt.getTokenValue(), businessId, branchId, webhookId, request);
	}

	@PostMapping("/{webhookId}/toggle")
	public WebhookResponse toggle(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID webhookId, @RequestBody ToggleWebhookRequest request) {
		return webhookService.toggleWebhook(jwt.getTokenValue(), businessId, branchId, webhookId, request.isActive());
	}

	@DeleteMapping("/{webhookId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId, @PathVariable UUID branchId,
			@PathVariable UUID webhookId) {
		webhookService.deleteWebhook(jwt.getTokenValue(), businessId, branchId, webhookId);
	}

	@GetMapping("/deliveries")
	public List<WebhookDeliveryResponse> deliveries(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @RequestParam(defaultValue = "50") int limit) {
		return webhookService.listDeliveries(jwt.getTokenValue(), businessId, branchId, limit);
	}

	@PostMapping("/{webhookId}/test")
	public WebhookDeliveryResponse test(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID webhookId) {
		return webhookService.sendTestDelivery(jwt.getTokenValue(), businessId, branchId, webhookId);
	}

}
