package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.reward.VoucherRedemptionService.RedeemMethod;
import com.cxshield.backend.reward.VoucherRedemptionService.RedemptionRequest;
import com.cxshield.backend.reward.VoucherRedemptionService.RedemptionResponse;
import com.cxshield.backend.reward.VoucherRedemptionService.RedemptionResult;
import com.cxshield.backend.supabase.SupabaseDataClient;

class VoucherRedemptionServiceTest {

	private static final String TOKEN = "token";
	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID BRANCH_ID = UUID.randomUUID();
	private static final UUID REDEMPTION_ID = UUID.randomUUID();
	private static final OffsetDateTime REDEEMED_AT = OffsetDateTime.parse("2026-12-06T10:00:00Z");

	private SupabaseDataClient supabase;
	private VoucherRedemptionService service;

	@BeforeEach
	void setUp() {
		supabase = mock(SupabaseDataClient.class);
		service = new VoucherRedemptionService(supabase);
	}

	@Test
	void redeemsVoucherAndSendsNormalizedRequestToDatabase() {
		when(supabase.rpc(eq(TOKEN), eq("redeem_voucher"), anyMap(), eq(RedemptionResult.class)))
			.thenReturn(new RedemptionResult(REDEMPTION_ID, "MANUAL_CODE", "CX-ABC123", "Voucher", "DISCOUNT_PERCENT",
					20L, REDEEMED_AT, null, null));

		RedemptionResponse response = service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "  cx-abc123  ", RedeemMethod.MANUAL_CODE));

		assertThat(response.method()).isEqualTo("MANUAL_CODE");
		assertThat(response.voucherCode()).isEqualTo("CX-ABC123");
		assertThat(response.rewardName()).isEqualTo("Voucher");
		assertThat(response.redeemedAt()).isEqualTo(REDEEMED_AT);

		@SuppressWarnings("unchecked")
		org.mockito.ArgumentCaptor<Map<String, Object>> args = org.mockito.ArgumentCaptor.forClass(Map.class);
		verify(supabase).rpc(eq(TOKEN), eq("redeem_voucher"), args.capture(), eq(RedemptionResult.class));
		assertThat(args.getValue()).containsEntry("p_business_id", BUSINESS_ID)
			.containsEntry("p_branch_id", BRANCH_ID)
			.containsEntry("p_voucher_code", "cx-abc123")
			.containsEntry("p_table_gift", false)
			.containsEntry("p_method", "MANUAL_CODE");
	}

	@Test
	void recordsGiftAtTableAsPosAndStillRequiresVoucherCode() {
		when(supabase.rpc(eq(TOKEN), eq("redeem_voucher"), anyMap(), eq(RedemptionResult.class)))
			.thenReturn(new RedemptionResult(REDEMPTION_ID, "POS", "CX-ABC123", "Voucher", "GIFT", 1L,
					REDEEMED_AT, null, null));

		RedemptionResponse response = service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "CX-ABC123", RedeemMethod.POS));

		assertThat(response.method()).isEqualTo("POS");
		assertThat(response.voucherCode()).isEqualTo("CX-ABC123");

		@SuppressWarnings("unchecked")
		org.mockito.ArgumentCaptor<Map<String, Object>> args = org.mockito.ArgumentCaptor.forClass(Map.class);
		verify(supabase).rpc(eq(TOKEN), eq("redeem_voucher"), args.capture(), eq(RedemptionResult.class));
		assertThat(args.getValue()).containsEntry("p_table_gift", true)
			.containsEntry("p_method", "POS");
	}

	@Test
	void sendsQrScanMethodWithoutSettingTableGiftFlag() {
		when(supabase.rpc(eq(TOKEN), eq("redeem_voucher"), anyMap(), eq(RedemptionResult.class)))
			.thenReturn(new RedemptionResult(REDEMPTION_ID, "QR_SCAN", "CX-ABC123", "Voucher", "FREE_ITEM", 1L,
					REDEEMED_AT, null, null));

		service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "CX-ABC123", RedeemMethod.QR_SCAN));

		@SuppressWarnings("unchecked")
		org.mockito.ArgumentCaptor<Map<String, Object>> args = org.mockito.ArgumentCaptor.forClass(Map.class);
		verify(supabase).rpc(eq(TOKEN), eq("redeem_voucher"), args.capture(), eq(RedemptionResult.class));
		assertThat(args.getValue()).containsEntry("p_table_gift", false)
			.containsEntry("p_method", "QR_SCAN");
	}

	@Test
	void rejectsMissingVoucherCodeBeforeCallingDatabase() {
		assertThatThrownBy(() -> service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "  ", RedeemMethod.POS)))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("VOUCHER_CODE_REQUIRED"));
	}

	@Test
	void rejectsMissingBranchBeforeCallingDatabase() {
		assertThatThrownBy(() -> service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(null, "CX-ABC123", RedeemMethod.MANUAL_CODE)))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("BRANCH_REQUIRED"));
	}

	@Test
	void reportsPreviouslyRedeemedVoucherAsConflict() {
		when(supabase.rpc(eq(TOKEN), eq("redeem_voucher"), anyMap(), eq(RedemptionResult.class)))
			.thenReturn(new RedemptionResult(null, null, null, null, null, null, null, "VOUCHER_ALREADY_REDEEMED",
					"Voucher này đã được đổi trước đó."));

		assertThatThrownBy(() -> service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "CX-ABC123", RedeemMethod.MANUAL_CODE)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("VOUCHER_ALREADY_REDEEMED");
				assertThat(ex.getStatus().value()).isEqualTo(409);
			});
	}

	@Test
	void reportsExpiredVoucherAsConflict() {
		when(supabase.rpc(eq(TOKEN), eq("redeem_voucher"), anyMap(), eq(RedemptionResult.class)))
			.thenReturn(new RedemptionResult(null, null, null, null, null, null, null, "VOUCHER_EXPIRED",
					"Voucher đã hết hạn sử dụng."));

		assertThatThrownBy(() -> service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "CX-ABC123", RedeemMethod.MANUAL_CODE)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("VOUCHER_EXPIRED");
				assertThat(ex.getStatus().value()).isEqualTo(409);
			});
	}

}
