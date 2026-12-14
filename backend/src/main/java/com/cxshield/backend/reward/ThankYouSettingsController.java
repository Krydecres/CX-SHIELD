package com.cxshield.backend.reward;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.reward.dto.RewardDtos.RewardSettingsResponse;
import com.cxshield.backend.reward.dto.RewardDtos.UpdateRewardSettingsRequest;

import jakarta.validation.Valid;

/**
 * API cấu hình thời gian gửi tin cảm ơn của cơ sở (E9.1).
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/reward-settings")
public class ThankYouSettingsController {

	private final ThankYouSettingsService service;

	public ThankYouSettingsController(ThankYouSettingsService service) {
		this.service = service;
	}

	@GetMapping
	public RewardSettingsResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return service.getSettings(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId);
	}

	@PutMapping
	public RewardSettingsResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@Valid @RequestBody UpdateRewardSettingsRequest request) {
		return service.updateDelayMinutes(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId,
				request.thankYouDelayMinutes());
	}

}
