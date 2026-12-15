package com.cxshield.backend.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.account.StaffRepository;
import com.cxshield.backend.account.StaffRepository.BranchAccessRef;
import com.cxshield.backend.account.StaffRepository.StaffMembershipRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.complaint.ComplaintDtos.ComplaintResponse;
import com.cxshield.backend.complaint.ComplaintDtos.UpdateComplaintTicketRequest;
import com.cxshield.backend.complaint.ComplaintRepository.ComplaintRow;
import com.cxshield.backend.complaint.ComplaintRepository.IncidentTicketRow;
import com.cxshield.backend.complaint.ComplaintRepository.SurveyResponseSummary;
import com.cxshield.backend.complaint.ComplaintRepository.SurveySessionSummary;
import com.cxshield.backend.complaint.ComplaintRepository.TicketLogRow;

class ComplaintServiceTest {

	private static final String TOKEN = "access-token";
	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID BRANCH_ID = UUID.randomUUID();
	private static final UUID FEEDBACK_ID = UUID.randomUUID();
	private static final UUID USER_ID = UUID.randomUUID();

	private AccountRepository accountRepository;
	private StaffRepository staffRepository;
	private ComplaintRepository complaintRepository;
	private ComplaintService service;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		staffRepository = mock(StaffRepository.class);
		complaintRepository = mock(ComplaintRepository.class);
		service = new ComplaintService(accountRepository, staffRepository, complaintRepository);
		when(accountRepository.findBranch(TOKEN, BRANCH_ID)).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "BR-1", "Maison Q1", null, null, "ACTIVE", null)));
		when(complaintRepository.findByBranch(TOKEN, BUSINESS_ID, BRANCH_ID)).thenReturn(List.of(complaint()));
		when(complaintRepository.findById(TOKEN, BUSINESS_ID, BRANCH_ID, FEEDBACK_ID)).thenReturn(Optional.of(complaint()));
		when(complaintRepository.findTickets(TOKEN, List.of(FEEDBACK_ID))).thenReturn(List.of());
		when(staffRepository.findStaffMemberships(TOKEN, BUSINESS_ID)).thenReturn(List.of(
				new StaffMembershipRow(UUID.randomUUID(), USER_ID, BUSINESS_ID, null, null, "ACTIVE", null, null, null,
						List.of(new BranchAccessRef(BRANCH_ID, null)))));
		when(complaintRepository.insertTicket(eq(TOKEN), anyMap())).thenAnswer(invocation -> {
			Map<String, Object> values = invocation.getArgument(1);
			return Optional.of(ticket(values));
		});
	}

	@Test
	void listsOnlyBranchComplaintsWithRatingAndTableDetails() {
		List<ComplaintResponse> result = service.list(TOKEN, BRANCH_ID);

		assertThat(result).hasSize(1);
		assertThat(result.get(0).starRating()).isEqualTo(2);
		assertThat(result.get(0).tableCode()).isEqualTo("Bàn 04");
		assertThat(result.get(0).customerPhone()).isEqualTo("0901234567");
		assertThat(result.get(0).status()).isEqualTo("NEW");
	}

	@Test
	void createsTicketWithAssignmentAndLogsProcessingChange() {
		ComplaintResponse result = service.updateTicket(TOKEN, USER_ID, BRANCH_ID, FEEDBACK_ID,
				new UpdateComplaintTicketRequest("IN_PROGRESS", "HIGH", USER_ID, "Đang kiểm tra", null));

		assertThat(result.ticket().status()).isEqualTo("IN_PROGRESS");
		assertThat(result.ticket().assignedToUserId()).isEqualTo(USER_ID);
		ArgumentCaptor<Map<String, Object>> values = ArgumentCaptor.forClass(Map.class);
		verify(complaintRepository).insertTicket(eq(TOKEN), values.capture());
		assertThat(values.getValue()).containsEntry("feedback_id", FEEDBACK_ID)
				.containsEntry("status", "in_progress")
				.containsEntry("priority", "high")
				.containsEntry("assigned_to_user_id", USER_ID);
		verify(complaintRepository).insertLog(eq(TOKEN), anyMap());
	}

	@Test
	void rejectsUnknownStatus() {
		assertThatThrownBy(() -> service.updateTicket(TOKEN, USER_ID, BRANCH_ID, FEEDBACK_ID,
				new UpdateComplaintTicketRequest("DONE", "NORMAL", null, null, null)))
			.isInstanceOf(ApiException.class)
			.hasFieldOrPropertyWithValue("code", "INVALID_TICKET_STATUS");
	}

	@Test
	void requiresResolutionNoteWhenClosingTicket() {
		assertThatThrownBy(() -> service.updateTicket(TOKEN, USER_ID, BRANCH_ID, FEEDBACK_ID,
				new UpdateComplaintTicketRequest("CLOSED_WITH_NOTE", "NORMAL", null, null, null)))
			.isInstanceOf(ApiException.class)
			.hasFieldOrPropertyWithValue("code", "NOTE_REQUIRED");
	}

	// SCRUM-165 (E18.2): phân công người phụ trách mới phải tạo thông báo trong ứng dụng cho nhân sự đó.
	@Test
	void notifiesAssigneeWhenAssignmentChanges() {
		service.updateTicket(TOKEN, USER_ID, BRANCH_ID, FEEDBACK_ID,
				new UpdateComplaintTicketRequest("IN_PROGRESS", "HIGH", USER_ID, "Đang kiểm tra", null));

		ArgumentCaptor<Map<String, Object>> values = ArgumentCaptor.forClass(Map.class);
		verify(complaintRepository).insertNotification(values.capture());
		assertThat(values.getValue())
			.containsEntry("user_id", USER_ID)
			.containsEntry("type", "COMPLAINT_ASSIGNED")
			.containsEntry("business_id", BUSINESS_ID)
			.containsEntry("branch_id", BRANCH_ID)
			.containsEntry("feedback_id", FEEDBACK_ID);
	}

	// SCRUM-165 (E18.2): leo thang tăng một mức ưu tiên (NORMAL→HIGH), chuyển NEW→IN_PROGRESS và ghi nhật ký.
	@Test
	void escalatesPriorityAndReopensTicketWithLog() {
		ComplaintResponse result = service.escalate(TOKEN, USER_ID, BRANCH_ID, FEEDBACK_ID);

		assertThat(result.ticket().priority()).isEqualTo("HIGH");
		assertThat(result.ticket().status()).isEqualTo("IN_PROGRESS");
		verify(complaintRepository).insertLog(eq(TOKEN), anyMap());
	}

	// SCRUM-165 (E18.2): endpoint nhật ký trả các dòng ticket_logs kèm tên người thao tác.
	@Test
	void returnsChronologicalTicketLogs() {
		UUID ticketId = UUID.randomUUID();
		when(complaintRepository.findTickets(TOKEN, List.of(FEEDBACK_ID))).thenReturn(List.of(
				new IncidentTicketRow(ticketId, FEEDBACK_ID, USER_ID, "in_progress", "high", null, null,
						Instant.now())));
		when(complaintRepository.findLogs(TOKEN, ticketId)).thenReturn(List.of(
				new TicketLogRow(UUID.randomUUID(), USER_ID, "Nguyễn Văn A",
						"Ticket updated: status=IN_PROGRESS", Instant.parse("2026-11-06T04:00:00Z"))));

		var logs = service.logs(TOKEN, BRANCH_ID, FEEDBACK_ID);

		assertThat(logs).hasSize(1);
		assertThat(logs.get(0).actorName()).isEqualTo("Nguyễn Văn A");
		assertThat(logs.get(0).action()).contains("IN_PROGRESS");
	}

	// SCRUM-165 (E18.2): khiếu nại NEW gửi từ 2026-11-06, đồng hồ cố định 2026-11-08 → quá SLA 24h.
	@Test
	void marksOverdueWhenNewComplaintExceedsSla() {
		ComplaintService fixedClockService = new ComplaintService(accountRepository, staffRepository,
				complaintRepository,
				java.time.Clock.fixed(Instant.parse("2026-11-08T03:00:00Z"), java.time.ZoneOffset.UTC));

		ComplaintResponse result = fixedClockService.get(TOKEN, BRANCH_ID, FEEDBACK_ID);

		assertThat(result.status()).isEqualTo("NEW");
		assertThat(result.slaHours()).isEqualTo(24);
		assertThat(result.slaDueAt()).isEqualTo(Instant.parse("2026-11-07T03:00:00Z"));
		assertThat(result.overdue()).isTrue();
	}

	// SCRUM-606: nhân viên gửi quản lý duyệt từ Đang xử lý → Chờ quản lý duyệt.
	@Test
	void staffCanSubmitForManagerApprovalFromInProgress() {
		stubExistingTicket("in_progress");
		stubTicketUpdate();

		ComplaintResponse result = service.updateTicket(TOKEN, USER_ID, BRANCH_ID, FEEDBACK_ID,
				new UpdateComplaintTicketRequest("PENDING_APPROVAL", "NORMAL", USER_ID, "Đã xử lý xong, chờ duyệt", null));

		assertThat(result.ticket().status()).isEqualTo("PENDING_APPROVAL");
		ArgumentCaptor<Map<String, Object>> values = ArgumentCaptor.forClass(Map.class);
		verify(complaintRepository).updateTicket(eq(TOKEN), any(UUID.class), values.capture());
		assertThat(values.getValue()).containsEntry("status", "pending_approval");
	}

	// SCRUM-606: nhân viên thường không tự hoàn tất — kể cả khi đang chờ duyệt.
	@Test
	void nonManagerCannotResolvePendingApprovalTicket() {
		stubExistingTicket("pending_approval");

		assertThatThrownBy(() -> service.updateTicket(TOKEN, USER_ID, BRANCH_ID, FEEDBACK_ID,
				new UpdateComplaintTicketRequest("RESOLVED", "NORMAL", USER_ID, "Xong", null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("MANAGER_APPROVAL_REQUIRED");
				assertThat(ex.getStatus().value()).isEqualTo(403);
			});
	}

	// SCRUM-606: Chủ cơ sở duyệt hoàn tất từ Chờ quản lý duyệt.
	@Test
	void managerCanApprovePendingApprovalToResolved() {
		UUID managerId = UUID.randomUUID();
		stubExistingTicket("pending_approval");
		stubTicketUpdate();
		stubManager(managerId);

		ComplaintResponse result = service.updateTicket(TOKEN, managerId, BRANCH_ID, FEEDBACK_ID,
				new UpdateComplaintTicketRequest("RESOLVED", "NORMAL", USER_ID, "Đã kiểm tra, duyệt.", null));

		assertThat(result.ticket().status()).isEqualTo("RESOLVED");
	}

	// SCRUM-606: kể cả quản lý cũng không được nhảy thẳng Đang xử lý → Đã giải quyết.
	@Test
	void managerCannotSkipApprovalStep() {
		UUID managerId = UUID.randomUUID();
		stubExistingTicket("in_progress");
		stubManager(managerId);

		assertThatThrownBy(() -> service.updateTicket(TOKEN, managerId, BRANCH_ID, FEEDBACK_ID,
				new UpdateComplaintTicketRequest("RESOLVED", "NORMAL", USER_ID, "Xong", null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("INVALID_STATUS_TRANSITION");
				assertThat(ex.getStatus().value()).isEqualTo(422);
			});
	}

	// SCRUM-606: chưa xử lý (NEW/chưa có ticket) không gửi duyệt được.
	@Test
	void rejectsSubmitForApprovalWhenNotInProgress() {
		assertThatThrownBy(() -> service.updateTicket(TOKEN, USER_ID, BRANCH_ID, FEEDBACK_ID,
				new UpdateComplaintTicketRequest("PENDING_APPROVAL", "NORMAL", USER_ID, "Chờ duyệt", null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("INVALID_STATUS_TRANSITION");
				assertThat(ex.getStatus().value()).isEqualTo(422);
			});
	}

	// SCRUM-606: nhân viên không tự trả lại khiếu nại đang chờ duyệt về Đang xử lý.
	@Test
	void nonManagerCannotSendPendingApprovalBackToInProgress() {
		stubExistingTicket("pending_approval");

		assertThatThrownBy(() -> service.updateTicket(TOKEN, USER_ID, BRANCH_ID, FEEDBACK_ID,
				new UpdateComplaintTicketRequest("IN_PROGRESS", "NORMAL", USER_ID, null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex ->
				assertThat(ex.getCode()).isEqualTo("MANAGER_APPROVAL_REQUIRED"));
	}

	private void stubExistingTicket(String dbStatus) {
		when(complaintRepository.findTickets(TOKEN, List.of(FEEDBACK_ID))).thenReturn(List.of(
				new IncidentTicketRow(UUID.randomUUID(), FEEDBACK_ID, USER_ID, dbStatus, "normal", null, null,
						Instant.now())));
	}

	private void stubTicketUpdate() {
		when(complaintRepository.updateTicket(eq(TOKEN), any(UUID.class), anyMap())).thenAnswer(invocation -> {
			Map<String, Object> values = invocation.getArgument(2);
			return Optional.of(ticket(values));
		});
	}

	private void stubManager(UUID managerId) {
		when(accountRepository.findActiveMemberships(TOKEN, managerId)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), BUSINESS_ID, "ACTIVE", new RoleRef("OWNER"), null)));
	}

	private static ComplaintRow complaint() {
		return new ComplaintRow(FEEDBACK_ID, BRANCH_ID, UUID.randomUUID(), "0901234567", "Món ăn nguội.",
				"Món ăn nguội.", "COMPLETED", false, 1, "NEW", Instant.parse("2026-11-06T03:00:00Z"),
				new SurveyResponseSummary(2, Instant.parse("2026-11-06T02:59:00Z"), new SurveySessionSummary("Bàn 04")));
	}

	private static IncidentTicketRow ticket(Map<String, Object> values) {
		return new IncidentTicketRow(UUID.randomUUID(), (UUID) values.get("feedback_id"),
				(UUID) values.get("assigned_to_user_id"), (String) values.get("status"), (String) values.get("priority"),
				(String) values.get("resolution_note"), (UUID) values.get("compensation_voucher_id"), Instant.now());
	}
}
