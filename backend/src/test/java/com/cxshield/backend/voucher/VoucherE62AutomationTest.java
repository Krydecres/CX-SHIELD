package com.cxshield.backend.voucher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.dto.RateResultDto;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.reward.SurveyRewardIssuer;
import com.cxshield.backend.reward.SurveyRewardRepository;
import com.cxshield.backend.reward.SurveyRewardRepository.SurveyRewardResult;
import com.cxshield.backend.reward.dto.RewardAwardDto;
import com.cxshield.backend.service.SurveyService;

/**
 * SCRUM-313: [E6.2] Kiểm thử tự động (qa-auto) luồng cấp và nhận voucher M2-02
 * cho cả đánh giá cao (5 sao) và đánh giá thấp (2 sao) không yêu cầu đăng Google Maps.
 */
@SpringBootTest
@AutoConfigureMockMvc
class VoucherE62AutomationTest {

	private static final UUID SESSION_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
	private static final UUID RESPONSE_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
	private static final UUID REWARD_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private SurveyService surveyService;

	@Test
	@DisplayName("TC-01: Smoke POST /api/v1/surveys/rate (5 sao) trả ngay voucher mà không yêu cầu đăng Google")
	void smokeHighStarRateReturnsVoucherImmediately() throws Exception {
		OffsetDateTime expiresAt = OffsetDateTime.parse("2026-12-31T23:59:59Z");
		RewardAwardDto reward = new RewardAwardDto(
				REWARD_ID,
				"Voucher giảm 15% tri ân",
				"DISCOUNT_PERCENT",
				15L,
				"Áp dụng mọi hóa đơn",
				expiresAt,
				"CX5STAR234");
		RateResultDto result = new RateResultDto();
		result.setResponseId(RESPONSE_ID);
		result.setSessionId(SESSION_ID);
		result.setStarRating(5);
		result.setSentimentGroup("POSITIVE");
		result.setTargetScreen("M1-02");
		result.setSuggestedKeywords(List.of("Phục vụ nhanh"));
		result.setRewardAward(reward);

		when(surveyService.submitRating(any())).thenReturn(result);

		mockMvc.perform(post("/api/v1/surveys/rate")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "sessionId": "%s",
						  "starRating": 5
						}
						""".formatted(SESSION_ID)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.targetScreen").value("M1-02"))
			.andExpect(jsonPath("$.data.rewardAward.voucherCode").value("CX5STAR234"))
			.andExpect(jsonPath("$.data.rewardAward.type").value("DISCOUNT_PERCENT"))
			.andExpect(jsonPath("$.data.rewardAward.value").value(15));
	}

	@Test
	@DisplayName("TC-02: Automation POST /api/v1/surveys/rate (2 sao) cấp voucher cảm ơn tương đương đánh giá cao")
	void automationLowStarRateReturnsEqualVoucher() throws Exception {
		OffsetDateTime expiresAt = OffsetDateTime.parse("2026-12-31T23:59:59Z");
		RewardAwardDto reward = new RewardAwardDto(
				REWARD_ID,
				"Voucher giảm 15% tri ân",
				"DISCOUNT_PERCENT",
				15L,
				"Áp dụng mọi hóa đơn",
				expiresAt,
				"CX2STAR567");
		RateResultDto result = new RateResultDto();
		result.setResponseId(RESPONSE_ID);
		result.setSessionId(SESSION_ID);
		result.setStarRating(2);
		result.setSentimentGroup("NEGATIVE");
		result.setTargetScreen("M1-04");
		result.setRewardAward(reward);

		when(surveyService.submitRating(any())).thenReturn(result);

		mockMvc.perform(post("/api/v1/surveys/rate")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "sessionId": "%s",
						  "starRating": 2
						}
						""".formatted(SESSION_ID)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.targetScreen").value("M1-04"))
			.andExpect(jsonPath("$.data.rewardAward.voucherCode").value("CX2STAR567"))
			.andExpect(jsonPath("$.data.rewardAward.type").value("DISCOUNT_PERCENT"))
			.andExpect(jsonPath("$.data.rewardAward.value").value(15));
	}

	@Test
	@DisplayName("TC-03: Automation phát hành mã voucher 10 ký tự hợp lệ và voucherId ổn định cho đủ 4 loại quà")
	void automationIssuesValidIdempotentVoucherForAllFourRewardTypes() {
		Object[][] types = new Object[][] {
			{ "DISCOUNT_PERCENT", 15L, "VCHPCT2345" },
			{ "FREE_ITEM", 1L, "VCHITM2345" },
			{ "GIFT", 1L, "VCHGFT2345" },
			{ "DISCOUNT_AMOUNT", 20000L, "VCHAMT2345" }
		};
		OffsetDateTime expiresAt = OffsetDateTime.parse("2026-12-31T23:59:59Z");

		for (Object[] t : types) {
			UUID sessionId = UUID.randomUUID();
			UUID expectedVoucherId = UUID.nameUUIDFromBytes(
					("cxshield-survey-voucher:" + sessionId).getBytes(StandardCharsets.UTF_8));
			SurveyRewardRepository repo = mock(SurveyRewardRepository.class);
			when(repo.issue(eq(sessionId), any(UUID.class), eq(expectedVoucherId),
					argThat(code -> code.matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{10}"))))
				.thenReturn(Optional.of(new SurveyRewardResult(
						true, REWARD_ID, "Quà " + t[0], (String) t[0], (Long) t[1], "Điều kiện", expiresAt, (String) t[2])));

			SurveySession session = new SurveySession();
			session.setId(sessionId);

			SurveyRewardIssuer issuer = new SurveyRewardIssuer(repo);
			Optional<RewardAwardDto> first = issuer.award(session);
			Optional<RewardAwardDto> second = issuer.award(session);

			assertThat(first).isPresent();
			assertThat(second).isPresent();
			assertThat(first.get().voucherCode()).isEqualTo(t[2]);
			assertThat(second.get().voucherCode()).isEqualTo(t[2]);
		}
	}

	@Test
	@DisplayName("TC-04: Trả về Optional.empty an toàn khi quà hết lượt hoặc hết hạn")
	void returnsEmptySafelyWhenRewardUnavailable() {
		UUID sessionId = UUID.randomUUID();
		SurveyRewardRepository repo = mock(SurveyRewardRepository.class);
		when(repo.issue(eq(sessionId), any(UUID.class), any(UUID.class), any(String.class)))
			.thenReturn(Optional.of(new SurveyRewardResult(false, null, null, null, 0L, null, null, null)));

		SurveySession session = new SurveySession();
		session.setId(sessionId);

		assertThat(new SurveyRewardIssuer(repo).award(session)).isEmpty();
	}

}
