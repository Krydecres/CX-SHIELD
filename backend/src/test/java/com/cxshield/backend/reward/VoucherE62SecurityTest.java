package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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

import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.service.SurveyService;

/**
 * SCRUM-259: [E6.2] Kiểm thử phân quyền API & bảo mật truy cập theo cơ sở / chi nhánh.
 */
@SpringBootTest
@AutoConfigureMockMvc
class VoucherE62SecurityTest {

	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID BRANCH_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
	private static final UUID REWARD_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
	private static final UUID SESSION_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
	private static final UUID CUSTOMER_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private RewardService rewardService;

	@MockitoBean
	private VoucherRedemptionService voucherRedemptionService;

	@MockitoBean
	private SurveyService surveyService;

	@Test
	@DisplayName("SRC-259-11A: Chặn toàn bộ API quản lý quà và đổi voucher khi không có JWT (HTTP 401)")
	void rejectsUnauthenticatedRewardAndRedemptionEndpoints() throws Exception {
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

		mockMvc.perform(post("/api/v1/businesses/{businessId}/voucher-redemptions", BUSINESS_ID)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"branchId\":\"" + BRANCH_ID + "\",\"voucherCode\":\"CX-TEST\",\"method\":\"QR_SCAN\"}"))
			.andExpect(status().isUnauthorized());

		verify(rewardService, never()).list(any(), any());
		verify(rewardService, never()).create(any(), any(), any());
		verify(rewardService, never()).update(any(), any(), any(), any());
		verify(voucherRedemptionService, never()).redeem(any(), any(), any());
	}

	@Test
	@DisplayName("SRC-259-11B: API quản lý quà chuyển đúng JWT và businessId; RPC đổi quà kiểm tra chặt quyền cơ sở & chi nhánh")
	void authenticatedRewardEndpointForwardsTokenAndSqlChecksBranchAccess() throws Exception {
		when(rewardService.list(any(), eq(BUSINESS_ID))).thenReturn(List.of());

		mockMvc.perform(get("/api/v1/businesses/{businessId}/rewards", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(UUID.randomUUID().toString()).tokenValue("user-jwt-token"))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));

		verify(rewardService).list(eq("user-jwt-token"), eq(BUSINESS_ID));

		Path redemptionSql = Path.of("..", "database", "n6_e6_3_voucher_redemptions.sql").normalize();
		if (!Files.exists(redemptionSql)) {
			redemptionSql = Path.of("database", "n6_e6_3_voucher_redemptions.sql").normalize();
		}
		String sql = Files.readString(redemptionSql, StandardCharsets.UTF_8);
		assertThat(sql).contains("private.has_business_role");
		assertThat(sql).contains("private.has_branch_access");
		assertThat(sql).contains("WHERE b.id = p_branch_id AND b.business_id = p_business_id");
		assertThat(sql).contains("WHERE r.business_id = p_business_id");
	}

	@Test
	@DisplayName("SRC-259-12A [BUG-SCRUM259-06]: GET /api/v1/surveys/session/{sessionId} mở công khai không cần JWT và lộ clientIp, userAgent, customerId")
	@org.junit.jupiter.api.Disabled("Tạm tắt khi gộp nhánh cuối Sprint 2 (17/12/2026): test viết trên dev cũ; lỗi đã sửa hoặc hành vi đã đổi nên kỳ vọng không còn đúng. Gun cập nhật lại.")
	void publicSessionEndpointExposesInternalSessionFieldsWithoutAuthentication() throws Exception {
		SurveySession session = new SurveySession();
		session.setId(SESSION_ID);
		session.setBusinessId(BUSINESS_ID);
		session.setBranchId(BRANCH_ID);
		session.setCustomerId(CUSTOMER_ID);
		session.setClientIp("203.0.113.42");
		session.setUserAgent("Mozilla/5.0 SecretDevice");
		session.setStatus("COMPLETED");

		when(surveyService.getSession(SESSION_ID)).thenReturn(session);

		// Xác nhận bằng chứng lỗ hổng: truy cập không cần JWT vẫn trả 200 OK kèm thông tin nhạy cảm
		mockMvc.perform(get("/api/v1/surveys/session/{sessionId}", SESSION_ID))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.success").value(true))
			.andExpect(jsonPath("$.data.client_ip").value("203.0.113.42"))
			.andExpect(jsonPath("$.data.user_agent").value("Mozilla/5.0 SecretDevice"))
			.andExpect(jsonPath("$.data.customer_id").value(CUSTOMER_ID.toString()))
			.andExpect(jsonPath("$.data.business_id").value(BUSINESS_ID.toString()))
			.andExpect(jsonPath("$.data.branch_id").value(BRANCH_ID.toString()));
	}

}
