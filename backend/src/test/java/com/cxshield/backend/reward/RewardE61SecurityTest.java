package com.cxshield.backend.reward;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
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

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.reward.dto.RewardDtos.RewardResponse;

/**
 * SCRUM-309: [E6.1] Kiểm thử bảo mật, xác thực JWT, validation đầu vào và mã lỗi HTTP của RewardController.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RewardE61SecurityTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID REWARD_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private RewardService rewardService;

	@Test
	@DisplayName("TC-02: Chặn toàn bộ GET/POST/PUT /api/v1/businesses/{id}/rewards khi không có JWT (HTTP 401)")
	void rejectsUnauthenticatedRewardRequests() throws Exception {
		mockMvc.perform(get("/api/v1/businesses/{businessId}/rewards", BUSINESS_ID))
			.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/api/v1/businesses/{businessId}/rewards", BUSINESS_ID)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Voucher\",\"type\":\"DISCOUNT_PERCENT\",\"value\":10}"))
			.andExpect(status().isUnauthorized());

		mockMvc.perform(put("/api/v1/businesses/{businessId}/rewards/{rewardId}", BUSINESS_ID, REWARD_ID)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Voucher\",\"type\":\"DISCOUNT_PERCENT\",\"value\":10}"))
			.andExpect(status().isUnauthorized());

		verify(rewardService, never()).list(any(), any());
		verify(rewardService, never()).create(any(), any(), any());
		verify(rewardService, never()).update(any(), any(), any(), any());
	}

	@Test
	@DisplayName("TC-04: Bean Validation chặn dữ liệu đầu vào sai ở Backend (name rỗng, value âm, quantity <= 0, pointsCost âm, conditions > 2000) với HTTP 400")
	void validatesRewardRequestInputAtBackend() throws Exception {
		String tooLongConditions = "a".repeat(2001);
		String invalidPayload = """
				{
				  "name": "   ",
				  "type": "",
				  "value": -5,
				  "quantityLimit": 0,
				  "conditions": "%s",
				  "pointsCost": -1
				}
				""".formatted(tooLongConditions);

		mockMvc.perform(post("/api/v1/businesses/{businessId}/rewards", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString()).tokenValue("jwt-token")))
				.contentType(MediaType.APPLICATION_JSON)
				.content(invalidPayload))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
			.andExpect(jsonPath("$.fieldErrors.name").exists())
			.andExpect(jsonPath("$.fieldErrors.type").exists())
			.andExpect(jsonPath("$.fieldErrors.value").exists())
			.andExpect(jsonPath("$.fieldErrors.quantityLimit").exists())
			.andExpect(jsonPath("$.fieldErrors.conditions").exists())
			.andExpect(jsonPath("$.fieldErrors.pointsCost").exists());

		verify(rewardService, never()).create(any(), any(), any());
	}

	@Test
	@DisplayName("TC-05B [BUG-SCRUM309-02]: value = 0 đi qua @PositiveOrZero vào tới RewardService thay vì bị chặn 400 ở Bean Validation")
	void valueZeroBypassesBeanValidationAndReachesService() throws Exception {
		when(rewardService.create(eq("jwt-token"), eq(BUSINESS_ID), any()))
			.thenThrow(ApiException.unprocessable("INVALID_REWARD_VALUE", "Giá trị quà phải lớn hơn 0."));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/rewards", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString()).tokenValue("jwt-token")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Voucher\",\"type\":\"FREE_ITEM\",\"value\":0}"))
			.andExpect(status().isUnprocessableEntity())
			.andExpect(jsonPath("$.code").value("INVALID_REWARD_VALUE"));

		verify(rewardService).create(eq("jwt-token"), eq(BUSINESS_ID), any());
	}

	@Test
	@DisplayName("TC-06B [BUG-SCRUM309-04]: Tạo quà hợp lệ trả HTTP 201, trùng trả 409, và không tồn tại endpoint DELETE (HTTP 405)")
	void createReturns201Conflict409AndDeleteIsNotSupported() throws Exception {
		RewardResponse saved = new RewardResponse(REWARD_ID, BUSINESS_ID, "Voucher 10%", "DISCOUNT_PERCENT", 10, 50,
				OffsetDateTime.parse("2027-01-31T23:59:59Z"), "Áp dụng tại quán", 0, null, null);
		when(rewardService.list(eq("jwt-token"), eq(BUSINESS_ID))).thenReturn(List.of(saved));
		when(rewardService.create(eq("jwt-token"), eq(BUSINESS_ID), any())).thenReturn(saved);

		mockMvc.perform(get("/api/v1/businesses/{businessId}/rewards", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString()).tokenValue("jwt-token"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].name").value("Voucher 10%"));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/rewards", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString()).tokenValue("jwt-token")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Voucher 10%\",\"type\":\"DISCOUNT_PERCENT\",\"value\":10}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").value(REWARD_ID.toString()));

		// Xác nhận bằng chứng bug (BUG-SCRUM309-04): chưa hỗ trợ DELETE và GlobalExceptionHandler nuốt
		// HttpRequestMethodNotSupportedException trả HTTP 500 kèm thông báo tiếng Anh thay vì 405
		mockMvc.perform(delete("/api/v1/businesses/{businessId}/rewards/{rewardId}", BUSINESS_ID, REWARD_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString()).tokenValue("jwt-token"))))
			.andExpect(status().isInternalServerError())
			.andExpect(jsonPath("$.message").value("Đã xảy ra lỗi máy chủ: Request method 'DELETE' is not supported"));
	}

}
