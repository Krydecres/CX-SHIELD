package com.cxshield.backend.platform;

import java.util.Map;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;

/**
 * Cờ tính năng hiệu lực cho cơ sở của người đang đăng nhập.
 * Ứng dụng khách gọi endpoint này để biết tính năng nào đang bật.
 */
@RestController
@RequestMapping("/api/v1/feature-flags")
public class FeatureFlagController {

	private final FeatureFlagService service;

	public FeatureFlagController(FeatureFlagService service) {
		this.service = service;
	}

	@GetMapping
	public ApiResponse<Map<String, Boolean>> effective(@AuthenticationPrincipal Jwt jwt) {
		return ApiResponse.success(service.effective(jwt.getTokenValue(), UUID.fromString(jwt.getSubject())));
	}
}
