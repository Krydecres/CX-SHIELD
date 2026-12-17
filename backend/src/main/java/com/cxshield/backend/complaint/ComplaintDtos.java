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
			ComplaintTicketResponse ticket,
			// SCRUM-165 (E18.2): cờ quá SLA — NEW quá 24h / IN_PROGRESS quá 72h kể từ lúc gửi góp ý.
			boolean overdue,
			Instant slaDueAt,
			long slaHours) {

		public ComplaintResponse(UUID id, UUID branchId, UUID responseId, Integer starRating, Instant ratedAt,
				Instant submittedAt, String tableCode, String customerPhone, String commentText, String transcriptText,
				String sttStatus, boolean urgentCallback, Integer urgencyLevel, String status,
				ComplaintTicketResponse ticket) {
			this(id, branchId, responseId, starRating, ratedAt, submittedAt, tableCode, customerPhone, commentText,
					transcriptText, sttStatus, urgentCallback, urgencyLevel, status, ticket, false, null, 24);
		}
	}

	/** SCRUM-165 (E18.2): một dòng nhật ký tiến độ xử lý (ticket_logs) theo thứ tự thời gian. */
	public record TicketLogResponse(
			UUID id,
			UUID actorUserId,
			String actorName,
			String action,
			Instant createdAt) {
	}

	public record ComplaintTicketResponse(
			UUID id,
			String status,
			String priority,
			UUID assignedToUserId,
			String resolutionNote,
			UUID compensationVoucherId,
			UUID compensationRewardId,
			String compensationVoucherCode,
			String compensationDeliveryStatus,
			String compensationDeliveryError,
			Instant updatedAt) {

		public ComplaintTicketResponse(UUID id, String status, String priority, UUID assignedToUserId,
				String resolutionNote, UUID compensationVoucherId, Instant updatedAt) {
			this(id, status, priority, assignedToUserId, resolutionNote, compensationVoucherId, null, null, null, null,
				updatedAt);
		}
	}

	public record UpdateComplaintTicketRequest(
			String status,
			String priority,
			UUID assignedToUserId,
			String resolutionNote,
		UUID compensationRewardId,
		UUID compensationVoucherId) {

		public UpdateComplaintTicketRequest(String status, String priority, UUID assignedToUserId,
				String resolutionNote, UUID compensationVoucherId) {
			this(status, priority, assignedToUserId, resolutionNote, null, compensationVoucherId);
		}

		public UUID selectedRewardId() {
			return compensationRewardId != null ? compensationRewardId : compensationVoucherId;
		}
	}
}
