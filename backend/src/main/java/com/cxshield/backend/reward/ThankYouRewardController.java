package com.cxshield.backend.reward;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.reward.dto.RewardDtos.ClaimRewardRequest;
import com.cxshield.backend.reward.dto.RewardDtos.ClaimRewardResponse;

import jakarta.validation.Valid;

/**
 * API công khai cho màn hình M2-01 Nhận ưu đãi (E9.1).
 */
@RestController
@RequestMapping("/api/v1/public/rewards")
public class ThankYouRewardController {

	private final ThankYouRewardService service;

	public ThankYouRewardController(ThankYouRewardService service) {
		this.service = service;
	}

	@PostMapping("/claim")
	@ResponseStatus(HttpStatus.CREATED)
	public ClaimRewardResponse claim(@Valid @RequestBody ClaimRewardRequest request) {
		return service.claimReward(request);
	}

}
