package com.cxshield.backend.apikey.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class ApiKeyDtos {

	private ApiKeyDtos() {
	}

	public record CreateApiKeyRequest(
			@NotBlank(message = "Tên API Key không được để trống.")
			@Size(max = 100, message = "Tên API Key tối đa 100 ký tự.")
			String name) {
	}

	public record ApiKeyResponse(
			UUID id,
			UUID businessId,
			UUID branchId,
			String name,
			String keyPrefix,
			String status,
			Instant lastUsedAt,
			Instant createdAt,
			Instant revokedAt) {
	}

	public record CreateApiKeyResponse(
			UUID id,
			UUID businessId,
			UUID branchId,
			String name,
			String keyPrefix,
			String plainKey,
			String status,
			Instant createdAt) {
	}

	public record ApiRequestLogResponse(
			UUID id,
			UUID apiKeyId,
			UUID businessId,
			UUID branchId,
			String httpMethod,
			String endpoint,
			int httpStatus,
			boolean isSuccess,
			String ipAddress,
			String errorMessage,
			Instant createdAt) {
	}

	public record ExternalReviewDto(
			UUID id,
			UUID businessId,
			UUID branchId,
			UUID responseId,
			String commentText,
			String contactPurpose,
			boolean isUrgentCallback,
			int urgencyLevel,
			String status,
			Instant submittedAt) {
	}

	public record ExternalCustomerDto(
			UUID id,
			UUID businessId,
			UUID branchId,
			UUID customerId,
			String customerName,
			String customerPhone,
			String segment,
			Integer lastRating,
			int complaintCount,
			Instant lastInteractionAt) {
	}

	public record PagedResponse<T>(
			List<T> items,
			int page,
			int size,
			boolean hasMore) {
	}

}
