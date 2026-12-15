package com.cxshield.backend.security;

import java.util.List;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.security.SecurityFraudDtos.BlockIpRequest;
import com.cxshield.backend.security.SecurityFraudDtos.BlockedIpResponse;
import com.cxshield.backend.security.SecurityFraudDtos.RateLimitSettingsResponse;
import com.cxshield.backend.security.SecurityFraudDtos.UpdateRateLimitRequest;

import jakarta.validation.Valid;

/**
 * SCRUM-166 (E19.1): API cấu hình chống gian lận cho màn /fraud —
 * hạn mức rate-limit và danh sách IP bị chặn. Chỉ OWNER/ADMIN của cơ sở.
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/security/fraud")
public class SecurityFraudController {

	private final SecurityFraudService service;

	public SecurityFraudController(SecurityFraudService service) {
		this.service = service;
	}

	@GetMapping("/rate-limit")
	public RateLimitSettingsResponse getRateLimit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return service.getRateLimitSettings(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId);
	}

	@PutMapping("/rate-limit")
	public RateLimitSettingsResponse updateRateLimit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@Valid @RequestBody UpdateRateLimitRequest request) {
		return service.updateRateLimitSettings(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId,
				request);
	}

	@GetMapping("/blocked-ips")
	public List<BlockedIpResponse> listBlockedIps(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return service.listBlockedIps(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId);
	}

	@PostMapping("/blocked-ips")
	@ResponseStatus(HttpStatus.CREATED)
	public BlockedIpResponse blockIp(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@Valid @RequestBody BlockIpRequest request) {
		return service.blockIp(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, request);
	}

	@DeleteMapping("/blocked-ips/{id}")
	public ApiResponse<Void> unblockIp(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID id) {
		service.unblockIp(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, id);
		return ApiResponse.success("Đã mở chặn IP.", null);
	}

	@PostMapping("/blocked-ips/{id}/unblock")
	public ApiResponse<Void> unblockIpAlias(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID id) {
		service.unblockIp(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, id);
		return ApiResponse.success("Đã mở chặn IP.", null);
	}

}
