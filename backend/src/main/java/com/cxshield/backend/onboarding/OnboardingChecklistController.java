package com.cxshield.backend.onboarding;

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
import com.cxshield.backend.onboarding.OnboardingChecklistService.ChecklistResponse;
import com.cxshield.backend.onboarding.OnboardingChecklistService.MarkStepRequest;

/** SCRUM-470 / E33.2 — D6-05 Checklist thiết lập ban đầu. */
@RestController
@RequestMapping("/api/v1/onboarding-checklist")
public class OnboardingChecklistController {

	private final OnboardingChecklistService service;

	public OnboardingChecklistController(OnboardingChecklistService service) {
		this.service = service;
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	@GetMapping
	public ApiResponse<ChecklistResponse> get(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId) {
		return ApiResponse.success(service.getChecklist(jwt.getTokenValue(), userId(jwt), businessId));
	}

	@PostMapping("/{stepId}")
	public ApiResponse<ChecklistResponse> mark(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId,
			@PathVariable UUID stepId, @RequestBody MarkStepRequest request) {
		return ApiResponse.success("Đã cập nhật tiến độ.",
				service.markStep(jwt.getTokenValue(), userId(jwt), businessId, stepId,
						request != null && request.skipped()));
	}

	@PostMapping("/reset")
	public ApiResponse<ChecklistResponse> reset(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId) {
		return ApiResponse.success("Đã đặt lại checklist.",
				service.reset(jwt.getTokenValue(), userId(jwt), businessId));
	}
}
