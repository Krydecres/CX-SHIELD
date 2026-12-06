package com.cxshield.backend.reward.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class RewardDtos {

	private RewardDtos() {
	}

	public record RewardResponse(UUID id, UUID businessId, String name, String type, long value, Integer quantityLimit,
			OffsetDateTime expiresAt, String conditions, int pointsCost, OffsetDateTime createdAt,
			OffsetDateTime updatedAt) {
	}

	public record SaveRewardRequest(@NotBlank @Size(max = 255) String name, @NotBlank @Size(max = 80) String type,
			@NotNull @PositiveOrZero Long value, @Positive Integer quantityLimit, OffsetDateTime expiresAt,
			@Size(max = 2000) String conditions, @PositiveOrZero Integer pointsCost) {
	}

}
