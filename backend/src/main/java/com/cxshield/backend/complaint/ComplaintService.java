package com.cxshield.backend.complaint;

import static com.cxshield.backend.complaint.ComplaintDtos.ComplaintResponse;
import static com.cxshield.backend.complaint.ComplaintDtos.ComplaintTicketResponse;
import static com.cxshield.backend.complaint.ComplaintDtos.UpdateComplaintTicketRequest;
import static com.cxshield.backend.complaint.ComplaintDtos.TicketLogResponse;
import static com.cxshield.backend.complaint.ComplaintRepository.ComplaintRow;
import static com.cxshield.backend.complaint.ComplaintRepository.IncidentTicketRow;
import static com.cxshield.backend.complaint.ComplaintRepository.TicketLogRow;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.Comparator;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.StaffRepository;
import com.cxshield.backend.account.StaffRepository.StaffMembershipRow;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.service.FeedbackService;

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

	private static final String VOICE_URL_PREFIX = "/uploads/voices/";
	private static final int MAX_VOICE_DURATION_SECONDS = 3600;

	@Autowired(required = false)
	private AuditLogService auditLogService;
	@Autowired(required = false)
	private CompensationService compensationService;

	@Autowired(required = false)
	private FeedbackService feedbackService;

	@Value("${cxshield.uploads.voices-dir:./uploads/voices}")
	private String voiceUploadDir = "./uploads/voices";

	void setFeedbackService(FeedbackService feedbackService) {
		this.feedbackService = feedbackService;
	}

	void setVoiceUploadDir(String voiceUploadDir) {
		this.voiceUploadDir = voiceUploadDir;
	}

	void setAuditLogService(AuditLogService auditLogService) {
		this.auditLogService = auditLogService;
	}
	@Autowired(required = false)
	private ComplaintCustomerNotifier customerNotifier;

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
		boolean compensationAdded = saved.compensationVoucherId() != null
				&& !saved.compensationVoucherId().equals(existing == null ? null : existing.compensationVoucherId());
		if (customerNotifier != null && (!currentStatus.equals(status) || compensationAdded)) {
			customerNotifier.notifyStatus(row, saved, branch.businessId(), status);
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

	/**
	 * SCRUM-301 (E20.3): Đính kèm hoặc thay thế tệp âm thanh bằng chứng trong hồ sơ khiếu nại CRM.
	 * Chỉ Chủ cơ sở hoặc Quản lý chi nhánh có quyền thao tác.
	 */
	public ComplaintResponse attachVoice(String token, UUID userId, UUID branchId, UUID feedbackId,
			MultipartFile file, Integer durationSeconds, String transcriptText) {
		BranchRow branch = requireBranch(token, branchId);
		if (!isManager(token, userId, branch.businessId())) {
			throw new ApiException(HttpStatus.FORBIDDEN, "VOICE_MANAGE_FORBIDDEN",
					"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được đính kèm hoặc thay đổi tệp âm thanh khiếu nại.");
		}
		ComplaintRow row = complaintRepository.findById(token, branch.businessId(), branchId, feedbackId)
			.orElseThrow(() -> ApiException.notFound("COMPLAINT_NOT_FOUND",
					"Không tìm thấy khiếu nại hoặc bạn không có quyền truy cập."));
		if (durationSeconds != null && (durationSeconds < 0 || durationSeconds > MAX_VOICE_DURATION_SECONDS)) {
			throw ApiException.unprocessable("INVALID_VOICE_DURATION",
					"Thời lượng ghi âm phải từ 0 đến 3600 giây.");
		}
		String trimmedTranscript = trimmed(transcriptText);
		if (trimmedTranscript != null && trimmedTranscript.length() > 1000) {
			throw ApiException.unprocessable("TRANSCRIPT_TOO_LONG",
					"Bản ghi chuyển giọng nói thành chữ không được vượt quá 1000 ký tự.");
		}
		if (feedbackService == null) {
			throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "VOICE_STORAGE_UNAVAILABLE",
					"Dịch vụ lưu trữ tệp âm thanh chưa sẵn sàng.");
		}

		String previousUrl = row.voiceRecordUrl();
		String storedUrl;
		try {
			storedUrl = feedbackService.uploadVoiceRecording(file);
		}
		catch (IllegalArgumentException ex) {
			throw ApiException.unprocessable("INVALID_VOICE_FILE", ex.getMessage());
		}

		String nextTranscript = trimmedTranscript != null ? trimmedTranscript : row.transcriptText();
		String nextSttStatus = trimmedTranscript != null
				? "COMPLETED"
				: (row.sttStatus() == null || "NONE".equalsIgnoreCase(row.sttStatus()) ? "PENDING" : row.sttStatus());
		Integer nextDuration = durationSeconds != null ? durationSeconds : row.voiceDurationSeconds();

		Map<String, Object> updates = new LinkedHashMap<>();
		updates.put("voice_record_url", storedUrl);
		updates.put("voice_duration_seconds", nextDuration);
		updates.put("transcript_text", nextTranscript);
		updates.put("stt_status", nextSttStatus);
		updates.put("updated_at", Instant.now(clock).toString());
		complaintRepository.updateFeedbackVoice(branch.businessId(), branchId, feedbackId, updates);

		IncidentTicketRow ticket = complaintRepository.findTickets(token, List.of(feedbackId)).stream()
			.findFirst()
			.orElse(null);
		if (ticket != null) {
			Map<String, Object> logEntry = new LinkedHashMap<>();
			logEntry.put("ticket_id", ticket.id());
			logEntry.put("user_id", userId);
			logEntry.put("action", (previousUrl == null || previousUrl.isBlank())
					? "Đính kèm tệp âm thanh bằng chứng vào hồ sơ khiếu nại."
					: "Cập nhật tệp âm thanh bằng chứng trong hồ sơ khiếu nại.");
			complaintRepository.insertLog(token, logEntry);
		}
		if (auditLogService != null) {
			Map<String, Object> before = new LinkedHashMap<>();
			before.put("voiceRecordUrl", previousUrl);
			before.put("voiceDurationSeconds", row.voiceDurationSeconds());
			Map<String, Object> after = new LinkedHashMap<>();
			after.put("voiceRecordUrl", storedUrl);
			after.put("voiceDurationSeconds", nextDuration);
			auditLogService.recordForUser(token, branch.businessId(), userId, "UPDATE", "COMPLAINT",
					feedbackId.toString(), branchId, before, after,
					"Đính kèm tệp âm thanh bằng chứng trong hồ sơ khiếu nại");
		}

		ComplaintRow updatedRow = new ComplaintRow(row.id(), row.branchId(), row.responseId(), row.customerPhone(),
				row.commentText(), nextTranscript, nextSttStatus, row.urgentCallback(), row.urgencyLevel(),
				row.status(), row.submittedAt(), row.surveyResponse(), storedUrl, nextDuration, row.hasContactConsent());
		return toResponse(updatedRow, ticket);
	}

	/**
	 * SCRUM-301 (E20.3): Gỡ tệp âm thanh khỏi hồ sơ khiếu nại CRM (chỉ Chủ cơ sở / Quản lý chi nhánh).
	 */
	public ComplaintResponse removeVoice(String token, UUID userId, UUID branchId, UUID feedbackId) {
		BranchRow branch = requireBranch(token, branchId);
		if (!isManager(token, userId, branch.businessId())) {
			throw new ApiException(HttpStatus.FORBIDDEN, "VOICE_MANAGE_FORBIDDEN",
					"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được gỡ tệp âm thanh khiếu nại.");
		}
		ComplaintRow row = complaintRepository.findById(token, branch.businessId(), branchId, feedbackId)
			.orElseThrow(() -> ApiException.notFound("COMPLAINT_NOT_FOUND",
					"Không tìm thấy khiếu nại hoặc bạn không có quyền truy cập."));
		if (row.voiceRecordUrl() == null || row.voiceRecordUrl().isBlank()) {
			throw ApiException.notFound("VOICE_NOT_FOUND", "Khiếu nại này chưa có tệp âm thanh đính kèm.");
		}

		String previousUrl = row.voiceRecordUrl();
		String nextSttStatus = (row.transcriptText() == null || row.transcriptText().isBlank())
				? "NONE"
				: row.sttStatus();
		Map<String, Object> updates = new LinkedHashMap<>();
		updates.put("voice_record_url", null);
		updates.put("voice_duration_seconds", null);
		updates.put("stt_status", nextSttStatus);
		updates.put("updated_at", Instant.now(clock).toString());
		complaintRepository.updateFeedbackVoice(branch.businessId(), branchId, feedbackId, updates);

		IncidentTicketRow ticket = complaintRepository.findTickets(token, List.of(feedbackId)).stream()
			.findFirst()
			.orElse(null);
		if (ticket != null) {
			Map<String, Object> logEntry = new LinkedHashMap<>();
			logEntry.put("ticket_id", ticket.id());
			logEntry.put("user_id", userId);
			logEntry.put("action", "Gỡ tệp âm thanh đính kèm khỏi hồ sơ khiếu nại.");
			complaintRepository.insertLog(token, logEntry);
		}
		if (auditLogService != null) {
			Map<String, Object> before = new LinkedHashMap<>();
			before.put("voiceRecordUrl", previousUrl);
			before.put("voiceDurationSeconds", row.voiceDurationSeconds());
			Map<String, Object> after = new LinkedHashMap<>();
			after.put("voiceRecordUrl", null);
			after.put("voiceDurationSeconds", null);
			auditLogService.recordForUser(token, branch.businessId(), userId, "DELETE", "COMPLAINT",
					feedbackId.toString(), branchId, before, after,
					"Gỡ tệp âm thanh đính kèm khỏi hồ sơ khiếu nại");
		}

		ComplaintRow updatedRow = new ComplaintRow(row.id(), row.branchId(), row.responseId(), row.customerPhone(),
				row.commentText(), row.transcriptText(), nextSttStatus, row.urgentCallback(), row.urgencyLevel(),
				row.status(), row.submittedAt(), row.surveyResponse(), null, null, row.hasContactConsent());
		return toResponse(updatedRow, ticket);
	}

	/**
	 * SCRUM-301 (E20.3): Tải tệp âm thanh bằng chứng của khiếu nại (có kiểm tra quyền chi nhánh và chặn path traversal).
	 */
	public VoiceDownload downloadVoice(String token, UUID branchId, UUID feedbackId) {
		BranchRow branch = requireBranch(token, branchId);
		ComplaintRow row = complaintRepository.findById(token, branch.businessId(), branchId, feedbackId)
			.orElseThrow(() -> ApiException.notFound("COMPLAINT_NOT_FOUND",
					"Không tìm thấy khiếu nại hoặc bạn không có quyền truy cập."));
		String url = trimmed(row.voiceRecordUrl());
		if (url == null || !url.startsWith(VOICE_URL_PREFIX)) {
			throw ApiException.notFound("VOICE_NOT_FOUND", "Khiếu nại này không có tệp âm thanh lưu trên hệ thống.");
		}
		String storedFileName = url.substring(VOICE_URL_PREFIX.length());
		if (storedFileName.isBlank() || storedFileName.contains("..") || storedFileName.contains("/")
				|| storedFileName.contains("\\")) {
			throw ApiException.notFound("VOICE_NOT_FOUND", "Đường dẫn tệp âm thanh không hợp lệ.");
		}
		Path baseDir = Paths.get(voiceUploadDir == null || voiceUploadDir.isBlank() ? "./uploads/voices" : voiceUploadDir)
			.toAbsolutePath()
			.normalize();
		Path filePath = baseDir.resolve(storedFileName).normalize();
		if (!filePath.startsWith(baseDir) || !Files.isRegularFile(filePath)) {
			throw ApiException.notFound("VOICE_NOT_FOUND", "Không tìm thấy tệp âm thanh trên máy chủ.");
		}
		try {
			byte[] bytes = Files.readAllBytes(filePath);
			String ext = extensionOf(storedFileName);
			String downloadName = "complaint-" + feedbackId + (ext.isEmpty() ? ".audio" : "." + ext);
			return new VoiceDownload(bytes, downloadName, audioContentType(ext));
		}
		catch (IOException ex) {
			throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "VOICE_READ_FAILED",
					"Không thể đọc tệp âm thanh, vui lòng thử lại.");
		}
	}

	public record VoiceDownload(byte[] bytes, String fileName, String contentType) {
	}

	private static String extensionOf(String fileName) {
		int dot = fileName.lastIndexOf('.');
		return dot >= 0 && dot < fileName.length() - 1
				? fileName.substring(dot + 1).toLowerCase(Locale.ROOT)
				: "";
	}

	private static String audioContentType(String ext) {
		return switch (ext) {
			case "webm" -> "audio/webm";
			case "ogg" -> "audio/ogg";
			case "mp4", "m4a" -> "audio/mp4";
			case "mp3" -> "audio/mpeg";
			case "wav" -> "audio/wav";
			default -> "application/octet-stream";
		};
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
	static String priorityLabel(String priority) {
		return switch (priority) {
			case "LOW" -> "Thấp";
			case "NORMAL" -> "Bình thường";
			case "HIGH" -> "Cao";
			case "URGENT" -> "Khẩn cấp";
			default -> priority;
		};
	}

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
		log.put("action", "Leo thang xử lý: mức ưu tiên " + priorityLabel(currentPriority) + " → " + priorityLabel(newPriority)
				+ (currentStatus.equals(newStatus) ? "."
						: ", trạng thái " + statusLabel(currentStatus) + " → " + statusLabel(newStatus) + "."));
		complaintRepository.insertLog(token, log);
		if (customerNotifier != null && !currentStatus.equals(newStatus)) {
			customerNotifier.notifyStatus(row, saved, branch.businessId(), newStatus);
		}

		if (assignee != null && !assignee.equals(userId)) {
			notifyAssignee(token, branch, saved, assignee, "COMPLAINT_ESCALATED", "Khiếu nại được leo thang xử lý",
					"Khiếu nại được leo thang lên mức ưu tiên " + priorityLabel(newPriority) + ". Vui lòng tiếp tục xử lý.");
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
		return entry.userId() == null ? "Hệ thống" : "Nhân viên";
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
				slaHours,
				row.voiceRecordUrl(),
				row.voiceDurationSeconds());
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
