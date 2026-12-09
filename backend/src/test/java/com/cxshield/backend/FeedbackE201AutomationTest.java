package com.cxshield.backend;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.dto.FeedbackResponseDto;
import com.cxshield.backend.service.FeedbackService;

/**
 * SCRUM-322: [E20.1] Kiểm thử tự động (qa-auto) luồng gửi góp ý bằng giọng nói (Backend).
 * Story cha: SCRUM-169 | Task code: SCRUM-262.
 */
@SpringBootTest
@AutoConfigureMockMvc
class FeedbackE201AutomationTest {

	private static final UUID RESPONSE_ID = UUID.fromString("88888888-8888-8888-8888-888888888888");
	private static final UUID FEEDBACK_ID = UUID.fromString("99999999-9999-9999-9999-999999999999");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private FeedbackService feedbackService;

	@Test
	@DisplayName("TC-05: Smoke GET /api/v1/feedbacks/topics và POST /api/v1/feedbacks từ văn bản giọng nói")
	void smokeTopicsAndVoiceFeedbackSubmission() throws Exception {
		when(feedbackService.getActiveTopics()).thenReturn(List.of());
		when(feedbackService.submitFeedback(any())).thenReturn(
				new FeedbackResponseDto(FEEDBACK_ID, RESPONSE_ID, "NEW", "M1-06", "Cảm ơn bạn đã góp ý!", Instant.now()));

		mockMvc.perform(get("/api/v1/feedbacks/topics"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.success").value(true));

		mockMvc.perform(post("/api/v1/feedbacks")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "responseId": "%s",
						  "comment": "Bàn hơi dơ và đợi nước lâu",
						  "consentToContact": true,
						  "customerPhone": "0901234567"
						}
						""".formatted(RESPONSE_ID)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.feedbackId").value(FEEDBACK_ID.toString()))
			.andExpect(jsonPath("$.data.targetScreen").value("M1-06"));
	}

	@Test
	@DisplayName("TC-06: Automation kiểm tra POST /api/v1/feedbacks trả 400 khi nội dung góp ý rỗng")
	void rejectsEmptyFeedbackPayload() throws Exception {
		when(feedbackService.submitFeedback(any()))
			.thenThrow(new IllegalArgumentException("Nội dung góp ý không được để trống."));

		mockMvc.perform(post("/api/v1/feedbacks")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "responseId": "%s",
						  "comment": "",
						  "consentToContact": false
						}
						""".formatted(RESPONSE_ID)))
			.andExpect(status().isBadRequest());
	}

}
