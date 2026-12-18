package com.cxshield.backend.nps;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * SCRUM-489 (E34.2 / D6-08 & M6-01): DTO đo lường chỉ số NPS (0–10) song song điểm sao CSAT.
 */
public final class NpsDtos {

	private NpsDtos() {
	}

	public static final String SEGMENT_PROMOTER = "PROMOTER";
	public static final String SEGMENT_PASSIVE = "PASSIVE";
	public static final String SEGMENT_DETRACTOR = "DETRACTOR";

	public record NpsSettingsDto(
			UUID businessId,
			boolean npsEnabled,
			String questionPrompt,
			Instant updatedAt) {
	}

	public record UpdateNpsSettingsRequest(
			Boolean npsEnabled,
			String questionPrompt) {
	}

	public record BranchNpsComparisonDto(
			UUID branchId,
			String branchName,
			int npsScore,
			double avgCsat,
			int totalResponses,
			int promoters,
			int passives,
			int detractors) {
	}

	public record PeriodTrendPointDto(
			String periodLabel,
			int npsScore,
			double avgCsat,
			int totalResponses) {
	}

	public record NpsResponseItemDto(
			UUID id,
			UUID branchId,
			String branchName,
			String customerName,
			int npsScore,
			Integer csatRating,
			String segment,
			String commentText,
			Instant submittedAt) {
	}

	public record NpsAnalyticsResponse(
			boolean npsEnabled,
			String questionPrompt,
			int periodDays,
			int npsScore,
			Integer previousNpsScore,
			Integer deltaNps,
			double avgCsat,
			int totalResponses,
			int promoters,
			int passives,
			int detractors,
			double promoterPct,
			double passivePct,
			double detractorPct,
			List<BranchNpsComparisonDto> branches,
			List<PeriodTrendPointDto> trend,
			List<NpsResponseItemDto> recentResponses,
			boolean canManage) {
	}

	public record SubmitNpsRequest(
			UUID branchId,
			String branchName,
			String customerName,
			String customerPhone,
			Integer npsScore,
			Integer csatRating,
			String commentText) {
	}

	public record SubmitNpsResponse(
			UUID id,
			int npsScore,
			Integer csatRating,
			String segment,
			Instant submittedAt) {
	}
}
