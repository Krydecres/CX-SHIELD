package com.cxshield.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.complaint.ComplaintDtos.ComplaintResponse;
import com.cxshield.backend.complaint.ComplaintService;
import com.cxshield.backend.dto.FeedbackRequestDto;
import com.cxshield.backend.entity.Feedback;
import com.cxshield.backend.entity.SurveyResponse;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.repository.FeedbackRepository;
import com.cxshield.backend.repository.FeedbackTopicLinkRepository;
import com.cxshield.backend.repository.FeedbackTopicRepository;
import com.cxshield.backend.repository.SurveyResponseRepository;
import com.cxshield.backend.repository.SurveySessionRepository;
import com.cxshield.backend.service.RecaptchaService;
import com.cxshield.backend.service.impl.FeedbackServiceImpl;

/**
 * SCRUM-323: [E20.2] Kiểm thử mã nguồn chuyển giọng nói thành chữ (STT) — Backend.
 * Story cha: SCRUM-170 | Task code: SCRUM-263.
 */
@SpringBootTest
@AutoConfigureMockMvc
class FeedbackE202SttSourceTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BRANCH_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID FEEDBACK_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
	private static final UUID RESPONSE_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
	private static final UUID SESSION_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
	private static final UUID BUSINESS_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ComplaintService complaintService;

	private FeedbackServiceImpl createRealService(FeedbackRepository feedbackRepo) {
		SurveyResponseRepository responseRepo = mock(SurveyResponseRepository.class);
		SurveySessionRepository sessionRepo = mock(SurveySessionRepository.class);
		FeedbackTopicRepository topicRepo = mock(FeedbackTopicRepository.class);
		FeedbackTopicLinkRepository topicLinkRepo = mock(FeedbackTopicLinkRepository.class);
		RecaptchaService recaptcha = mock(RecaptchaService.class);
		ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

		SurveyResponse response = new SurveyResponse();
		response.setId(RESPONSE_ID);
		response.setSessionId(SESSION_ID);
		response.setStarRating(2);
		when(responseRepo.findById(RESPONSE_ID)).thenReturn(Optional.of(response));

		SurveySession session = new SurveySession();
		session.setId(SESSION_ID);
		session.setBusinessId(BUSINESS_ID);
		session.setBranchId(BRANCH_ID);
		when(sessionRepo.findById(SESSION_ID)).thenReturn(Optional.of(session));
		when(feedbackRepo.findByResponseId(RESPONSE_ID)).thenReturn(Optional.empty());

		return new FeedbackServiceImpl(feedbackRepo, topicRepo, topicLinkRepo, responseRepo, sessionRepo, events, recaptcha);
	}

	@Test
	@DisplayName("TC-01 & TC-02: Lưu transcript_text đã trim + stt_status COMPLETED, và đặt NONE khi trống")
	void savesTrimmedTranscriptWithCompletedStatusAndNoneWhenBlank() {
		FeedbackRepository feedbackRepo = mock(FeedbackRepository.class);
		FeedbackServiceImpl service = createRealService(feedbackRepo);

		FeedbackRequestDto withTranscript = new FeedbackRequestDto();
		withTranscript.setResponseId(RESPONSE_ID);
		withTranscript.setCommentText("Món ra hơi chậm");
		withTranscript.setTranscriptText("   Món ra hơi chậm   ");
		service.submitFeedback(withTranscript);

		ArgumentCaptor<Feedback> captor = ArgumentCaptor.forClass(Feedback.class);
		verify(feedbackRepo).save(captor.capture());
		assertThat(captor.getValue().getTranscriptText()).isEqualTo("Món ra hơi chậm");
		assertThat(captor.getValue().getSttStatus()).isEqualTo("COMPLETED");

		FeedbackRepository feedbackRepo2 = mock(FeedbackRepository.class);
		FeedbackServiceImpl service2 = createRealService(feedbackRepo2);
		FeedbackRequestDto blankTranscript = new FeedbackRequestDto();
		blankTranscript.setResponseId(RESPONSE_ID);
		blankTranscript.setCommentText("Góp ý gõ tay");
		blankTranscript.setTranscriptText("   ");
		service2.submitFeedback(blankTranscript);

		ArgumentCaptor<Feedback> captor2 = ArgumentCaptor.forClass(Feedback.class);
		verify(feedbackRepo2).save(captor2.capture());
		assertThat(captor2.getValue().getTranscriptText()).isNull();
		assertThat(captor2.getValue().getSttStatus()).isEqualTo("NONE");
	}

	@Test
	@DisplayName("TC-03: Chặn transcriptText vượt quá 1000 ký tự (1001 ký tự)")
	void rejectsTranscriptOver1000Characters() {
		FeedbackRepository feedbackRepo = mock(FeedbackRepository.class);
		FeedbackServiceImpl service = createRealService(feedbackRepo);

		FeedbackRequestDto dto = new FeedbackRequestDto();
		dto.setResponseId(RESPONSE_ID);
		dto.setCommentText("Góp ý ngắn");
		dto.setTranscriptText("a".repeat(1001));

		assertThatThrownBy(() -> service.submitFeedback(dto))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("1000");
		verify(feedbackRepo, never()).save(any());
	}

	@Test
	@DisplayName("TC-04: Chặn GET /complaints/{id} không JWT (401) và trả transcriptText + sttStatus khi có JWT (200)")
	void enforcesJwtAndReturnsTranscriptOnComplaintDetail() throws Exception {
		mockMvc.perform(get("/api/v1/branches/{branchId}/complaints/{feedbackId}", BRANCH_ID, FEEDBACK_ID))
			.andExpect(status().isUnauthorized());

		ComplaintResponse detail = new ComplaintResponse(
				FEEDBACK_ID, BRANCH_ID, RESPONSE_ID, 2,
				Instant.parse("2026-12-09T05:00:00Z"),
				Instant.parse("2026-12-09T05:01:00Z"),
				"Bàn 04", "0901234567", "Món ra chậm", "Bản chữ STT tiếng Việt", "COMPLETED",
				false, 1, "NEW", null);
		when(complaintService.get(eq("manager-jwt"), eq(BRANCH_ID), eq(FEEDBACK_ID))).thenReturn(detail);

		mockMvc.perform(get("/api/v1/branches/{branchId}/complaints/{feedbackId}", BRANCH_ID, FEEDBACK_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("manager-jwt"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.transcriptText").value("Bản chữ STT tiếng Việt"))
			.andExpect(jsonPath("$.sttStatus").value("COMPLETED"));
	}

}
