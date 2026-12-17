package com.cxshield.backend.referral.analytics;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * SCRUM-295 (E25.3 / D5-07): DTO thống kê tỷ lệ chuyển đổi giới thiệu và xếp hạng đại sứ thương hiệu.
 */
public final class ReferralAnalyticsDtos {

	private ReferralAnalyticsDtos() {
	}

	public record ReferralAmbassadorItem(
			int rank,
			UUID referralId,
			UUID referrerCustomerId,
			String referrerName,
			String referrerPhone,
			String code,
			long clicks,
			long conversions,
			BigDecimal conversionRatePercent,
			String status,
			Instant lastConvertedAt) {
	}

	public record ReferralAnalyticsResponse(
			UUID businessId,
			UUID branchId,
			int days,
			long totalReferrals,
			long totalClicks,
			long totalConversions,
			BigDecimal conversionRatePercent,
			List<ReferralAmbassadorItem> topAmbassadors) {
	}
}
