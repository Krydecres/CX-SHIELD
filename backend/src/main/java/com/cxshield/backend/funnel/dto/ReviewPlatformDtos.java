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

	/** SCRUM-302 (E21.2): cập nhật nhanh tỷ lệ % phân luồng cho các kênh đã cấu hình. */
	public record PlatformWeightItem(
			UUID id,
			String platformName,
			@NotNull(message = "Tỷ lệ điều hướng không được để trống")
			@DecimalMin(value = "0.00", message = "Tỷ lệ điều hướng phải từ 0 đến 100")
			@DecimalMax(value = "100.00", message = "Tỷ lệ điều hướng phải từ 0 đến 100")
			BigDecimal routingWeightPercent,
			boolean isActive) {
	}

	public record UpdatePlatformWeightsRequest(
			@NotNull(message = "Danh sách tỷ lệ không được để trống")
			@Valid List<PlatformWeightItem> weights) {
	}

	/** SCRUM-302 (E21.2): so sánh tỷ lệ cấu hình và tỷ lệ phân bổ thực tế theo từng nền tảng. */
	public record PlatformDistributionItem(
			UUID platformId,
			String platformName,
			boolean isActive,
			BigDecimal configuredWeightPercent,
			long assignedCount,
			long redirectClickedCount,
			BigDecimal actualSharePercent) {
	}

	public record PlatformDistributionResponse(
			UUID branchId,
			long totalAssigned,
			long totalRedirectClicks,
			List<PlatformDistributionItem> items) {
	}

}
