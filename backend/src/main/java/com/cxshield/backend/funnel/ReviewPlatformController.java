package com.cxshield.backend.funnel;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.ReviewPlatformsResponse;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.SaveReviewPlatformsRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/branches/{branchId}/review-platforms")
public class ReviewPlatformController {

	private final ReviewPlatformService reviewPlatformService;

	public ReviewPlatformController(ReviewPlatformService reviewPlatformService) {
		this.reviewPlatformService = reviewPlatformService;
	}

	@GetMapping
	public ReviewPlatformsResponse list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId) {
		return reviewPlatformService.getPlatforms(jwt.getTokenValue(), branchId);
	}

	@PutMapping
	public ReviewPlatformsResponse save(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId,
			@Valid @RequestBody SaveReviewPlatformsRequest request) {
		UUID actorUserId = jwt.getSubject() != null && !jwt.getSubject().isBlank()
				? UUID.fromString(jwt.getSubject())
				: null;
		return reviewPlatformService.savePlatforms(jwt.getTokenValue(), actorUserId, branchId, request);
	}

}
