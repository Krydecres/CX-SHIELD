package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.reward.VoucherRedemptionService.RedemptionResponse;

/**
 * SCRUM-316: [E6.3] Kiểm thử tự động (qa-auto) luồng chính M2-08 Màn thu ngân đổi quà (Backend).
 * Story cha: SCRUM-139 | Task code: SCRUM-260.
 */
@SpringBootTest
@AutoConfigureMockMvc
class VoucherRedemptionE63AutomationTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID BRANCH_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
	private static final UUID REDEMPTION_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private VoucherRedemptionService service;

	@Test
	@DisplayName("TC-01: Smoke đổi voucher bằng MANUAL_CODE hoàn tất trong ngưỡng SLA < 3 giây")
	void smokeManualCodeRedemptionWithinThreeSeconds() throws Exception {
		when(service.redeem(eq("test-cashier-jwt"), eq(USER_ID), eq(BUSINESS_ID), any()))
			.thenReturn(new RedemptionResponse(REDEMPTION_ID, "MANUAL_CODE", "CXAUTO2026", "Tặng 1 ly trà đào",
					"FREE_ITEM", 1L, OffsetDateTime.parse("2026-12-09T06:00:00Z")));

		long startMs = System.currentTimeMillis();
		mockMvc.perform(post("/api/v1/businesses/{businessId}/voucher-redemptions", BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-cashier-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "branchId": "%s",
						  "voucherCode": "CXAUTO2026",
						  "method": "MANUAL_CODE"
						}
						""".formatted(BRANCH_ID)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.method").value("MANUAL_CODE"))
			.andExpect(jsonPath("$.voucherCode").value("CXAUTO2026"))
			.andExpect(jsonPath("$.rewardName").value("Tặng 1 ly trà đào"));
		long elapsedMs = System.currentTimeMillis() - startMs;
		assertThat(elapsedMs).isLessThan(3000L);
	}

	@Test
	@DisplayName("TC-02: Automation ghi nhận Đã gửi quà tại bàn (POS) và quét mã QR (QR_SCAN)")
	void automationPosAndQrScanRedemptionFlows() throws Exception {
		when(service.redeem(eq("test-cashier-jwt"), eq(USER_ID), eq(BUSINESS_ID), any()))
			.thenReturn(new RedemptionResponse(REDEMPTION_ID, "POS", "CXPOS99999", "Giảm 20.000đ",
					"DISCOUNT_AMOUNT", 20000L, OffsetDateTime.parse("2026-12-09T06:01:00Z")))
			.thenReturn(new RedemptionResponse(REDEMPTION_ID, "QR_SCAN", "CXQR888888", "Voucher 15%",
					"DISCOUNT_PERCENT", 15L, OffsetDateTime.parse("2026-12-09T06:02:00Z")));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/voucher-redemptions", BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-cashier-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "branchId": "%s",
						  "voucherCode": "CXPOS99999",
						  "method": "POS"
						}
						""".formatted(BRANCH_ID)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.method").value("POS"))
			.andExpect(jsonPath("$.voucherCode").value("CXPOS99999"));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/voucher-redemptions", BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-cashier-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "branchId": "%s",
						  "voucherCode": "CXQR888888",
						  "method": "QR_SCAN"
						}
						""".formatted(BRANCH_ID)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.method").value("QR_SCAN"))
			.andExpect(jsonPath("$.voucherCode").value("CXQR888888"));
	}

	@Test
	@DisplayName("TC-03: Automation kiểm tra chống đổi trùng (409), hết hạn (409) và không tồn tại (404)")
	void automationRejectsDuplicateExpiredAndNotFoundVouchers() throws Exception {
		when(service.redeem(eq("test-cashier-jwt"), eq(USER_ID), eq(BUSINESS_ID), any()))
			.thenThrow(ApiException.conflict("VOUCHER_ALREADY_REDEEMED", "Voucher này đã được đổi trước đó."))
			.thenThrow(ApiException.conflict("VOUCHER_EXPIRED", "Voucher đã hết hạn sử dụng."))
			.thenThrow(ApiException.notFound("VOUCHER_NOT_FOUND", "Không tìm thấy voucher thuộc cơ sở này."));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/voucher-redemptions", BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-cashier-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"branchId":"%s","voucherCode":"CXUSED1","method":"MANUAL_CODE"}
						""".formatted(BRANCH_ID)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("VOUCHER_ALREADY_REDEEMED"));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/voucher-redemptions", BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-cashier-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"branchId":"%s","voucherCode":"CXEXP1","method":"MANUAL_CODE"}
						""".formatted(BRANCH_ID)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("VOUCHER_EXPIRED"));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/voucher-redemptions", BUSINESS_ID)
				.with(jwt().jwt(j -> j.subject(USER_ID.toString()).tokenValue("test-cashier-jwt")))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"branchId":"%s","voucherCode":"CXNOPE1","method":"MANUAL_CODE"}
						""".formatted(BRANCH_ID)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("VOUCHER_NOT_FOUND"));
	}

}
