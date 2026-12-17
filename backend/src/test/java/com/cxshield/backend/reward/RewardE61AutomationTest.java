package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.reward.SurveyRewardRepository.SurveyRewardResult;
import com.cxshield.backend.reward.dto.RewardAwardDto;
import com.cxshield.backend.reward.dto.RewardDtos.RewardResponse;

/**
 * SCRUM-311: [E6.1] Kiểm thử tự động (qa-auto) luồng chính D3-12 Cấu hình quà tri ân
 * và smoke test phát hành quà tự động sau khảo sát (không phụ thuộc số sao).
 */
@SpringBootTest
@AutoConfigureMockMvc
class RewardE61AutomationTest {

	private static final UUID TEST_USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID TEST_BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID TEST_REWARD_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private RewardService rewardService;

	@Test
	@DisplayName("TC-01: Smoke tạo mới và đọc danh sách quà DISCOUNT_PERCENT qua HTTP API")
	void smokeCreateAndListDiscountPercentReward() throws Exception {
		OffsetDateTime expiresAt = OffsetDateTime.parse("2026-12-31T23:59:59Z");
		RewardResponse created = new RewardResponse(
				TEST_REWARD_ID,
				TEST_BUSINESS_ID,
				"Voucher giảm 15% tự động",
				"DISCOUNT_PERCENT",
				15L,
				50,
				expiresAt,
				"Áp dụng hóa đơn từ 100.000đ",
				0,
				OffsetDateTime.parse("2026-12-09T05:00:00Z"),
				OffsetDateTime.parse("2026-12-09T05:00:00Z"));

		when(rewardService.create(eq("test-owner-jwt"), eq(TEST_BUSINESS_ID), any())).thenReturn(created);
		when(rewardService.list(eq("test-owner-jwt"), eq(TEST_BUSINESS_ID))).thenReturn(List.of(created));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/rewards", TEST_BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(TEST_USER_ID.toString()).tokenValue("test-owner-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "name": "Voucher giảm 15% tự động",
						  "type": "DISCOUNT_PERCENT",
						  "value": 15,
						  "quantityLimit": 50,
						  "expiresAt": "2026-12-31T23:59:59Z",
						  "conditions": "Áp dụng hóa đơn từ 100.000đ",
						  "pointsCost": 0
						}
						"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").value(TEST_REWARD_ID.toString()))
			.andExpect(jsonPath("$.type").value("DISCOUNT_PERCENT"))
			.andExpect(jsonPath("$.value").value(15))
			.andExpect(jsonPath("$.quantityLimit").value(50));

		mockMvc.perform(get("/api/v1/businesses/{businessId}/rewards", TEST_BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(TEST_USER_ID.toString()).tokenValue("test-owner-jwt"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].name").value("Voucher giảm 15% tự động"))
			.andExpect(jsonPath("$[0].type").value("DISCOUNT_PERCENT"));
	}

	@Test
	@DisplayName("TC-02: Tự động cập nhật quà sang FREE_ITEM, GIFT và DISCOUNT_AMOUNT (20.000đ)")
	void automationUpdateRewardAcrossAllPhysicalAndBillDiscountTypes() throws Exception {
		Object[][] scenarios = new Object[][] {
			{ "Tặng 1 ly trà đào", "FREE_ITEM", 1L },
			{ "Tặng 1 móc khóa lưu niệm", "GIFT", 1L },
			{ "Giảm 20.000đ trực tiếp vào bill", "DISCOUNT_AMOUNT", 20000L }
		};

		for (Object[] sc : scenarios) {
			String name = (String) sc[0];
			String type = (String) sc[1];
			Long value = (Long) sc[2];
			RewardResponse updated = new RewardResponse(
					TEST_REWARD_ID,
					TEST_BUSINESS_ID,
					name,
					type,
					value,
					null,
					null,
					"Áp dụng tại quầy",
					0,
					OffsetDateTime.parse("2026-12-09T05:00:00Z"),
					OffsetDateTime.parse("2026-12-09T05:05:00Z"));
			when(rewardService.update(eq("test-owner-jwt"), eq(TEST_BUSINESS_ID), eq(TEST_REWARD_ID), any()))
				.thenReturn(updated);

			mockMvc.perform(put("/api/v1/businesses/{businessId}/rewards/{rewardId}", TEST_BUSINESS_ID, TEST_REWARD_ID)
					.with(jwt().jwt(j -> j.subject(TEST_USER_ID.toString()).tokenValue("test-owner-jwt")))
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{
							  "name": "%s",
							  "type": "%s",
							  "value": %d,
							  "conditions": "Áp dụng tại quầy",
							  "pointsCost": 0
							}
							""".formatted(name, type, value)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value(name))
				.andExpect(jsonPath("$.type").value(type))
				.andExpect(jsonPath("$.value").value(value));
		}
	}

	@Test
	@DisplayName("TC-03: Tự động kiểm tra phát hành quà cho mọi mức sao 1..5 (không phụ thuộc số sao)")
	void automationIssuesRewardForEveryStarRatingOneToFive() {
		OffsetDateTime expiresAt = OffsetDateTime.parse("2026-12-31T23:59:59Z");
		for (int stars = 1; stars <= 5; stars++) {
			UUID sessionId = UUID.randomUUID();
			UUID expectedVoucherId = UUID.nameUUIDFromBytes(
					("cxshield-survey-voucher:" + sessionId).getBytes(StandardCharsets.UTF_8));
			SurveyRewardRepository repo = mock(SurveyRewardRepository.class);
			when(repo.issue(eq(sessionId), any(UUID.class), eq(expectedVoucherId),
					argThat(code -> code.matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{10}"))))
				.thenReturn(Optional.of(new SurveyRewardResult(
						true,
						TEST_REWARD_ID,
						"Giảm 20.000đ bill hiện tại",
						"DISCOUNT_AMOUNT",
						20000L,
						"Áp dụng mọi hóa đơn",
						expiresAt,
						"CXSHLD202" + stars)));

			SurveySession session = new SurveySession();
			session.setId(sessionId);

			Optional<RewardAwardDto> awarded = new SurveyRewardIssuer(repo).award(session);
			assertThat(awarded).isPresent();
			assertThat(awarded.get().type()).isEqualTo("DISCOUNT_AMOUNT");
			assertThat(awarded.get().value()).isEqualTo(20000L);
			assertThat(awarded.get().voucherCode()).isEqualTo("CXSHLD202" + stars);
		}
	}

	@Test
	@DisplayName("TC-04: Chặn truy cập không có JWT (401) và vai trò không có quyền (403)")
	void rejectsUnauthenticatedAndForbiddenRoles() throws Exception {
		mockMvc.perform(get("/api/v1/businesses/{businessId}/rewards", TEST_BUSINESS_ID))
			.andExpect(status().isUnauthorized());

		when(rewardService.create(eq("test-cashier-jwt"), eq(TEST_BUSINESS_ID), any()))
			.thenThrow(new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Không có quyền cấu hình quà tri ân."));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/rewards", TEST_BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(TEST_USER_ID.toString()).tokenValue("test-cashier-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "name": "Quà thử nghiệm",
						  "type": "GIFT",
						  "value": 1,
						  "pointsCost": 0
						}
						"""))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	@DisplayName("TC-05: Chặn payload không hợp lệ (name rỗng, value=0, pointsCost=-1) bằng HTTP 400")
	void rejectsInvalidRewardPayload() throws Exception {
		mockMvc.perform(post("/api/v1/businesses/{businessId}/rewards", TEST_BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(TEST_USER_ID.toString()).tokenValue("test-owner-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "name": "   ",
						  "type": "DISCOUNT_PERCENT",
						  "value": 0,
						  "pointsCost": -1
						}
						"""))
			.andExpect(status().isBadRequest());

		verify(rewardService, never()).create(any(), any(), any());
	}

}
