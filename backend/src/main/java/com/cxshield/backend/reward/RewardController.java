package com.cxshield.backend.reward;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.reward.dto.RewardDtos.FrequencyLimitResponse;
import com.cxshield.backend.reward.dto.RewardDtos.RewardResponse;
import com.cxshield.backend.reward.dto.RewardDtos.SaveRewardRequest;
import com.cxshield.backend.reward.dto.RewardDtos.UpdateFrequencyLimitRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/businesses/{businessId}/rewards")
public class RewardController {

	private final RewardService rewardService;

	public RewardController(RewardService rewardService) {
		this.rewardService = rewardService;
	}

	@GetMapping
	public List<RewardResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return rewardService.list(jwt.getTokenValue(), businessId);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public RewardResponse create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@Valid @RequestBody SaveRewardRequest request) {
		return rewardService.create(jwt.getTokenValue(), businessId, request);
	}

	@PutMapping("/{rewardId}")
	public RewardResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID rewardId, @Valid @RequestBody SaveRewardRequest request) {
		return rewardService.update(jwt.getTokenValue(), businessId, rewardId, request);
	}

	/** SCRUM-167 (E19.2): giới hạn tần suất nhận voucher theo SĐT. */
	@GetMapping("/frequency-limit")
	public FrequencyLimitResponse getFrequencyLimit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return rewardService.getFrequencyLimit(jwt.getTokenValue(), businessId);
	}

	@PutMapping("/frequency-limit")
	public FrequencyLimitResponse updateFrequencyLimit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@Valid @RequestBody UpdateFrequencyLimitRequest request) {
		return rewardService.updateFrequencyLimit(jwt.getTokenValue(), businessId, request);
	}

}
