package com.cxshield.backend.support;

import java.util.List;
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
import com.cxshield.backend.support.SupportTicketRepository.TicketRow;
import com.cxshield.backend.support.SupportTicketService.CreateTicketRequest;
import com.cxshield.backend.support.SupportTicketService.ReplyRequest;
import com.cxshield.backend.support.SupportTicketService.StatusRequest;
import com.cxshield.backend.support.SupportTicketService.TicketDetail;
import com.cxshield.backend.support.SupportTicketService.TicketStats;

/** SCRUM-471 / E33.3 — D6-06 Gửi yêu cầu hỗ trợ & theo dõi ticket. */
@RestController
@RequestMapping("/api/v1/support-tickets")
public class SupportTicketController {

	private final SupportTicketService service;

	public SupportTicketController(SupportTicketService service) {
		this.service = service;
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	@PostMapping
	public ApiResponse<TicketRow> create(@AuthenticationPrincipal Jwt jwt, @RequestBody CreateTicketRequest request) {
		return ApiResponse.success("Đã gửi yêu cầu hỗ trợ.",
				service.create(jwt.getTokenValue(), userId(jwt), request));
	}

	@GetMapping
	public ApiResponse<List<TicketRow>> list(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId,
			@RequestParam(required = false) String status) {
		return ApiResponse.success(service.list(jwt.getTokenValue(), userId(jwt), businessId, status));
	}

	@GetMapping("/{ticketId}")
	public ApiResponse<TicketDetail> detail(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId,
			@PathVariable UUID ticketId) {
		return ApiResponse.success(service.getDetail(jwt.getTokenValue(), userId(jwt), businessId, ticketId));
	}

	@PostMapping("/{ticketId}/reply")
	public ApiResponse<TicketRow> reply(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId,
			@PathVariable UUID ticketId, @RequestBody ReplyRequest request) {
		return ApiResponse.success("Đã gửi phản hồi.",
				service.reply(jwt.getTokenValue(), userId(jwt), businessId, ticketId,
						request == null ? null : request.content()));
	}

	@PostMapping("/{ticketId}/status")
	public ApiResponse<TicketRow> changeStatus(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId,
			@PathVariable UUID ticketId, @RequestBody StatusRequest request) {
		return ApiResponse.success("Đã cập nhật trạng thái.",
				service.changeStatus(jwt.getTokenValue(), userId(jwt), businessId, ticketId,
						request == null ? null : request.status()));
	}

	@GetMapping("/overdue")
	public ApiResponse<List<TicketRow>> overdue(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId) {
		return ApiResponse.success(service.overdue(jwt.getTokenValue(), userId(jwt), businessId));
	}

	@GetMapping("/stats")
	public ApiResponse<TicketStats> stats(@AuthenticationPrincipal Jwt jwt, @RequestParam UUID businessId) {
		return ApiResponse.success(service.stats(jwt.getTokenValue(), userId(jwt), businessId));
	}
}
