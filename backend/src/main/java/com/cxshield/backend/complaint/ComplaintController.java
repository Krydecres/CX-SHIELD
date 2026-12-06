package com.cxshield.backend.complaint;

import static com.cxshield.backend.complaint.ComplaintDtos.ComplaintResponse;
import static com.cxshield.backend.complaint.ComplaintDtos.UpdateComplaintTicketRequest;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
}
