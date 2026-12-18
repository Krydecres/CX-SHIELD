package com.cxshield.backend.nps;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.nps.NpsDtos.NpsAnalyticsResponse;
import com.cxshield.backend.nps.NpsDtos.NpsSettingsDto;
import com.cxshield.backend.nps.NpsDtos.UpdateNpsSettingsRequest;

/**
 * SCRUM-489 (E34.2 / D6-08): REST API thống kê chỉ số NPS theo chi nhánh & theo kỳ, bật/tắt câu hỏi NPS.
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/nps")
public class NpsController {

	private final NpsService service;

	public NpsController(NpsService service) {
		this.service = service;
	}

	@GetMapping("/analytics")
	public NpsAnalyticsResponse analytics(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@RequestParam(required = false) Integer periodDays,
			@RequestParam(required = false) UUID branchId) {
		return service.getAnalytics(
				jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, periodDays, branchId);
	}

	@PutMapping("/settings")
	public NpsSettingsDto updateSettings(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@RequestBody UpdateNpsSettingsRequest request) {
		return service.updateSettings(
				jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, request);
	}
}
