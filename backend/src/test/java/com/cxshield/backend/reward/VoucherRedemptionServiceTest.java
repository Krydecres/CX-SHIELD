package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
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
import com.cxshield.backend.db.Db;

class VoucherRedemptionServiceTest {

	private static final String TOKEN = "token";
	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID BRANCH_ID = UUID.randomUUID();
	private static final UUID REDEMPTION_ID = UUID.randomUUID();
	private static final OffsetDateTime REDEEMED_AT = OffsetDateTime.parse("2026-12-06T10:00:00Z");

	private static final Db.Session USER = new Db.Session("authenticated", "{}");

	private Db db;
	private VoucherRedemptionService service;

	@BeforeEach
	void setUp() {
		db = mock(Db.class);
		when(db.user(TOKEN)).thenReturn(USER);
		service = new VoucherRedemptionService(db);
	}

	@Test
	void redeemsVoucherAndSendsNormalizedRequestToDatabase() {
		when(db.value(eq(USER), eq(RedemptionResult.class), anyString(), any(), any(), any(), any(), any()))
			.thenReturn(new RedemptionResult(REDEMPTION_ID, "MANUAL_CODE", "CX-ABC123", "Voucher", "DISCOUNT_PERCENT",
					20L, REDEEMED_AT, null, null));

		RedemptionResponse response = service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "  cx-abc123  ", RedeemMethod.MANUAL_CODE));

		assertThat(response.method()).isEqualTo("MANUAL_CODE");
		assertThat(response.voucherCode()).isEqualTo("CX-ABC123");
		assertThat(response.rewardName()).isEqualTo("Voucher");
		assertThat(response.redeemedAt()).isEqualTo(REDEEMED_AT);

		verify(db).value(eq(USER), eq(RedemptionResult.class), contains("redeem_voucher("), eq(BUSINESS_ID), eq(BRANCH_ID), eq("cx-abc123"), eq(false), eq("MANUAL_CODE"));
	}

	@Test
	void recordsGiftAtTableAsPosAndStillRequiresVoucherCode() {
		when(db.value(eq(USER), eq(RedemptionResult.class), anyString(), any(), any(), any(), any(), any()))
			.thenReturn(new RedemptionResult(REDEMPTION_ID, "POS", "CX-ABC123", "Voucher", "GIFT", 1L,
					REDEEMED_AT, null, null));

		RedemptionResponse response = service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "CX-ABC123", RedeemMethod.POS));

		assertThat(response.method()).isEqualTo("POS");
		assertThat(response.voucherCode()).isEqualTo("CX-ABC123");

		verify(db).value(eq(USER), eq(RedemptionResult.class), contains("redeem_voucher("), any(), any(), any(), eq(true), eq("POS"));
	}

	@Test
	void sendsQrScanMethodWithoutSettingTableGiftFlag() {
		when(db.value(eq(USER), eq(RedemptionResult.class), anyString(), any(), any(), any(), any(), any()))
			.thenReturn(new RedemptionResult(REDEMPTION_ID, "QR_SCAN", "CX-ABC123", "Voucher", "FREE_ITEM", 1L,
					REDEEMED_AT, null, null));

		service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "CX-ABC123", RedeemMethod.QR_SCAN));

		verify(db).value(eq(USER), eq(RedemptionResult.class), contains("redeem_voucher("), any(), any(), any(), eq(false), eq("QR_SCAN"));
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
		when(db.value(eq(USER), eq(RedemptionResult.class), anyString(), any(), any(), any(), any(), any()))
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
	void reportsExpiredVoucherAsBadRequest() {
		// SCRUM-612: VOUCHER_EXPIRED map 400 theo mã chuẩn mới (trước đây 409).
		when(db.value(eq(USER), eq(RedemptionResult.class), anyString(), any(), any(), any(), any(), any()))
			.thenReturn(new RedemptionResult(false, null, null, null, null, null, null, null, "VOUCHER_EXPIRED",
					"Voucher đã hết hạn sử dụng."));

		assertThatThrownBy(() -> service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "CX-ABC123", RedeemMethod.MANUAL_CODE)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("VOUCHER_EXPIRED");
				assertThat(ex.getStatus().value()).isEqualTo(400);
			});
	}

	@Test
	void reportsNonExistentVoucherAsNotFound() {
		// SCRUM-612: RPC trả ok=false + VOUCHER_NOT_FOUND → 404 sạch, không 502.
		when(db.value(eq(USER), eq(RedemptionResult.class), anyString(), any(), any(), any(), any(), any()))
			.thenReturn(new RedemptionResult(false, null, null, null, null, null, null, null, "VOUCHER_NOT_FOUND",
					"Không tìm thấy voucher thuộc cơ sở này."));

		assertThatThrownBy(() -> service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "NOPE-404", RedeemMethod.MANUAL_CODE)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("VOUCHER_NOT_FOUND");
				assertThat(ex.getStatus().value()).isEqualTo(404);
			});
	}

	@Test
	void reportsAlreadyUsedVoucherAsConflict() {
		// SCRUM-612: VOUCHER_ALREADY_USED → 409.
		when(db.value(eq(USER), eq(RedemptionResult.class), anyString(), any(), any(), any(), any(), any()))
			.thenReturn(new RedemptionResult(false, null, null, null, null, null, null, null, "VOUCHER_ALREADY_USED",
					"Voucher này đã được đổi trước đó."));

		assertThatThrownBy(() -> service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "CX-USED1", RedeemMethod.MANUAL_CODE)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("VOUCHER_ALREADY_USED");
				assertThat(ex.getStatus().value()).isEqualTo(409);
			});
	}

	@Test
	void mapsLegacyP0001NotFoundInsteadOfUpstreamError() {
		// SCRUM-612 fallback: DB cũ RAISE P0001 vẫn map sang 404 VOUCHER_NOT_FOUND.
		when(db.value(eq(USER), eq(RedemptionResult.class), anyString(), any(), any(), any(), any(), any()))
			.thenThrow(new com.cxshield.backend.db.DatabaseException(400, "P0001",
					"Không tìm thấy voucher thuộc cơ sở này."));

		assertThatThrownBy(() -> service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "NOPE-404", RedeemMethod.MANUAL_CODE)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("VOUCHER_NOT_FOUND");
				assertThat(ex.getStatus().value()).isEqualTo(404);
			});
	}

	@Test
	void mapsLegacyP0001AlreadyUsedInsteadOfUpstreamError() {
		when(db.value(eq(USER), eq(RedemptionResult.class), anyString(), any(), any(), any(), any(), any()))
			.thenThrow(new com.cxshield.backend.db.DatabaseException(400, "P0001",
					"Voucher này đã được đổi trước đó."));

		assertThatThrownBy(() -> service.redeem(TOKEN, BUSINESS_ID,
				new RedemptionRequest(BRANCH_ID, "CX-USED1", RedeemMethod.POS)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getCode()).isEqualTo("VOUCHER_ALREADY_USED");
				assertThat(ex.getStatus().value()).isEqualTo(409);
			});
	}

}
