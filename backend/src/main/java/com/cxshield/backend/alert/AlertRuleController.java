package com.cxshield.backend.alert;

import static com.cxshield.backend.alert.dto.AlertRuleDtos.CrisisRuleResponse;
import static com.cxshield.backend.alert.dto.AlertRuleDtos.SaveCrisisRuleRequest;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;

import jakarta.validation.Valid;

@Validated
@RestController
@RequestMapping("/api/v1/branches/{branchId}/alert-rules/crisis")
public class AlertRuleController {

	private final AlertRuleService alertRuleService;

	public AlertRuleController(AlertRuleService alertRuleService) {
		this.alertRuleService = alertRuleService;
	}

	@GetMapping
	public CrisisRuleResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId) {
		return alertRuleService.get(jwt.getTokenValue(), branchId);
	}

	@PutMapping
	public CrisisRuleResponse save(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId,
			@Valid @RequestBody SaveCrisisRuleRequest request) {
		return alertRuleService.save(jwt.getTokenValue(), branchId, request);
	}
}
