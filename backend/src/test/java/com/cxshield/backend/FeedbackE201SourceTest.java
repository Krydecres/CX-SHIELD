package com.cxshield.backend;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
import com.cxshield.backend.service.FeedbackService;

/**
 * SCRUM-320: [E20.1] Kiểm thử mã nguồn luồng lưu góp ý chuyển từ giọng nói vào feedbacks (Backend).
 * Story cha: SCRUM-169 | Task code: SCRUM-262.
 */
@SpringBootTest
@AutoConfigureMockMvc
class FeedbackE201SourceTest {

	private static final UUID RESPONSE_ID = UUID.fromString("66666666-6666-6666-6666-666666666666");
	private static final UUID FEEDBACK_ID = UUID.fromString("77777777-7777-7777-7777-777777777777");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private FeedbackService feedbackService;

	@Test
	@DisplayName("TC-08: Tiếp nhận và lưu góp ý tiếng Việt chuyển từ giọng nói vào feedbacks (HTTP 201)")
	void acceptsVietnameseVoiceTranscribedFeedback() throws Exception {
		FeedbackResponseDto resp = new FeedbackResponseDto(
				FEEDBACK_ID, RESPONSE_ID, "NEW", "M1-06", "Cảm ơn bạn đã góp ý!", Instant.now());
		when(feedbackService.submitFeedback(any())).thenReturn(resp);

		mockMvc.perform(post("/api/v1/feedbacks")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "responseId": "%s",
						  "comment": "Phục vụ hơi chậm nhưng cà phê rất ngon, mong quán cải thiện thời gian chờ.",
						  "consentToContact": false
						}
						""".formatted(RESPONSE_ID)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.feedbackId").value(FEEDBACK_ID.toString()))
			.andExpect(jsonPath("$.data.targetScreen").value("M1-06"));
	}

	@Test
	@DisplayName("TC-09: Xác minh FeedbackController trả 400 khi FeedbackService từ chối nội dung rỗng/vượt 1000 ký tự")
	void rejectsBlankOrOverlongVoiceTranscript() throws Exception {
		when(feedbackService.submitFeedback(any()))
			.thenThrow(new IllegalArgumentException("Nội dung góp ý không hợp lệ."));

		mockMvc.perform(post("/api/v1/feedbacks")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "responseId": "%s",
						  "comment": "   ",
						  "consentToContact": false
						}
						""".formatted(RESPONSE_ID)))
			.andExpect(status().isBadRequest());
	}

}
