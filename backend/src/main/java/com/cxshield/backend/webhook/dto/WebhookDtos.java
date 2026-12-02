package com.cxshield.backend.webhook.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.cxshield.backend.webhook.WebhookTargetType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class WebhookDtos {

	private WebhookDtos() {
	}

	public record WebhookRequest(
			@NotBlank(message = "Tên webhook không được để trống.")
			@Size(max = 120, message = "Tên webhook tối đa 120 ký tự.")
			String name,
			@NotNull(message = "Nền tảng webhook không được để trống.")
			WebhookTargetType targetType,
			@NotBlank(message = "Endpoint URL không được để trống.")
			@Size(max = 1000, message = "Endpoint URL tối đa 1000 ký tự.")
			String endpointUrl,
			@Size(max = 100, message = "Tên header xác thực tối đa 100 ký tự.")
			String authHeaderName,
			@Size(max = 500, message = "Secret/Token tối đa 500 ký tự.")
			String authSecret,
			@NotEmpty(message = "Phải chọn ít nhất một sự kiện.")
			List<String> events,
			Boolean isActive) {
	}

	public record ToggleWebhookRequest(boolean isActive) {
	}

	public record WebhookResponse(
			UUID id,
			UUID businessId,
			UUID branchId,
			String name,
			WebhookTargetType targetType,
			String endpointUrlMasked,
			String authHeaderName,
			boolean hasAuthSecret,
			List<String> events,
			boolean isActive,
			Instant createdAt,
			Instant updatedAt) {
	}

	public record WebhookDeliveryResponse(
			UUID id,
			UUID webhookId,
			String eventType,
			String eventId,
			String status,
			Integer httpStatus,
			int attemptCount,
			String errorMessage,
			Instant createdAt,
			Instant deliveredAt) {
	}

}
