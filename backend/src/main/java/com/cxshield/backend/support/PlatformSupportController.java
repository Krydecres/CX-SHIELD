package com.cxshield.backend.support;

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
import com.cxshield.backend.support.PlatformSupportService.PlatformStats;
import com.cxshield.backend.support.PlatformSupportService.PlatformTicketDetail;
import com.cxshield.backend.support.PlatformSupportService.PlatformTicketView;
import com.cxshield.backend.support.PlatformSupportService.ReplyRequest;
import com.cxshield.backend.support.PlatformSupportService.StatusRequest;

/** D6-13 / E36.4 — console vận hành nền tảng cho ticket hỗ trợ (PLATFORM_ADMIN). */
@RestController
@RequestMapping("/api/v1/platform/support-tickets")
public class PlatformSupportController {

	private final PlatformSupportService service;

	public PlatformSupportController(PlatformSupportService service) {
		this.service = service;
	}

	@GetMapping("/access")
	public ApiResponse<Map<String, Boolean>> access(@AuthenticationPrincipal Jwt jwt) {
		return ApiResponse.success(Map.of("platformAdmin", service.hasAccess(jwt)));
	}

	@GetMapping
	public ApiResponse<List<PlatformTicketView>> list(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(required = false) String status, @RequestParam(required = false) String severity) {
		return ApiResponse.success(service.list(jwt, status, severity));
	}

	@GetMapping("/stats")
	public ApiResponse<PlatformStats> stats(@AuthenticationPrincipal Jwt jwt) {
		return ApiResponse.success(service.stats(jwt));
	}

	@GetMapping("/{ticketId}")
	public ApiResponse<PlatformTicketDetail> detail(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID ticketId) {
		return ApiResponse.success(service.detail(jwt, ticketId));
	}

	@PostMapping("/{ticketId}/reply")
	public ApiResponse<PlatformTicketView> reply(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID ticketId,
			@RequestBody ReplyRequest request) {
		return ApiResponse.success("Đã gửi phản hồi.",
				service.reply(jwt, ticketId, request == null ? null : request.content()));
	}

	@PostMapping("/{ticketId}/status")
	public ApiResponse<PlatformTicketView> changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID ticketId,
			@RequestBody StatusRequest request) {
		return ApiResponse.success("Đã cập nhật trạng thái.",
				service.changeStatus(jwt, ticketId, request == null ? null : request.status()));
	}
}
