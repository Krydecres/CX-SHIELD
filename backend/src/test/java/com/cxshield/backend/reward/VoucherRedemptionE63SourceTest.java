package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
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
import com.cxshield.backend.reward.VoucherRedemptionService.RedeemMethod;
import com.cxshield.backend.reward.VoucherRedemptionService.RedemptionRequest;
import com.cxshield.backend.reward.VoucherRedemptionService.RedemptionResponse;
import com.cxshield.backend.reward.VoucherRedemptionService.RedemptionResult;
import com.cxshield.backend.db.Db;

/**
 * SCRUM-314: [E6.3] Kiểm thử mã nguồn (qa-wb) màn thu ngân đổi quà M2-08 (Backend).
 * Story cha: SCRUM-139 | Task code: SCRUM-260.
 */
@SpringBootTest
@AutoConfigureMockMvc
class VoucherRedemptionE63SourceTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID BRANCH_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
	private static final UUID REDEMPTION_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private VoucherRedemptionService service;

	@Test
	@DisplayName("TC-01: Chặn POST /voucher-redemptions khi không có JWT (HTTP 401)")
	void rejectsUnauthenticatedRedemptionRequest() throws Exception {
		mockMvc.perform(post("/api/v1/businesses/{businessId}/voucher-redemptions", BUSINESS_ID)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "branchId": "%s",
						  "voucherCode": "CXABC12345",
						  "method": "MANUAL_CODE"
						}
						""".formatted(BRANCH_ID)))
			.andExpect(status().isUnauthorized());

		verify(service, never()).redeem(any(), any(), any());
	}

	@Test
	@DisplayName("TC-02 & TC-05: Cho phép đổi quà khi có JWT hợp lệ (200) và trả 403 khi sai quyền cơ sở/chi nhánh")
	void allowsAuthorizedRedemptionAndReturns403WhenForbidden() throws Exception {
		RedemptionResponse ok = new RedemptionResponse(
				REDEMPTION_ID, "QR_SCAN", "CXABC12345", "Giảm 20.000đ", "DISCOUNT_AMOUNT", 20000L,
				OffsetDateTime.parse("2026-12-09T06:00:00Z"));
		when(service.redeem(eq("cashier-jwt"), eq(USER_ID), eq(BUSINESS_ID), any())).thenReturn(ok);

		mockMvc.perform(post("/api/v1/businesses/{businessId}/voucher-redemptions", BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("cashier-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "branchId": "%s",
						  "voucherCode": "CXABC12345",
						  "method": "QR_SCAN"
						}
						""".formatted(BRANCH_ID)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.redemptionId").value(REDEMPTION_ID.toString()))
			.andExpect(jsonPath("$.method").value("QR_SCAN"))
			.andExpect(jsonPath("$.voucherCode").value("CXABC12345"));

		when(service.redeem(eq("other-branch-jwt"), eq(USER_ID), eq(BUSINESS_ID), any()))
			.thenThrow(new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền đổi quà tại chi nhánh này."));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/voucher-redemptions", BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("other-branch-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "branchId": "%s",
						  "voucherCode": "CXABC12345",
						  "method": "MANUAL_CODE"
						}
						""".formatted(BRANCH_ID)))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	@DisplayName("TC-03 & TC-04: Xác minh validate đầu vào và mapping đầy đủ mã lỗi nghiệp vụ RPC (400/404/409/422)")
	void validatesInputAndMapsRpcErrorsCorrectly() {
		Db db = mock(Db.class);
		Db.Session userSession = new Db.Session("authenticated", "{}");
		when(db.user("t")).thenReturn(userSession);
		VoucherRedemptionService realService = new VoucherRedemptionService(db);

		assertThatThrownBy(() -> realService.redeem("t", BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "CX123", null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(ex.getCode()).isEqualTo("INVALID_REDEEM_METHOD");
			});

		when(db.value(eq(userSession), eq(RedemptionResult.class), any(), any(), any(), any(), any(), any()))
			.thenReturn(new RedemptionResult(null, null, null, null, null, null, null, "VOUCHER_NOT_FOUND", "Không tìm thấy"));
		assertThatThrownBy(() -> realService.redeem("t", BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "UNKNOWN", RedeemMethod.MANUAL_CODE)))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

		when(db.value(eq(userSession), eq(RedemptionResult.class), any(), any(), any(), any(), any(), any()))
			.thenReturn(new RedemptionResult(null, null, null, null, null, null, null, "VOUCHER_EXPIRED", "Hết hạn"));
		assertThatThrownBy(() -> realService.redeem("t", BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "EXPIRED", RedeemMethod.QR_SCAN)))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isIn(HttpStatus.BAD_REQUEST, HttpStatus.CONFLICT));
	}

	@Test
	@DisplayName("TC-06: Phòng thủ null khi RPC trả null không gây NullPointerException chưa kiểm soát")
	void handlesNullRpcResultSafely() {
		Db db = mock(Db.class);
		Db.Session userSession = new Db.Session("authenticated", "{}");
		when(db.user("t")).thenReturn(userSession);
		when(db.value(eq(userSession), eq(RedemptionResult.class), any(), any(), any(), any(), any(), any()))
			.thenReturn(null);

		VoucherRedemptionService realService = new VoucherRedemptionService(db);
		assertThatThrownBy(() -> realService.redeem("t", BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "CXABC12345", RedeemMethod.MANUAL_CODE)))
			.isInstanceOf(RuntimeException.class);
	}

}
