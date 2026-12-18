package com.cxshield.backend.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.account.StaffRepository;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.complaint.ComplaintDtos.ComplaintResponse;
import com.cxshield.backend.complaint.ComplaintRepository.ComplaintRow;
import com.cxshield.backend.complaint.ComplaintRepository.IncidentTicketRow;
import com.cxshield.backend.complaint.ComplaintRepository.SurveyResponseSummary;
import com.cxshield.backend.complaint.ComplaintRepository.SurveySessionSummary;
import com.cxshield.backend.service.FeedbackService;

/**
 * SCRUM-301 (E20.3): Unit test quản lý tệp âm thanh đính kèm trong hồ sơ khiếu nại CRM.
 */
class ComplaintVoiceServiceTest {

	private static final String TOKEN = "manager-token";
	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID BRANCH_ID = UUID.randomUUID();
	private static final UUID FEEDBACK_ID = UUID.randomUUID();
	private static final UUID MANAGER_ID = UUID.randomUUID();
	private static final UUID STAFF_ID = UUID.randomUUID();

	private AccountRepository accountRepository;
	private StaffRepository staffRepository;
	private ComplaintRepository complaintRepository;
	private FeedbackService feedbackService;
	private AuditLogService auditLogService;
	private ComplaintService service;

	@TempDir
	Path tempVoicesDir;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		staffRepository = mock(StaffRepository.class);
		complaintRepository = mock(ComplaintRepository.class);
		feedbackService = mock(FeedbackService.class);
		auditLogService = mock(AuditLogService.class);
		service = new ComplaintService(accountRepository, staffRepository, complaintRepository,
				Clock.fixed(Instant.parse("2026-12-08T10:00:00Z"), ZoneOffset.UTC));
		service.setFeedbackService(feedbackService);
		service.setAuditLogService(auditLogService);
		service.setVoiceUploadDir(tempVoicesDir.toString());

		when(accountRepository.findBranch(TOKEN, BRANCH_ID)).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "BR-01", "Chi nhánh Trung tâm", null, null, "ACTIVE", null)));
		when(accountRepository.findActiveMemberships(TOKEN, MANAGER_ID)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), BUSINESS_ID, "ACTIVE", new RoleRef("BRANCH_MANAGER"), null)));
		when(accountRepository.findActiveMemberships(TOKEN, STAFF_ID)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), BUSINESS_ID, "ACTIVE", new RoleRef("STAFF"), null)));
		when(complaintRepository.findTickets(TOKEN, List.of(FEEDBACK_ID))).thenReturn(List.of());
	}

	@Test
	void getReturnsVoiceRecordUrlAndDurationFromFeedbackRow() {
		when(complaintRepository.findById(TOKEN, BUSINESS_ID, BRANCH_ID, FEEDBACK_ID)).thenReturn(Optional.of(
				complaint("/uploads/voices/sample-1.webm", 42, "Nhân viên phục vụ chậm", "COMPLETED")));

		ComplaintResponse response = service.get(TOKEN, BRANCH_ID, FEEDBACK_ID);

		assertThat(response.voiceRecordUrl()).isEqualTo("/uploads/voices/sample-1.webm");
		assertThat(response.voiceDurationSeconds()).isEqualTo(42);
		assertThat(response.transcriptText()).isEqualTo("Nhân viên phục vụ chậm");
		assertThat(response.sttStatus()).isEqualTo("COMPLETED");
	}

	@Test
	void managerCanAttachVoiceRecordingUpdatesFeedbackAndWritesLogs() {
		UUID ticketId = UUID.randomUUID();
		when(complaintRepository.findById(TOKEN, BUSINESS_ID, BRANCH_ID, FEEDBACK_ID))
			.thenReturn(Optional.of(complaint(null, null, null, "NONE")));
		when(complaintRepository.findTickets(TOKEN, List.of(FEEDBACK_ID))).thenReturn(List.of(
				new IncidentTicketRow(ticketId, FEEDBACK_ID, MANAGER_ID, "in_progress", "high", null, null,
						Instant.now())));
		MockMultipartFile audio = new MockMultipartFile("file", "evidence.webm", "audio/webm",
				new byte[] { 1, 2, 3, 4 });
		when(feedbackService.uploadVoiceRecording(audio)).thenReturn("/uploads/voices/attached-1.webm");

		ComplaintResponse result = service.attachVoice(TOKEN, MANAGER_ID, BRANCH_ID, FEEDBACK_ID, audio, 65,
				"Khách phản ánh thái độ nhân viên.");

		assertThat(result.voiceRecordUrl()).isEqualTo("/uploads/voices/attached-1.webm");
		assertThat(result.voiceDurationSeconds()).isEqualTo(65);
		assertThat(result.transcriptText()).isEqualTo("Khách phản ánh thái độ nhân viên.");
		assertThat(result.sttStatus()).isEqualTo("COMPLETED");

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> updatesCaptor = ArgumentCaptor.forClass(Map.class);
		verify(complaintRepository).updateFeedbackVoice(eq(BUSINESS_ID), eq(BRANCH_ID), eq(FEEDBACK_ID),
				updatesCaptor.capture());
		assertThat(updatesCaptor.getValue())
			.containsEntry("voice_record_url", "/uploads/voices/attached-1.webm")
			.containsEntry("voice_duration_seconds", 65)
			.containsEntry("stt_status", "COMPLETED");
		verify(complaintRepository).insertLog(eq(TOKEN), anyMap());
		verify(auditLogService).recordForUser(eq(TOKEN), eq(BUSINESS_ID), eq(MANAGER_ID), eq("UPDATE"), eq("COMPLAINT"),
				eq(FEEDBACK_ID.toString()), eq(BRANCH_ID), anyMap(), anyMap(), any());
	}

	@Test
	void staffCannotAttachVoiceRecordingReturnsForbidden() {
		MockMultipartFile audio = new MockMultipartFile("file", "evidence.webm", "audio/webm",
				new byte[] { 1, 2, 3 });

		assertThatThrownBy(() -> service.attachVoice(TOKEN, STAFF_ID, BRANCH_ID, FEEDBACK_ID, audio, 10, null))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(403);
				assertThat(ex.getCode()).isEqualTo("VOICE_MANAGE_FORBIDDEN");
			});
		verify(complaintRepository, never()).updateFeedbackVoice(any(), any(), any(), anyMap());
	}

	@Test
	void rejectsInvalidAudioDurationAndInvalidFileFormat() {
		when(complaintRepository.findById(TOKEN, BUSINESS_ID, BRANCH_ID, FEEDBACK_ID))
			.thenReturn(Optional.of(complaint(null, null, null, "NONE")));
		MockMultipartFile file = new MockMultipartFile("file", "bad.txt", "text/plain", "hello".getBytes());

		assertThatThrownBy(() -> service.attachVoice(TOKEN, MANAGER_ID, BRANCH_ID, FEEDBACK_ID, file, -5, null))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(422);
				assertThat(ex.getCode()).isEqualTo("INVALID_VOICE_DURATION");
			});

		when(feedbackService.uploadVoiceRecording(file))
			.thenThrow(new IllegalArgumentException("Định dạng ghi âm không được hỗ trợ."));
		assertThatThrownBy(() -> service.attachVoice(TOKEN, MANAGER_ID, BRANCH_ID, FEEDBACK_ID, file, 15, null))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(422);
				assertThat(ex.getCode()).isEqualTo("INVALID_VOICE_FILE");
			});
	}

	@Test
	void managerCanRemoveVoiceRecordingAndResetsSttWhenNoTranscript() {
		when(complaintRepository.findById(TOKEN, BUSINESS_ID, BRANCH_ID, FEEDBACK_ID))
			.thenReturn(Optional.of(complaint("/uploads/voices/old.mp3", 30, null, "PENDING")));

		ComplaintResponse result = service.removeVoice(TOKEN, MANAGER_ID, BRANCH_ID, FEEDBACK_ID);

		assertThat(result.voiceRecordUrl()).isNull();
		assertThat(result.voiceDurationSeconds()).isNull();
		assertThat(result.sttStatus()).isEqualTo("NONE");
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> updatesCaptor = ArgumentCaptor.forClass(Map.class);
		verify(complaintRepository).updateFeedbackVoice(eq(BUSINESS_ID), eq(BRANCH_ID), eq(FEEDBACK_ID),
				updatesCaptor.capture());
		assertThat(updatesCaptor.getValue())
			.containsEntry("voice_record_url", null)
			.containsEntry("voice_duration_seconds", null)
			.containsEntry("stt_status", "NONE");
	}

	@Test
	void removeVoiceRejectsNonManagerAndMissingVoice() {
		assertThatThrownBy(() -> service.removeVoice(TOKEN, STAFF_ID, BRANCH_ID, FEEDBACK_ID))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(403);
				assertThat(ex.getCode()).isEqualTo("VOICE_MANAGE_FORBIDDEN");
			});

		when(complaintRepository.findById(TOKEN, BUSINESS_ID, BRANCH_ID, FEEDBACK_ID))
			.thenReturn(Optional.of(complaint(null, null, null, "NONE")));
		assertThatThrownBy(() -> service.removeVoice(TOKEN, MANAGER_ID, BRANCH_ID, FEEDBACK_ID))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(404);
				assertThat(ex.getCode()).isEqualTo("VOICE_NOT_FOUND");
			});
	}

	@Test
	void downloadVoiceStreamsStoredAudioAndBlocksPathTraversal() throws Exception {
		byte[] payload = "RIFF-audio-evidence".getBytes();
		Files.write(tempVoicesDir.resolve("evidence-123.wav"), payload);
		when(complaintRepository.findById(TOKEN, BUSINESS_ID, BRANCH_ID, FEEDBACK_ID))
			.thenReturn(Optional.of(complaint("/uploads/voices/evidence-123.wav", 12, null, "NONE")));

		ComplaintService.VoiceDownload download = service.downloadVoice(TOKEN, BRANCH_ID, FEEDBACK_ID);

		assertThat(download.bytes()).isEqualTo(payload);
		assertThat(download.contentType()).isEqualTo("audio/wav");
		assertThat(download.fileName()).isEqualTo("complaint-" + FEEDBACK_ID + ".wav");

		// Path traversal attempt must be rejected with 404 VOICE_NOT_FOUND
		when(complaintRepository.findById(TOKEN, BUSINESS_ID, BRANCH_ID, FEEDBACK_ID))
			.thenReturn(Optional.of(complaint("/uploads/voices/../../secret.txt", 12, null, "NONE")));
		assertThatThrownBy(() -> service.downloadVoice(TOKEN, BRANCH_ID, FEEDBACK_ID))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(404);
				assertThat(ex.getCode()).isEqualTo("VOICE_NOT_FOUND");
			});
	}

	private static ComplaintRow complaint(String voiceUrl, Integer durationSeconds, String transcript,
			String sttStatus) {
		return new ComplaintRow(FEEDBACK_ID, BRANCH_ID, UUID.randomUUID(), "0901234567", "Thái độ phục vụ chưa tốt.",
				transcript, sttStatus, true, 3, "NEW", Instant.parse("2026-12-08T08:00:00Z"),
				new SurveyResponseSummary(1, Instant.parse("2026-12-08T07:59:00Z"),
						new SurveySessionSummary("Bàn 09")),
				voiceUrl, durationSeconds);
	}
}
