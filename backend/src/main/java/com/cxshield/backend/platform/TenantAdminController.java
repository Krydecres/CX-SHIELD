package com.cxshield.backend.platform;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.platform.TenantAdminService.ExtendRequest;
import com.cxshield.backend.platform.TenantAdminService.ReasonRequest;
import com.cxshield.backend.platform.TenantAdminService.TenantStats;
import com.cxshield.backend.platform.TenantAdminService.TenantView;

/** D6-10 / E36.1 — console quản trị cơ sở thuê bao (PLATFORM_ADMIN). */
@RestController
@RequestMapping("/api/v1/platform/tenants")
public class TenantAdminController {

	private final TenantAdminService service;

	public TenantAdminController(TenantAdminService service) {
		this.service = service;
	}

	@GetMapping
	public ApiResponse<List<TenantView>> list(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String state, @RequestParam(required = false) String search) {
		return ApiResponse.success(service.list(jwt, state, search));
	}

	@GetMapping("/stats")
	public ApiResponse<TenantStats> stats(@AuthenticationPrincipal Jwt jwt) {
		return ApiResponse.success(service.stats(jwt));
	}

	@PostMapping("/{businessId}/extend")
	public ApiResponse<TenantView> extend(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestBody(required = false) ExtendRequest request) {
		return ApiResponse.success("Đã gia hạn thuê bao.",
				service.extend(jwt, businessId, request == null ? null : request.days(),
						request == null ? null : request.note()));
	}

	@PostMapping("/{businessId}/suspend")
	public ApiResponse<TenantView> suspend(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestBody(required = false) ReasonRequest request) {
		return ApiResponse.success("Đã tạm khoá cơ sở.",
				service.suspend(jwt, businessId, request == null ? null : request.reason()));
	}

	@PostMapping("/{businessId}/reactivate")
	public ApiResponse<TenantView> reactivate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestBody(required = false) ReasonRequest request) {
		return ApiResponse.success("Đã mở lại cơ sở.",
				service.reactivate(jwt, businessId, request == null ? null : request.reason()));
	}
}
