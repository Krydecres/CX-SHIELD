package com.cxshield.backend.referral;

import java.time.Instant;
import java.util.UUID;

/**
 * SCRUM-294 (E25.2 / M2-04): DTO cho trang Landing Page nhận quà của người được giới thiệu.
 */
public final class ReferralLandingDtos {

	private ReferralLandingDtos() {
	}

	public record ReferralLandingResponse(
			UUID referralId,
			String code,
			UUID businessId,
			String businessName,
			String branchName,
			String primaryColor,
			String logoUrl,
			String referrerDisplayName,
			String rewardName,
			String rewardDescription,
			String rewardType,
			Integer rewardValue,
			String status,
			long totalClicks,
			long totalClaims) {
	}

	public record ClaimReferralVoucherRequest(
			String refereePhone,
			String refereeName) {
	}

	public record ClaimReferralVoucherResponse(
			UUID referralId,
			String code,
			UUID voucherId,
			String voucherCode,
			String rewardName,
			String rewardType,
			Integer rewardValue,
			String businessName,
			Instant expiresAt,
			boolean alreadyClaimed,
			String message) {
	}
}
