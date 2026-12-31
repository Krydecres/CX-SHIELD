package com.cxshield.backend.referral.analytics;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.referral.analytics.ReferralAnalyticsDtos.ReferralAnalyticsResponse;

/**
 * SCRUM-295 (E25.3 / D5-07): API thống kê tỷ lệ chuyển đổi giới thiệu và xếp hạng đại sứ thương hiệu.
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/referrals")
public class ReferralAnalyticsController {

	private final ReferralAnalyticsService service;

	public ReferralAnalyticsController(ReferralAnalyticsService service) {
		this.service = service;
	}

	@GetMapping("/analytics")
	public ApiResponse<ReferralAnalyticsResponse> analytics(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@RequestParam(required = false) UUID branchId,
			@RequestParam(required = false) Integer days,
			@RequestParam(required = false) Integer limit) {
		return ApiResponse.success(service.getAnalytics(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()),
				businessId, branchId, days, limit));
	}
}
