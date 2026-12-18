package com.cxshield.backend.referral;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.referral.ReferralLandingDtos.ClaimReferralVoucherRequest;
import com.cxshield.backend.referral.ReferralLandingDtos.ClaimReferralVoucherResponse;
import com.cxshield.backend.referral.ReferralLandingDtos.ReferralLandingResponse;

import jakarta.servlet.http.HttpServletRequest;

/**
 * SCRUM-294 (E25.2 / M2-04): Endpoint công khai (không cần đăng nhập) cho trang nhận quà của người được giới thiệu.
 */
@RestController
@RequestMapping("/api/v1/public/referrals")
public class ReferralLandingController {

	private final ReferralLandingService service;

	public ReferralLandingController(ReferralLandingService service) {
		this.service = service;
	}

	@GetMapping("/{code}")
	public ApiResponse<ReferralLandingResponse> landing(@PathVariable String code,
			@RequestHeader(value = "User-Agent", required = false) String userAgent,
			HttpServletRequest httpRequest) {
		return ApiResponse.success(service.openLanding(code, extractIp(httpRequest), userAgent));
	}

	@PostMapping("/{code}/claim")
	public ApiResponse<ClaimReferralVoucherResponse> claim(@PathVariable String code,
			@RequestBody(required = false) ClaimReferralVoucherRequest request,
			@RequestHeader(value = "User-Agent", required = false) String userAgent,
			HttpServletRequest httpRequest) {
		ClaimReferralVoucherResponse response = service.claimVoucher(code, request, extractIp(httpRequest), userAgent);
		return ApiResponse.success(response.message(), response);
	}

	private static String extractIp(HttpServletRequest req) {
		if (req == null) {
			return null;
		}
		String forwarded = req.getHeader("X-Forwarded-For");
		if (forwarded != null && !forwarded.isBlank()) {
			return forwarded.split(",")[0].trim();
		}
		return req.getRemoteAddr();
	}
}
