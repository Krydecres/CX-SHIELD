package com.cxshield.backend.complaint;

import static com.cxshield.backend.complaint.ComplaintDtos.ComplaintResponse;
import static com.cxshield.backend.complaint.ComplaintDtos.TicketLogResponse;
import static com.cxshield.backend.complaint.ComplaintDtos.UpdateComplaintTicketRequest;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/api/v1/branches/{branchId}/complaints")
public class ComplaintController {

	private final ComplaintService complaintService;

	public ComplaintController(ComplaintService complaintService) {
		this.complaintService = complaintService;
	}

	@GetMapping
	public List<ComplaintResponse> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId) {
		return complaintService.list(jwt.getTokenValue(), branchId);
	}

	@GetMapping("/{feedbackId}")
	public ComplaintResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId,
			@PathVariable UUID feedbackId) {
		return complaintService.get(jwt.getTokenValue(), branchId, feedbackId);
	}

	@PutMapping("/{feedbackId}/ticket")
	public ComplaintResponse updateTicket(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId,
			@PathVariable UUID feedbackId, @RequestBody UpdateComplaintTicketRequest request) {
		return complaintService.updateTicket(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), branchId, feedbackId, request);
	}

	/** SCRUM-165 (E18.2): nhật ký tiến độ xử lý theo thứ tự thời gian. */
	@GetMapping("/{feedbackId}/logs")
	public List<TicketLogResponse> logs(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId,
			@PathVariable UUID feedbackId) {
		return complaintService.logs(jwt.getTokenValue(), branchId, feedbackId);
	}

	/** SCRUM-165 (E18.2): leo thang xử lý (tăng ưu tiên + ghi nhật ký + thông báo người phụ trách). */
	@PostMapping("/{feedbackId}/escalate")
	public ComplaintResponse escalate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID branchId,
			@PathVariable UUID feedbackId) {
		return complaintService.escalate(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), branchId, feedbackId);
	}
}
