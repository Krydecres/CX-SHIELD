package com.cxshield.backend.complaint;

import static com.cxshield.backend.complaint.ComplaintDtos.ComplaintResponse;
import static com.cxshield.backend.complaint.ComplaintDtos.ComplaintTicketResponse;
import static com.cxshield.backend.complaint.ComplaintDtos.UpdateComplaintTicketRequest;
import static com.cxshield.backend.complaint.ComplaintRepository.ComplaintRow;
import static com.cxshield.backend.complaint.ComplaintRepository.IncidentTicketRow;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.StaffRepository;
import com.cxshield.backend.account.StaffRepository.StaffMembershipRow;
import com.cxshield.backend.common.ApiException;

@Service
public class ComplaintService {

	private static final String NO_PERMISSION = "Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được cập nhật khiếu nại.";
	private static final List<String> STATUSES = List.of("NEW", "IN_PROGRESS", "RESOLVED", "CLOSED_WITH_NOTE");
	private static final List<String> PRIORITIES = List.of("LOW", "NORMAL", "HIGH", "URGENT");

	private final AccountRepository accountRepository;
	private final StaffRepository staffRepository;
	private final ComplaintRepository complaintRepository;

	public ComplaintService(AccountRepository accountRepository, StaffRepository staffRepository,
			ComplaintRepository complaintRepository) {
		this.accountRepository = accountRepository;
		this.staffRepository = staffRepository;
		this.complaintRepository = complaintRepository;
	}

	public List<ComplaintResponse> list(String token, UUID branchId) {
		BranchRow branch = requireBranch(token, branchId);
		List<ComplaintRow> rows = complaintRepository.findByBranch(token, branch.businessId(), branchId);
		Map<UUID, IncidentTicketRow> tickets = latestTickets(token, rows);
		return rows.stream().map(row -> toResponse(row, tickets.get(row.id()))).toList();
	}

	public ComplaintResponse get(String token, UUID branchId, UUID feedbackId) {
		BranchRow branch = requireBranch(token, branchId);
		ComplaintRow row = complaintRepository.findById(token, branch.businessId(), branchId, feedbackId)
			.orElseThrow(() -> ApiException.notFound("COMPLAINT_NOT_FOUND", "Không tìm thấy khiếu nại hoặc bạn không có quyền truy cập."));
		IncidentTicketRow ticket = complaintRepository.findTickets(token, List.of(feedbackId)).stream().findFirst().orElse(null);
		return toResponse(row, ticket);
	}

	public ComplaintResponse updateTicket(String token, UUID userId, UUID branchId, UUID feedbackId,
			UpdateComplaintTicketRequest request) {
		BranchRow branch = requireBranch(token, branchId);
		validateAssignee(token, branch, branchId, request.assignedToUserId());
		ComplaintRow row = complaintRepository.findById(token, branch.businessId(), branchId, feedbackId)
			.orElseThrow(() -> ApiException.notFound("COMPLAINT_NOT_FOUND", "Không tìm thấy khiếu nại hoặc bạn không có quyền truy cập."));

		String status = normalize(request.status(), STATUSES, "INVALID_TICKET_STATUS", "Trạng thái xử lý không hợp lệ.");
		String priority = normalize(request.priority(), PRIORITIES, "INVALID_TICKET_PRIORITY", "Mức độ ưu tiên không hợp lệ.");
		if (request.resolutionNote() != null && request.resolutionNote().length() > 2000) {
			throw ApiException.unprocessable("NOTE_TOO_LONG", "Ghi chú xử lý không được vượt quá 2000 ký tự.");
		}
		String resolutionNote = trimmed(request.resolutionNote());
		if ("CLOSED_WITH_NOTE".equals(status) && resolutionNote == null) {
			throw ApiException.unprocessable("NOTE_REQUIRED", "Vui lòng nhập ghi chú trước khi đóng khiếu nại.");
		}

		IncidentTicketRow existing = complaintRepository.findTickets(token, List.of(feedbackId)).stream()
			.findFirst()
			.orElse(null);
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("status", ticketStatus(status));
		values.put("priority", priority.toLowerCase(java.util.Locale.ROOT));
		values.put("assigned_to_user_id", request.assignedToUserId());
		values.put("resolution_note", resolutionNote);
		values.put("compensation_voucher_id", request.compensationVoucherId());

		IncidentTicketRow saved;
		if (existing == null) {
			values.put("feedback_id", feedbackId);
			saved = complaintRepository.insertTicket(token, values).orElseThrow(() -> ApiException.forbidden(NO_PERMISSION));
		}
		else {
			saved = complaintRepository.updateTicket(token, existing.id(), values)
				.orElseThrow(() -> ApiException.forbidden(NO_PERMISSION));
		}

		Map<String, Object> log = new LinkedHashMap<>();
		log.put("ticket_id", saved.id());
		log.put("user_id", userId);
		log.put("action", "Ticket updated: status=" + status + ", assignment="
				+ (request.assignedToUserId() == null ? "cleared" : "set") + ", note="
				+ (resolutionNote == null ? "unchanged" : "updated") + ", compensation="
				+ (request.compensationVoucherId() == null ? "cleared" : "attached"));
		complaintRepository.insertLog(token, log);
		return toResponse(row, saved);
	}

	private BranchRow requireBranch(String token, UUID branchId) {
		return accountRepository.findBranch(token, branchId)
			.orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh hoặc bạn không có quyền truy cập."));
	}

	private void validateAssignee(String token, BranchRow branch, UUID branchId, UUID assignedToUserId) {
		if (assignedToUserId == null) {
			return;
		}
		boolean eligible = staffRepository.findStaffMemberships(token, branch.businessId()).stream()
			.filter(member -> assignedToUserId.equals(member.userId()))
			.filter(member -> "ACTIVE".equalsIgnoreCase(member.status()) && member.deletedAt() == null)
			.anyMatch(member -> "OWNER".equals(member.roleName())
					|| (member.branchAccess() != null && member.branchAccess().stream()
							.anyMatch(access -> branchId.equals(access.branchId())
									&& (access.branches() == null || access.branches().deletedAt() == null))));
		if (!eligible) {
			throw ApiException.unprocessable("INVALID_ASSIGNEE", "Người được phân công phải là nhân sự đang hoạt động của chi nhánh.");
		}
	}

	private Map<UUID, IncidentTicketRow> latestTickets(String token, List<ComplaintRow> rows) {
		List<UUID> ids = rows.stream().map(ComplaintRow::id).toList();
		Map<UUID, IncidentTicketRow> latest = new LinkedHashMap<>();
		for (IncidentTicketRow ticket : complaintRepository.findTickets(token, ids)) {
			latest.putIfAbsent(ticket.feedbackId(), ticket);
		}
		return latest;
	}

	private static ComplaintResponse toResponse(ComplaintRow row, IncidentTicketRow ticket) {
		var survey = row.surveyResponse();
		var session = survey == null ? null : survey.surveySession();
		ComplaintTicketResponse ticketResponse = ticket == null ? null : new ComplaintTicketResponse(
				ticket.id(),
				feedbackStatus(ticket.status()),
				ticket.priority() == null ? "NORMAL" : ticket.priority().toUpperCase(java.util.Locale.ROOT),
				ticket.assignedToUserId(),
				ticket.resolutionNote(),
				ticket.compensationVoucherId(),
				ticket.updatedAt());
		String status = ticketResponse == null ? row.status() : ticketResponse.status();
		return new ComplaintResponse(
				row.id(),
				row.branchId(),
				row.responseId(),
				survey == null ? null : survey.starRating(),
				survey == null ? null : survey.ratedAt(),
				row.submittedAt(),
				session == null ? null : session.tableOrAreaCode(),
				row.customerPhone(),
				row.commentText(),
				row.transcriptText(),
				row.sttStatus(),
				row.urgentCallback(),
				row.urgencyLevel(),
				status,
				ticketResponse);
	}

	private static String normalize(String value, List<String> allowed, String code, String message) {
		String normalized = value == null ? "" : value.trim().toUpperCase(java.util.Locale.ROOT);
		if (!allowed.contains(normalized)) {
			throw ApiException.unprocessable(code, message);
		}
		return normalized;
	}

	private static String ticketStatus(String status) {
		return switch (status) {
			case "NEW" -> "open";
			case "IN_PROGRESS" -> "in_progress";
			case "RESOLVED" -> "resolved";
			case "CLOSED_WITH_NOTE" -> "closed";
			default -> throw new IllegalStateException("Unsupported complaint status");
		};
	}

	private static String feedbackStatus(String status) {
		if (status == null) {
			return "NEW";
		}
		return switch (status.toLowerCase(java.util.Locale.ROOT)) {
			case "in_progress" -> "IN_PROGRESS";
			case "resolved" -> "RESOLVED";
			case "closed", "closed_with_note" -> "CLOSED_WITH_NOTE";
			default -> "NEW";
		};
	}

	private static String trimmed(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}
}
