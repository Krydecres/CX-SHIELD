package com.cxshield.backend.platform;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.platform.FeatureFlagService.CreateRequest;
import com.cxshield.backend.platform.FeatureFlagService.FlagView;
import com.cxshield.backend.platform.FeatureFlagService.OverrideRequest;
import com.cxshield.backend.platform.FeatureFlagService.UpdateRequest;

/** D6-12 / E36.3 — quản lý cờ tính năng (PLATFORM_ADMIN). */
@RestController
@RequestMapping("/api/v1/platform/feature-flags")
public class FeatureFlagAdminController {

	private final FeatureFlagService service;

	public FeatureFlagAdminController(FeatureFlagService service) {
		this.service = service;
	}

	@GetMapping
	public ApiResponse<List<FlagView>> list(@AuthenticationPrincipal Jwt jwt) {
		return ApiResponse.success(service.list(jwt));
	}

	@PostMapping
	public ApiResponse<FlagView> create(@AuthenticationPrincipal Jwt jwt,
			@RequestBody(required = false) CreateRequest request) {
		return ApiResponse.success("Đã tạo cờ tính năng.", service.create(jwt, request));
	}

	@PutMapping("/{flagId}")
	public ApiResponse<FlagView> update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID flagId,
			@RequestBody(required = false) UpdateRequest request) {
		return ApiResponse.success("Đã cập nhật cờ tính năng.", service.update(jwt, flagId, request));
	}

	@PostMapping("/{flagId}/overrides")
	public ApiResponse<FlagView> setOverride(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID flagId,
			@RequestBody(required = false) OverrideRequest request) {
		return ApiResponse.success("Đã lưu ghi đè.", service.setOverride(jwt, flagId, request));
	}

	@DeleteMapping("/overrides/{overrideId}")
	public ApiResponse<Void> removeOverride(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID overrideId) {
		service.removeOverride(jwt, overrideId);
		return ApiResponse.success("Đã bỏ ghi đè.", null);
	}
}
