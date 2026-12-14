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
import com.cxshield.backend.platform.SaasMetricsService.ChannelAssignmentView;
import com.cxshield.backend.platform.SaasMetricsService.ChannelRequest;
import com.cxshield.backend.platform.SaasMetricsService.SaasMetricsView;

/** D6-11 / E36.2 — doanh thu & chỉ số tăng trưởng SaaS (PLATFORM_ADMIN). */
@RestController
@RequestMapping("/api/v1/platform/saas-metrics")
public class SaasMetricsController {

	private final SaasMetricsService service;

	public SaasMetricsController(SaasMetricsService service) {
		this.service = service;
	}

	@GetMapping
	public ApiResponse<SaasMetricsView> dashboard(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) Integer months) {
		return ApiResponse.success(service.dashboard(jwt, months));
	}

	@GetMapping("/channels")
	public ApiResponse<List<ChannelAssignmentView>> channels(@AuthenticationPrincipal Jwt jwt) {
		return ApiResponse.success(service.channels(jwt));
	}

	@PostMapping("/channels/{businessId}")
	public ApiResponse<ChannelAssignmentView> assignChannel(@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId, @RequestBody(required = false) ChannelRequest request) {
		return ApiResponse.success("Đã cập nhật kênh bán.", service.assignChannel(jwt, businessId, request));
	}
}
