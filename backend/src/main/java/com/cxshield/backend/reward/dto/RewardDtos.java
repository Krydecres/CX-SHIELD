package com.cxshield.backend.reward.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * DTO cho luồng thu thập SĐT và nhận ưu đãi M2-01 (E9.1).
 */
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

	public record ClaimRewardRequest(
			@NotNull(message = "Thiếu mã cơ sở.")
			UUID businessId,
			@NotBlank(message = "Vui lòng nhập số điện thoại.")
			@Pattern(regexp = "^(\\+84|0)[0-9]{9,10}$",
					message = "Số điện thoại không hợp lệ (ví dụ 0901234567 hoặc +84901234567).")
			String phone,
			@NotBlank(message = "Vui lòng chọn kênh nhận tin.")
			@Pattern(regexp = "^(ZALO|SMS)$", message = "Kênh nhận tin chỉ hỗ trợ ZALO hoặc SMS.")
			String channel,
			UUID rewardId,
			Integer delayMinutes) {
	}

	public record ClaimRewardResponse(UUID customerId, UUID voucherId, String voucherCode, UUID messageId,
			String channel, String messageStatus, boolean simulated, OffsetDateTime scheduledAt,
			OffsetDateTime sentAt, String messagePreview, String notice) {
	}

	public record RewardSettingsResponse(UUID businessId, int thankYouDelayMinutes) {
	}

	public record UpdateRewardSettingsRequest(
			@NotNull(message = "Vui lòng nhập thời gian gửi.")
			@Min(value = 0, message = "Thời gian gửi tối thiểu là 0 phút.")
			@Max(value = 1440, message = "Thời gian gửi tối đa là 1440 phút (24 giờ).")
			Integer thankYouDelayMinutes) {
	}

}
