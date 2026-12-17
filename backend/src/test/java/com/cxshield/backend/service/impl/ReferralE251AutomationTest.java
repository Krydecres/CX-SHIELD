package com.cxshield.backend.service.impl;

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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.dto.ReferralResponseDto;
import com.cxshield.backend.service.ReferralService;

/**
 * SCRUM-379: [E25.1] Kiểm thử tự động (qa-auto) luồng link giới thiệu sau khảo sát M2-03 (Backend).
 * Story cha: SCRUM-180 | Task code: SCRUM-281.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReferralE251AutomationTest {

	private static final UUID SESSION_ID = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ReferralService referralService;

	@Test
	@DisplayName("TC-01: Smoke POST /api/v1/surveys/{sessionId}/referral sinh và trả link giới thiệu hợp lệ")
	void smokeCreateOrFetchReferralLink() throws Exception {
		ReferralResponseDto dto = new ReferralResponseDto(
				"REFAUTO234",
				"https://app.cxshield.vn/s/MC-B04?ref=REFAUTO234",
				Instant.parse("2026-12-09T06:50:00Z"));
		when(referralService.getOrCreateReferral(SESSION_ID)).thenReturn(dto);

		mockMvc.perform(post("/api/v1/surveys/{sessionId}/referral", SESSION_ID))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.success").value(true))
			.andExpect(jsonPath("$.data.referralCode").value("REFAUTO234"))
			.andExpect(jsonPath("$.data.referralUrl").value("https://app.cxshield.vn/s/MC-B04?ref=REFAUTO234"));
	}

	@Test
	@DisplayName("TC-02: Automation kiểm tra phản hồi khi không tìm thấy phiên (400) và ghi nhận 500 khi phiên chưa hoàn thành")
	void rejectsUnknownOrIncompleteSurveySessionReferral() throws Exception {
		when(referralService.getOrCreateReferral(SESSION_ID))
			.thenThrow(new IllegalArgumentException("Không tìm thấy phiên khảo sát"))
			.thenThrow(new IllegalStateException("Phiên khảo sát chưa hoàn thành"));

		mockMvc.perform(post("/api/v1/surveys/{sessionId}/referral", SESSION_ID))
			.andExpect(status().isBadRequest());

		// Da fix SCRUM-559: phien chua hoan thanh tra 409 Conflict thay vi 500
		mockMvc.perform(post("/api/v1/surveys/{sessionId}/referral", SESSION_ID))
			.andExpect(status().isConflict());
	}

}
