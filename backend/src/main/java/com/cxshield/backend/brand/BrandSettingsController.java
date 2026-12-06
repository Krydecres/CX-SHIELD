package com.cxshield.backend.brand;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.brand.dto.BrandDtos.BrandSettingsResponse;
import com.cxshield.backend.brand.dto.BrandDtos.UpdateBrandSettingsRequest;

import jakarta.validation.Valid;

/**
 * API cấu hình thương hiệu trang khảo sát (SCRUM-276 / D3-06).
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/brand-settings")
public class BrandSettingsController {

	private final BrandSettingsService service;

	public BrandSettingsController(BrandSettingsService service) {
		this.service = service;
	}

	@GetMapping
	public BrandSettingsResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return service.getBrandSettings(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId);
	}

	@PutMapping
	public BrandSettingsResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@Valid @RequestBody UpdateBrandSettingsRequest request) {
		return service.updateBrandSettings(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, request);
	}

}
