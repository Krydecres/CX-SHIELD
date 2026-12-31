package com.cxshield.backend.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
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

import com.cxshield.backend.dto.FeedbackResponseDto;

/**
 * SCRUM-373: [E19.3] Kiểm thử tự động (qa-auto) luồng tích hợp reCAPTCHA v3 (Backend).
 * Story cha: SCRUM-168 | Task code: SCRUM-279.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RecaptchaE193AutomationTest {

	private static final UUID RESPONSE_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID FEEDBACK_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private FeedbackService feedbackService;

	@Test
	@DisplayName("TC-01: Smoke POST /api/v1/feedbacks kèm recaptchaToken hợp lệ trả 200 OK")
	void smokeSubmitFeedbackWithValidRecaptchaToken() throws Exception {
		when(feedbackService.submitFeedback(any())).thenReturn(
				new FeedbackResponseDto(FEEDBACK_ID, RESPONSE_ID, "NEW", "M1-06", "Cảm ơn!", Instant.now()));

		mockMvc.perform(post("/api/v1/feedbacks")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "responseId": "%s",
						  "commentText": "Góp ý người thật",
						  "recaptchaToken": "valid-v3-token",
						  "consentToContact": false
						}
						""".formatted(RESPONSE_ID)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.feedbackId").value(FEEDBACK_ID.toString()))
			.andExpect(jsonPath("$.data.targetScreen").value("M1-06"));
	}

	@Test
	@DisplayName("TC-02: Automation chặn bot khi reCAPTCHA thất bại / điểm thấp bằng HTTP 400")
	void blocksBotWhenRecaptchaVerificationFails() throws Exception {
		when(feedbackService.submitFeedback(any()))
			.thenThrow(new IllegalArgumentException("Yêu cầu không vượt qua kiểm tra bảo mật reCAPTCHA"));

		mockMvc.perform(post("/api/v1/feedbacks")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "responseId": "%s",
						  "commentText": "Bot spam",
						  "recaptchaToken": "bot-low-score-token",
						  "consentToContact": false
						}
						""".formatted(RESPONSE_ID)))
			.andExpect(status().isBadRequest());
	}

}
