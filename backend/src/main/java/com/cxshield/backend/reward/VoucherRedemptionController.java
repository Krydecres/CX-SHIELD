package com.cxshield.backend.reward;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.reward.VoucherRedemptionService.RedemptionRequest;
import com.cxshield.backend.reward.VoucherRedemptionService.RedemptionResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/businesses/{businessId}/voucher-redemptions")
public class VoucherRedemptionController {

	private final VoucherRedemptionService service;

	public VoucherRedemptionController(VoucherRedemptionService service) {
		this.service = service;
	}

	@PostMapping
	public RedemptionResponse redeem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@Valid @RequestBody RedemptionRequest request) {
		return service.redeem(jwt.getTokenValue(), businessId, request);
	}

}
