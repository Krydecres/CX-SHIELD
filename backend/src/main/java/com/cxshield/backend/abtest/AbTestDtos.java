package com.cxshield.backend.abtest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * SCRUM-490 (E34.3 / D6-09): DTO cho A/B test nội dung phễu & đo tỷ lệ chuyển đổi từng phiên bản.
 */
public final class AbTestDtos {

	private AbTestDtos() {
	}

	public static final String STATUS_RUNNING = "RUNNING";
	public static final String STATUS_PAUSED = "PAUSED";
	public static final String STATUS_CONCLUDED = "CONCLUDED";

	public static final String POS_TOP = "TOP";
	public static final String POS_BOTTOM = "BOTTOM";
	public static final String POS_STICKY_BOTTOM = "STICKY_BOTTOM";

	public static final String EVENT_SURVEY_COMPLETED = "SURVEY_COMPLETED";
	public static final String EVENT_GOOGLE_CLICKED = "GOOGLE_CLICKED";

	public record AbTestVariantDto(
			UUID id,
			String variantKey,
			int trafficWeight,
			String headlineText,
			String ctaText,
			String bannerImageUrl,
			String buttonPosition,
			int impressions,
			int surveyCompletions,
			int googleClicks,
			double completionRatePct,
			double googleCtrPct) {
	}

	public record AbTestDto(
			UUID id,
			UUID businessId,
			UUID branchId,
			String name,
			String status,
			String winnerVariantKey,
			String recommendedWinner,
			AbTestVariantDto variantA,
			AbTestVariantDto variantB,
			Instant createdAt,
			Instant updatedAt,
			Instant concludedAt) {
	}

	public record AbTestListResponse(
			List<AbTestDto> items,
			int runningCount,
			boolean canManage) {
	}

	public record VariantInputRequest(
			Integer trafficWeight,
			String headlineText,
			String ctaText,
			String bannerImageUrl,
			String buttonPosition) {
	}

	public record UpsertAbTestRequest(
			UUID branchId,
			String name,
			String status,
			VariantInputRequest variantA,
			VariantInputRequest variantB) {
	}

	public record AssignVariantResponse(
			UUID testId,
			AbTestVariantDto assignedVariant) {
	}
}
