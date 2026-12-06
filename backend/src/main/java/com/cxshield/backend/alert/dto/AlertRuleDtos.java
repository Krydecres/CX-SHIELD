package com.cxshield.backend.alert.dto;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public final class AlertRuleDtos {

	private AlertRuleDtos() {
	}

	public record CrisisRuleResponse(
			UUID branchId,
			int oneStarCount,
			int timeWindowMinutes,
			BigDecimal satisfactionThreshold,
			boolean enabled) {
	}

	public record SaveCrisisRuleRequest(
			@NotNull @Min(1) @Max(100) Integer oneStarCount,
			@NotNull @Min(1) @Max(1440) Integer timeWindowMinutes,
			@NotNull @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal satisfactionThreshold,
			boolean enabled) {
	}
}
