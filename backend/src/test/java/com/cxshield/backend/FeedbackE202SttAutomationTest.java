package com.cxshield.backend;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.complaint.ComplaintDtos.ComplaintResponse;
import com.cxshield.backend.complaint.ComplaintService;
import com.cxshield.backend.dto.FeedbackResponseDto;
import com.cxshield.backend.service.FeedbackService;

/**
 * SCRUM-325: [E20.2] Kiểm thử tự động (qa-auto) chuyển giọng nói thành chữ (STT) & D4-05 (Backend).
 * Story cha: SCRUM-170 | Task code: SCRUM-263.
 */
@SpringBootTest
@AutoConfigureMockMvc
class FeedbackE202SttAutomationTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BRANCH_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID FEEDBACK_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
	private static final UUID RESPONSE_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private FeedbackService feedbackService;

	@MockitoBean
	private ComplaintService complaintService;

	@Test
	@DisplayName("TC-01: Smoke POST /api/v1/feedbacks gửi kèm transcriptText tiếng Việt")
	void smokeSubmitFeedbackWithVoiceTranscript() throws Exception {
		when(feedbackService.submitFeedback(any())).thenReturn(
				new FeedbackResponseDto(FEEDBACK_ID, RESPONSE_ID, "NEW", "M1-06", "Cảm ơn!", Instant.now()));

		mockMvc.perform(post("/api/v1/feedbacks")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "responseId": "%s",
						  "commentText": "Quán đông nên đợi món hơi lâu",
						  "transcriptText": "Quán đông nên đợi món hơi lâu",
						  "consentToContact": false
						}
						""".formatted(RESPONSE_ID)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.feedbackId").value(FEEDBACK_ID.toString()))
			.andExpect(jsonPath("$.data.targetScreen").value("M1-06"));
	}

	@Test
	@DisplayName("TC-02: Automation GET /api/v1/branches/{id}/complaints/{id} trả transcriptText và sttStatus COMPLETED")
	void automationComplaintDetailReturnsSttTranscript() throws Exception {
		ComplaintResponse detail = new ComplaintResponse(
				FEEDBACK_ID, BRANCH_ID, RESPONSE_ID, 2,
				Instant.parse("2026-12-09T05:00:00Z"),
				Instant.parse("2026-12-09T05:01:00Z"),
				"Bàn 04", "0901234567", "Quán đông nên đợi món hơi lâu",
				"Quán đông nên đợi món hơi lâu", "COMPLETED",
				false, 1, "NEW", null);
		when(complaintService.get(eq("test-owner-jwt"), eq(BRANCH_ID), eq(FEEDBACK_ID))).thenReturn(detail);

		mockMvc.perform(get("/api/v1/branches/{branchId}/complaints/{feedbackId}", BRANCH_ID, FEEDBACK_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-owner-jwt"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.transcriptText").value("Quán đông nên đợi món hơi lâu"))
			.andExpect(jsonPath("$.sttStatus").value("COMPLETED"));
	}

	@Test
	@DisplayName("TC-03: Automation chặn GET /complaints/{id} khi không có JWT (HTTP 401)")
	void rejectsUnauthenticatedComplaintDetailAccess() throws Exception {
		mockMvc.perform(get("/api/v1/branches/{branchId}/complaints/{feedbackId}", BRANCH_ID, FEEDBACK_ID))
			.andExpect(status().isUnauthorized());
	}

}
