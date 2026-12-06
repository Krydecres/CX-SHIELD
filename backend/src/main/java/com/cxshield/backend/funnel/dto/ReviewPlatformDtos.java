package com.cxshield.backend.funnel.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public final class ReviewPlatformDtos {

	private ReviewPlatformDtos() {
	}

	public record ReviewPlatformItemDto(
			UUID id,
			@NotBlank(message = "Tên nền tảng không được để trống") String platformName,
			String googlePlaceId,
			String reviewDirectUrl,
			String placeName,
			String placeAddress,
			String connectionStatus,
			@NotNull(message = "Tỷ lệ điều hướng không được để trống")
			@DecimalMin(value = "0.00", message = "Tỷ lệ điều hướng phải từ 0 đến 100")
			@DecimalMax(value = "100.00", message = "Tỷ lệ điều hướng phải từ 0 đến 100")
			BigDecimal routingWeightPercent,
			boolean isActive) {
	}

	public record SaveReviewPlatformsRequest(
			@NotNull(message = "Danh sách kênh đánh giá không được để trống")
			@Valid List<ReviewPlatformItemDto> platforms) {
	}

	public record ReviewPlatformsResponse(
			UUID branchId,
			List<ReviewPlatformItemDto> platforms) {
	}

}
