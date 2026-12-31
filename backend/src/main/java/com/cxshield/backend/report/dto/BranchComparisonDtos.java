package com.cxshield.backend.report.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class BranchComparisonDtos {

	private BranchComparisonDtos() {
	}

	/** Mọi tỷ lệ là phần trăm 0–100, null khi mẫu số bằng 0. Thời gian xử lý tính bằng phút. */
	public record BranchComparisonResponse(LocalDate from, LocalDate to, ComparisonTotals totals,
			List<BranchMetrics> branches) {
	}

	public record ComparisonTotals(long scanCount, long ratedCount, long satisfiedCount, Double satisfactionRate,
			long redirectCount, Double redirectRate, long complaintCount, long resolvedCount, Double resolvedRate,
			Double avgResolveMinutes) {
	}

	public record BranchMetrics(UUID branchId, String branchCode, String branchName, long scanCount, long ratedCount,
			long satisfiedCount, Double satisfactionRate, long redirectCount, Double redirectRate, long complaintCount,
			long resolvedCount, Double resolvedRate, Double avgResolveMinutes, int rank) {

		public BranchMetrics withRank(int newRank) {
			return new BranchMetrics(branchId, branchCode, branchName, scanCount, ratedCount, satisfiedCount,
					satisfactionRate, redirectCount, redirectRate, complaintCount, resolvedCount, resolvedRate,
					avgResolveMinutes, newRank);
		}
	}

}
