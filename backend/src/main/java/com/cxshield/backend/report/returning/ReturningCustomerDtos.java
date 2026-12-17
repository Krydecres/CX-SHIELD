package com.cxshield.backend.report.returning;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * SCRUM-293 (E31.2 / D5-06): DTO báo cáo tỷ lệ khách hàng từng chê quay lại cơ sở.
 */
public final class ReturningCustomerDtos {

	private ReturningCustomerDtos() {
	}

	public record ReturningCustomerItem(
			String customerKey,
			String customerName,
			String customerPhone,
			UUID branchId,
			String branchName,
			int initialStarRating,
			Instant firstNegativeAt,
			int returnVisitCount,
			Instant lastReturnAt,
			Integer latestStarRating,
			boolean improvedToSatisfied,
			long daysToReturn) {
	}

	public record ReturningCustomerReportResponse(
			UUID businessId,
			UUID branchId,
			int days,
			long totalDetractors,
			long returnedCount,
			long improvedToSatisfiedCount,
			BigDecimal returnRatePercent,
			BigDecimal recoveryRatePercent,
			BigDecimal avgDaysToReturn,
			List<ReturningCustomerItem> returningCustomers) {
	}
}
