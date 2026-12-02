package com.cxshield.backend.apikey;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.apikey.dto.ApiKeyDtos.ApiKeyResponse;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.ApiRequestLogResponse;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.CreateApiKeyRequest;
import com.cxshield.backend.apikey.dto.ApiKeyDtos.CreateApiKeyResponse;

import jakarta.validation.Valid;

/**
 * API quản lý API Key & Request Logs theo chi nhánh (E23.1 · D5-13).
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/branches/{branchId}/api-keys")
public class ApiKeyController {

	private final ApiKeyService apiKeyService;

	public ApiKeyController(ApiKeyService apiKeyService) {
		this.apiKeyService = apiKeyService;
	}

	@GetMapping
	public List<ApiKeyResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId) {
		return apiKeyService.listKeys(jwt.getTokenValue(), businessId, branchId);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public CreateApiKeyResponse create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @Valid @RequestBody CreateApiKeyRequest request) {
		return apiKeyService.createKey(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, branchId,
				request);
	}

	@PostMapping("/{keyId}/revoke")
	public ApiKeyResponse revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID keyId) {
		return apiKeyService.revokeKey(jwt.getTokenValue(), businessId, branchId, keyId);
	}

	@PostMapping("/{keyId}/regenerate")
	public CreateApiKeyResponse regenerate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable UUID keyId) {
		return apiKeyService.regenerateKey(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, branchId,
				keyId);
	}

	@GetMapping("/logs")
	public List<ApiRequestLogResponse> logs(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @RequestParam(defaultValue = "50") int limit) {
		return apiKeyService.listLogs(jwt.getTokenValue(), businessId, branchId, limit);
	}

}
