package com.cxshield.backend.platform;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiResponse;
import com.cxshield.backend.platform.SupportAccessService.GrantRequest;
import com.cxshield.backend.platform.SupportAccessService.GrantView;

/** D6-12 / E36.3 — phiên truy cập hỗ trợ có kiểm soát (PLATFORM_ADMIN). */
@RestController
@RequestMapping("/api/v1/platform/support-access")
public class SupportAccessController {

	private final SupportAccessService service;

	public SupportAccessController(SupportAccessService service) {
		this.service = service;
	}

	@GetMapping
	public ApiResponse<List<GrantView>> list(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String state) {
		return ApiResponse.success(service.list(jwt, state));
	}

	@GetMapping("/active")
	public ApiResponse<Map<String, Object>> active(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) UUID businessId) {
		return ApiResponse.success(service.active(jwt, businessId));
	}

	@PostMapping
	public ApiResponse<GrantView> grant(@AuthenticationPrincipal Jwt jwt,
			@RequestBody(required = false) GrantRequest request) {
		return ApiResponse.success("Đã mở phiên hỗ trợ.", service.grant(jwt, request));
	}

	@PostMapping("/{grantId}/end")
	public ApiResponse<GrantView> end(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID grantId) {
		return ApiResponse.success("Đã kết thúc phiên hỗ trợ.", service.end(jwt, grantId));
	}

	/**
	 * Vào cơ sở dưới quyền hỗ trợ. Trả về cơ sở đang mở để giao diện chuyển sang;
	 * quyền đọc dữ liệu chỉ tồn tại trong thời hạn của phiên.
	 */
	@PostMapping("/{grantId}/enter")
	public ApiResponse<Map<String, Object>> enter(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID grantId) {
		return ApiResponse.success("Đang mở cơ sở dưới quyền hỗ trợ.", service.enter(jwt, grantId));
	}
}
