package com.cxshield.backend.abtest;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.abtest.AbTestDtos.AbTestDto;
import com.cxshield.backend.abtest.AbTestDtos.AbTestListResponse;
import com.cxshield.backend.abtest.AbTestDtos.UpsertAbTestRequest;

/**
 * SCRUM-490 (E34.3 / D6-09): REST API quản trị A/B test nội dung phễu & chọn phiên bản hiệu quả hơn.
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/ab-tests")
public class AbTestController {

	private final AbTestService service;

	public AbTestController(AbTestService service) {
		this.service = service;
	}

	@GetMapping
	public AbTestListResponse list(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId) {
		return service.listTests(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public AbTestDto create(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@RequestBody UpsertAbTestRequest request) {
		return service.createTest(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, request);
	}

	@PutMapping("/{testId}")
	public AbTestDto update(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@PathVariable UUID testId,
			@RequestBody UpsertAbTestRequest request) {
		return service.updateTest(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, testId, request);
	}

	@PostMapping("/{testId}/select-winner")
	public AbTestDto selectWinner(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@PathVariable UUID testId,
			@RequestParam String variantKey) {
		return service.selectWinner(
				jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, testId, variantKey);
	}

	@DeleteMapping("/{testId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(
			@AuthenticationPrincipal Jwt jwt,
			@PathVariable UUID businessId,
			@PathVariable UUID testId) {
		service.deleteTest(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, testId);
	}
}
