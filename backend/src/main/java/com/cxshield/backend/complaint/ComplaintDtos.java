package com.cxshield.backend.complaint;

import java.time.Instant;
import java.util.UUID;

public final class ComplaintDtos {

	private ComplaintDtos() {
	}

	public record ComplaintResponse(
			UUID id,
			UUID branchId,
			UUID responseId,
			Integer starRating,
			Instant ratedAt,
			Instant submittedAt,
			String tableCode,
			String customerPhone,
			String commentText,
			String transcriptText,
			String sttStatus,
			boolean urgentCallback,
			Integer urgencyLevel,
			String status,
			ComplaintTicketResponse ticket) {
	}

	public record ComplaintTicketResponse(
			UUID id,
			String status,
			String priority,
			UUID assignedToUserId,
			String resolutionNote,
			UUID compensationVoucherId,
			Instant updatedAt) {
	}

	public record UpdateComplaintTicketRequest(
			String status,
			String priority,
			UUID assignedToUserId,
			String resolutionNote,
			UUID compensationVoucherId) {
	}
}
