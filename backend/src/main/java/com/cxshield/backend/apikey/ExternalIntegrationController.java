package com.cxshield.backend.apikey;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.apikey.ApiKeyRepository.ApiKeyRow;

import jakarta.servlet.http.HttpServletRequest;

/**
 * API tích hợp bên ngoài xác thực bằng header X-API-Key (E23.1).
 */
@RestController
@RequestMapping("/api/v1/external")
public class ExternalIntegrationController {

	private static final String API_KEY_HEADER = "X-API-Key";

	private final ApiKeyService apiKeyService;

	public ExternalIntegrationController(ApiKeyService apiKeyService) {
		this.apiKeyService = apiKeyService;
	}

	@GetMapping("/reviews")
	public ResponseEntity<?> exportReviews(
			@RequestHeader(value = API_KEY_HEADER, required = false) String apiKey,
			@RequestParam(required = false) UUID branchId,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "50") int size,
			HttpServletRequest request) {
		return handleExternalRequest(apiKey, branchId, request,
				key -> apiKeyService.exportReviews(key.businessId(), key.branchId(), page, size));
	}

	@GetMapping("/customers")
	public ResponseEntity<?> exportCustomers(
			@RequestHeader(value = API_KEY_HEADER, required = false) String apiKey,
			@RequestParam(required = false) UUID branchId,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "50") int size,
			HttpServletRequest request) {
		return handleExternalRequest(apiKey, branchId, request,
				key -> apiKeyService.exportCustomers(key.businessId(), key.branchId(), page, size));
	}

	private ResponseEntity<?> handleExternalRequest(String rawKey, UUID requestedBranchId, HttpServletRequest request,
			java.util.function.Function<ApiKeyRow, Object> handler) {
		String method = request.getMethod();
		String endpoint = request.getRequestURI();
		String ipAddress = extractClientIp(request);

		if (rawKey == null || rawKey.isBlank()) {
			apiKeyService.logRequest(null, null, null, method, endpoint, 401, false, ipAddress,
					"Thiếu header X-API-Key.");
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
					.body(Map.of("code", "MISSING_API_KEY", "message", "Thiếu header X-API-Key."));
		}

		Optional<ApiKeyRow> authenticated = apiKeyService.authenticate(rawKey);
		if (authenticated.isEmpty()) {
			apiKeyService.logRequest(null, null, null, method, endpoint, 401, false, ipAddress,
					"API Key không hợp lệ hoặc đã bị thu hồi.");
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
					.body(Map.of("code", "INVALID_API_KEY", "message", "API Key không hợp lệ hoặc đã bị thu hồi."));
		}

		ApiKeyRow key = authenticated.get();
		if (requestedBranchId != null && !requestedBranchId.equals(key.branchId())) {
			apiKeyService.logRequest(key.id(), key.businessId(), key.branchId(), method, endpoint, 403, false,
					ipAddress, "Không được phép truy cập dữ liệu chi nhánh khác.");
			return ResponseEntity.status(HttpStatus.FORBIDDEN)
					.body(Map.of("code", "BRANCH_FORBIDDEN", "message",
							"API Key không có quyền truy cập chi nhánh này."));
		}

		Object result = handler.apply(key);
		apiKeyService.logRequest(key.id(), key.businessId(), key.branchId(), method, endpoint, 200, true, ipAddress,
				null);
		return ResponseEntity.ok(result);
	}

	private static String extractClientIp(HttpServletRequest request) {
		String forwarded = request.getHeader("X-Forwarded-For");
		if (forwarded != null && !forwarded.isBlank()) {
			return forwarded.split(",")[0].trim();
		}
		return request.getRemoteAddr();
	}

}
