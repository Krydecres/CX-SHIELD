package com.cxshield.backend.pos;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.pos.PosSurveyService.SurveySettingsRequest;
import com.cxshield.backend.pos.PosSurveyService.SurveySettingsResponse;

/** D5-08 · Cấu hình QR trên bill và tin ZNS khảo sát sau thanh toán (E10.2 · SCRUM-285). */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/branches/{branchId}/pos-integrations/{integrationId}/survey-settings")
public class PosSurveyController {

	private final PosSurveyService service;

	public PosSurveyController(PosSurveyService service) {
		this.service = service;
	}

	@GetMapping
	public SurveySettingsResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID integrationId) {
		return service.get(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, branchId, integrationId);
	}

	@PutMapping
	public SurveySettingsResponse save(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID integrationId, @RequestBody SurveySettingsRequest request) {
		return service.save(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, branchId, integrationId,
				request);
	}

}
