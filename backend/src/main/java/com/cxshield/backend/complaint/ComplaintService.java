package com.cxshield.backend.complaint;

import static com.cxshield.backend.complaint.ComplaintDtos.ComplaintResponse;
import static com.cxshield.backend.complaint.ComplaintDtos.ComplaintTicketResponse;
import static com.cxshield.backend.complaint.ComplaintDtos.UpdateComplaintTicketRequest;
import static com.cxshield.backend.complaint.ComplaintDtos.TicketLogResponse;
import static com.cxshield.backend.complaint.ComplaintRepository.ComplaintRow;
import static com.cxshield.backend.complaint.ComplaintRepository.IncidentTicketRow;
import static com.cxshield.backend.complaint.ComplaintRepository.TicketLogRow;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Comparator;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.StaffRepository;
import com.cxshield.backend.account.StaffRepository.StaffMembershipRow;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;

@Service
public class ComplaintService {

	private static final String NO_PERMISSION = "Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được cập nhật khiếu nại.";
	// SCRUM-606: thêm bước Quản lý duyệt (PENDING_APPROVAL) giữa xử lý và hoàn tất.
	private static final List<String> STATUSES = List.of("NEW", "IN_PROGRESS", "PENDING_APPROVAL", "RESOLVED", "CLOSED_WITH_NOTE");

	/** SCRUM-606: chỉ Chủ cơ sở / Quản lý chi nhánh được duyệt hoàn tất khiếu nại. */
	private static final List<String> MANAGER_ROLES = List.of("OWNER", "BRANCH_MANAGER");
	private static final List<String> PRIORITIES = List.of("LOW", "NORMAL", "HIGH", "URGENT");

	private static final Logger log = LoggerFactory.getLogger(ComplaintService.class);

	private final AccountRepository accountRepository;
	private final StaffRepository staffRepository;
	private final ComplaintRepository complaintRepository;
	private final Clock clock;

	@Autowired(required = false)
	private AuditLogService auditLogService;
	@Autowired(required = false)
	private CompensationService compensationService;

	@Autowired
	public ComplaintService(AccountRepository accountRepository, StaffRepository staffRepository,
			ComplaintRepository complaintRepository) {
		this(accountRepository, staffRepository, complaintRepository, Clock.systemUTC());
	}

	ComplaintService(AccountRepository accountRepository, StaffRepository staffRepository,
			ComplaintRepository complaintRepository, Clock clock) {
		this.accountRepository = accountRepository;
		this.staffRepository = staffRepository;
		this.complaintRepository = complaintRepository;
		this.clock = clock;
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
		// SCRUM-606: luồng duyệt — chỉ gửi duyệt khi đang xử lý; hoàn tất/đóng chỉ
		// bởi quản lý và chỉ từ PENDING_APPROVAL; đang chờ duyệt thì nhân viên
		// không tự chuyển trạng thái khác được.
		String currentStatus = existing == null ? "NEW" : feedbackStatus(existing.status());
		enforceApprovalFlow(token, userId, branch.businessId(), currentStatus, status);
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("status", ticketStatus(status));
		values.put("priority", priority.toLowerCase(java.util.Locale.ROOT));
		values.put("assigned_to_user_id", request.assignedToUserId());
		values.put("resolution_note", resolutionNote);
		UUID rewardId = request.selectedRewardId();
		if (existing != null && existing.compensationVoucherId() != null
				&& !java.util.Objects.equals(existing.compensationRewardId(), rewardId)) {
			throw ApiException.unprocessable("COMPENSATION_ALREADY_ISSUED",
				"Voucher đền bù đã được phát hành; không thể đổi hoặc gỡ gói voucher.");
		}
		values.put("compensation_reward_id", rewardId);
		values.put("compensation_voucher_id", existing == null ? null : existing.compensationVoucherId());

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
		// SCRUM-608: nhật ký hiển thị trên D4-05 — ghi tiếng Việt ngay từ backend.
		log.put("action", "Cập nhật xử lý: trạng thái " + statusLabel(status)
				+ ", phân công " + (request.assignedToUserId() == null ? "đã gỡ" : "đã đặt")
				+ ", ghi chú " + (resolutionNote == null ? "giữ nguyên" : "đã cập nhật")
				+ ", voucher đền bù " + (rewardId == null ? "đã gỡ" : "đã chọn gói") + ".");
		complaintRepository.insertLog(token, log);
		boolean rewardChanged = existing == null || !java.util.Objects.equals(existing.compensationRewardId(), rewardId);
		boolean approvalRequested = "PENDING_APPROVAL".equals(status)
				&& (!"PENDING_APPROVAL".equals(currentStatus) || rewardChanged);
		boolean approved = "RESOLVED".equals(status) || "CLOSED_WITH_NOTE".equals(status);
		if (compensationService != null && rewardId != null && (approvalRequested || approved)) {
			UUID voucherId = compensationService.request(feedbackId, saved.id(), branch.businessId(), rewardId, userId, approved);
			if (voucherId != null && !voucherId.equals(saved.compensationVoucherId())) {
				saved = complaintRepository.updateTicket(token, saved.id(), Map.of("compensation_voucher_id", voucherId))
					.orElse(saved);
				saved = complaintRepository.findTickets(token, List.of(feedbackId)).stream().findFirst().orElse(saved);
			}
		}
		else if (compensationService != null && rewardId == null && existing != null
				&& existing.compensationRewardId() != null) {
			compensationService.cancelPending(feedbackId, userId);
		}

		// SCRUM-165 (E18.2): thông báo trong ứng dụng cho nhân sự khi được phân công mới.
		UUID previousAssignee = existing == null ? null : existing.assignedToUserId();
		if (request.assignedToUserId() != null && !request.assignedToUserId().equals(previousAssignee)) {
			notifyAssignee(token, branch, saved, request.assignedToUserId(), "COMPLAINT_ASSIGNED",
					"Được phân công xử lý khiếu nại",
					"Bạn được phân công xử lý khiếu nại · trạng thái " + status + " · ưu tiên " + priority + ".");
		}

		// SCRUM-606: vừa gửi duyệt → thông báo cho mọi quản lý (OWNER/BRANCH_MANAGER) của cơ sở.
		if ("PENDING_APPROVAL".equals(status) && !"PENDING_APPROVAL".equals(currentStatus)) {
			notifyManagersPendingApproval(token, branch, saved, userId);
		}
		if (auditLogService != null) {
			String auditAction = ("RESOLVED".equals(status) || "CLOSED_WITH_NOTE".equals(status))
					? "APPROVE"
					: "UPDATE";
			Map<String, Object> before = new LinkedHashMap<>();
			before.put("status", currentStatus);
			before.put("priority", existing != null && existing.priority() != null
					? existing.priority().toUpperCase(java.util.Locale.ROOT)
					: "NORMAL");
			before.put("assignedToUserId", previousAssignee);
		before.put("compensationRewardId", existing == null ? null : existing.compensationRewardId());
			Map<String, Object> after = new LinkedHashMap<>();
			after.put("status", status);
			after.put("priority", priority);
			after.put("assignedToUserId", request.assignedToUserId());
		after.put("compensationRewardId", rewardId);
			if (resolutionNote != null) {
				after.put("resolutionNote", resolutionNote);
			}
			auditLogService.recordForUser(token, branch.businessId(), userId, auditAction, "COMPLAINT",
					feedbackId.toString(), branchId, before, after, "Cập nhật xử lý khiếu nại");
		}
		return toResponse(row, saved);
	}

	/** SCRUM-606: kiểm tra quyền/chuyển đổi trạng thái qua bước Quản lý duyệt. */
	private void enforceApprovalFlow(String token, UUID userId, UUID businessId, String currentStatus, String targetStatus) {
		boolean manager = isManager(token, userId, businessId);
		boolean finalTarget = "RESOLVED".equals(targetStatus) || "CLOSED_WITH_NOTE".equals(targetStatus);
		if (finalTarget) {
			if (!manager) {
				throw new ApiException(HttpStatus.FORBIDDEN, "MANAGER_APPROVAL_REQUIRED",
						"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh mới được duyệt hoàn tất khiếu nại. "
								+ "Vui lòng gửi quản lý duyệt trước.");
			}
			if (!"PENDING_APPROVAL".equals(currentStatus) && !targetStatus.equals(currentStatus)) {
				throw ApiException.unprocessable("INVALID_STATUS_TRANSITION",
						"Khiếu nại phải qua bước quản lý duyệt (Chờ quản lý duyệt) trước khi hoàn tất hoặc đóng.");
			}
		}
		if ("PENDING_APPROVAL".equals(targetStatus)
				&& !"PENDING_APPROVAL".equals(currentStatus)
				&& !"IN_PROGRESS".equals(currentStatus)) {
			throw ApiException.unprocessable("INVALID_STATUS_TRANSITION",
					"Chỉ gửi quản lý duyệt được khi khiếu nại đang ở trạng thái Đang xử lý.");
		}
		if ("PENDING_APPROVAL".equals(currentStatus)
				&& !"PENDING_APPROVAL".equals(targetStatus)
				&& !manager) {
			throw new ApiException(HttpStatus.FORBIDDEN, "MANAGER_APPROVAL_REQUIRED",
					"Khiếu nại đang chờ quản lý duyệt. Chỉ Chủ cơ sở hoặc Quản lý chi nhánh mới được duyệt hoặc trả lại xử lý.");
		}
	}

	private boolean isManager(String token, UUID userId, UUID businessId) {
		try {
			return accountRepository.findActiveMemberships(token, userId).stream()
				.filter(membership -> businessId.equals(membership.businessId()))
				.filter(membership -> "ACTIVE".equalsIgnoreCase(membership.status()))
				.anyMatch(membership -> MANAGER_ROLES.contains(membership.roleName()));
		}
		catch (RuntimeException ex) {
			return false;
		}
	}

	private void notifyManagersPendingApproval(String token, BranchRow branch, IncidentTicketRow ticket, UUID actorUserId) {
		try {
			for (StaffMembershipRow member : staffRepository.findStaffMemberships(token, branch.businessId())) {
				if (member.userId() == null || member.userId().equals(actorUserId)) {
					continue;
				}
				if (!"ACTIVE".equalsIgnoreCase(member.status()) || member.deletedAt() != null) {
					continue;
				}
				if (!MANAGER_ROLES.contains(member.roleName())) {
					continue;
				}
				notifyAssignee(token, branch, ticket, member.userId(), "COMPLAINT_PENDING_APPROVAL",
						"Khiếu nại chờ duyệt hoàn tất",
						"Một khiếu nại đã được gửi quản lý duyệt. Vui lòng xem xét duyệt hoàn tất hoặc trả lại xử lý.");
			}
		}
		catch (RuntimeException ex) {
			log.warn("Không thông báo được cho quản lý về khiếu nại chờ duyệt: {}", ex.getMessage());
		}
	}

	/** SCRUM-608: nhãn tiếng Việt cho trạng thái — dùng trong nội dung nhật ký phía server. */
	static String statusLabel(String status) {
		return switch (status == null ? "" : status) {
			case "IN_PROGRESS" -> "Đang xử lý";
			case "PENDING_APPROVAL" -> "Chờ quản lý duyệt";
			case "RESOLVED" -> "Đã giải quyết";
			case "CLOSED_WITH_NOTE" -> "Đóng kèm ghi chú";
			default -> "Mới";
		};
	}

	/** SCRUM-165 (E18.2): dòng thời gian nhật ký tiến độ xử lý của khiếu nại, cũ → mới. */
	public List<TicketLogResponse> logs(String token, UUID branchId, UUID feedbackId) {
		BranchRow branch = requireBranch(token, branchId);
		complaintRepository.findById(token, branch.businessId(), branchId, feedbackId)
			.orElseThrow(() -> ApiException.notFound("COMPLAINT_NOT_FOUND", "Không tìm thấy khiếu nại hoặc bạn không có quyền truy cập."));
		IncidentTicketRow ticket = complaintRepository.findTickets(token, List.of(feedbackId)).stream()
			.findFirst()
			.orElse(null);
		if (ticket == null) {
			return List.of();
		}
		List<TicketLogRow> activityLogs = complaintRepository.findActivities(feedbackId);
		return Stream.concat(complaintRepository.findLogs(token, ticket.id()).stream(), activityLogs.stream())
			.sorted(Comparator.comparing(TicketLogRow::createdAt, Comparator.nullsLast(Comparator.naturalOrder()))
					.thenComparing(TicketLogRow::id, Comparator.nullsLast(Comparator.naturalOrder())))
			.map(entry -> new TicketLogResponse(entry.id(), entry.userId(), actorDisplayName(entry),
					entry.action(), entry.createdAt()))
			.toList();
	}

	/**
	 * SCRUM-165 (E18.2): leo thang xử lý — tăng một mức ưu tiên (LOW→NORMAL→HIGH→URGENT),
	 * chuyển NEW → IN_PROGRESS, ghi nhật ký và thông báo cho người phụ trách.
	 */
	public ComplaintResponse escalate(String token, UUID userId, UUID branchId, UUID feedbackId) {
		BranchRow branch = requireBranch(token, branchId);
		ComplaintRow row = complaintRepository.findById(token, branch.businessId(), branchId, feedbackId)
			.orElseThrow(() -> ApiException.notFound("COMPLAINT_NOT_FOUND", "Không tìm thấy khiếu nại hoặc bạn không có quyền truy cập."));
		IncidentTicketRow existing = complaintRepository.findTickets(token, List.of(feedbackId)).stream()
			.findFirst()
			.orElse(null);

		String currentPriority = existing == null || existing.priority() == null
				? "NORMAL"
				: existing.priority().toUpperCase(java.util.Locale.ROOT);
		String currentStatus = existing == null ? "NEW" : feedbackStatus(existing.status());
		String newPriority = bumpPriority(currentPriority);
		String newStatus = "NEW".equals(currentStatus) ? "IN_PROGRESS" : currentStatus;
		UUID assignee = existing == null ? null : existing.assignedToUserId();

		Map<String, Object> values = new LinkedHashMap<>();
		values.put("status", ticketStatus(newStatus));
		values.put("priority", newPriority.toLowerCase(java.util.Locale.ROOT));
		values.put("assigned_to_user_id", assignee);
		values.put("resolution_note", existing == null ? null : existing.resolutionNote());
		values.put("compensation_voucher_id", existing == null ? null : existing.compensationVoucherId());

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
		log.put("action", "Leo thang xử lý: mức ưu tiên " + currentPriority + " -> " + newPriority
				+ ", trạng thái " + statusLabel(currentStatus) + " -> " + statusLabel(newStatus) + ".");
		complaintRepository.insertLog(token, log);

		if (assignee != null && !assignee.equals(userId)) {
			notifyAssignee(token, branch, saved, assignee, "COMPLAINT_ESCALATED", "Khiếu nại được leo thang xử lý",
					"Khiếu nại được leo thang lên mức ưu tiên " + newPriority + ". Vui lòng tiếp tục xử lý.");
		}
		if (auditLogService != null) {
			auditLogService.recordForUser(token, branch.businessId(), userId, "UPDATE", "COMPLAINT",
					feedbackId.toString(), branchId,
					Map.of("priority", currentPriority, "status", currentStatus),
					Map.of("priority", newPriority, "status", newStatus),
					"Leo thang mức ưu tiên xử lý khiếu nại");
		}
		return toResponse(row, saved);
	}

	private static String bumpPriority(String priority) {
		return switch (priority) {
			case "LOW" -> "NORMAL";
			case "NORMAL" -> "HIGH";
			default -> "URGENT";
		};
	}

	private static String actorDisplayName(TicketLogRow entry) {
		if (entry.actorName() != null && !entry.actorName().isBlank()) {
			return entry.actorName();
		}
		return entry.userId() == null ? "Hệ thống" : entry.userId().toString();
	}

	private void notifyAssignee(String token, BranchRow branch, IncidentTicketRow ticket, UUID assigneeUserId,
			String type, String title, String content) {
		try {
			Map<String, Object> values = new LinkedHashMap<>();
			values.put("business_id", branch.businessId());
			values.put("branch_id", branch.id());
			values.put("user_id", assigneeUserId);
			values.put("type", type);
			values.put("title", title);
			values.put("content", content);
			values.put("recipient", resolveRecipient(token, branch.businessId(), assigneeUserId));
			values.put("feedback_id", ticket.feedbackId());
			values.put("severity", severityOf(ticket.priority()));
			values.put("status", "SENT");
			values.put("sent_at", Instant.now(clock).toString());
			complaintRepository.insertNotification(values);
		}
		catch (RuntimeException ex) {
			// Thông báo phụ trợ: không được làm hỏng thao tác cập nhật ticket chính.
			log.warn("Không tạo được thông báo {} cho người phụ trách {}: {}", type, assigneeUserId, ex.getMessage());
		}
	}

	private String resolveRecipient(String token, UUID businessId, UUID userId) {
		try {
			return staffRepository.findStaffMemberships(token, businessId).stream()
				.filter(member -> userId.equals(member.userId()))
				.map(member -> member.users() == null ? null : member.users().email())
				.filter(email -> email != null && !email.isBlank())
				.findFirst()
				.orElseGet(userId::toString);
		}
		catch (RuntimeException ex) {
			return userId.toString();
		}
	}

	private static int severityOf(String priority) {
		if (priority == null) {
			return 1;
		}
		return switch (priority.toUpperCase(java.util.Locale.ROOT)) {
			case "URGENT" -> 3;
			case "HIGH" -> 2;
			default -> 1;
		};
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

	private ComplaintResponse toResponse(ComplaintRow row, IncidentTicketRow ticket) {
		var survey = row.surveyResponse();
		var session = survey == null ? null : survey.surveySession();
		ComplaintTicketResponse ticketResponse = ticket == null ? null : new ComplaintTicketResponse(
				ticket.id(),
				feedbackStatus(ticket.status()),
				ticket.priority() == null ? "NORMAL" : ticket.priority().toUpperCase(java.util.Locale.ROOT),
				ticket.assignedToUserId(),
				ticket.resolutionNote(),
				ticket.compensationVoucherId(),
				ticket.compensationRewardId(),
				ticket.compensationVoucherCode(),
				ticket.compensationDeliveryStatus(),
				ticket.compensationDeliveryError(),
				ticket.updatedAt());
		String status = ticketResponse == null ? row.status() : ticketResponse.status();
		long slaHours = slaHoursFor(status);
		Instant slaDueAt = slaHours > 0 && row.submittedAt() != null
				? row.submittedAt().plusSeconds(slaHours * 3600L)
				: null;
		boolean overdue = slaDueAt != null && Instant.now(clock).isAfter(slaDueAt);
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
				ticketResponse,
				overdue,
				slaDueAt,
				slaHours);
	}

	/** SCRUM-165 (E18.2): hạn SLA theo trạng thái — NEW 24h, IN_PROGRESS 72h, đã xử lý xong không tính SLA. */
	private static long slaHoursFor(String status) {
		return switch (status) {
			case "NEW" -> 24L;
			// SCRUM-606: đang chờ duyệt vẫn tính vào hạn xử lý 72h như đang xử lý.
			case "IN_PROGRESS", "PENDING_APPROVAL" -> 72L;
			default -> 0L;
		};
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
			case "PENDING_APPROVAL" -> "pending_approval";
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
			case "pending_approval" -> "PENDING_APPROVAL";
			case "resolved" -> "RESOLVED";
			case "closed", "closed_with_note" -> "CLOSED_WITH_NOTE";
			default -> "NEW";
		};
	}

	private static String trimmed(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}
}
