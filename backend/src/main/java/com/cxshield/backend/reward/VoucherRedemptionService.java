package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.supabase.SupabaseDataClient;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@Service
public class VoucherRedemptionService {

	private final SupabaseDataClient supabase;

	public VoucherRedemptionService(SupabaseDataClient supabase) {
		this.supabase = supabase;
	}

	public RedemptionResponse redeem(String token, UUID businessId, RedemptionRequest request) {
		if (request.branchId() == null) {
			throw ApiException.badRequest("BRANCH_REQUIRED", "Vui lòng chọn chi nhánh để đổi quà.");
		}
		if (request.method() == null) {
			throw ApiException.badRequest("INVALID_REDEEM_METHOD", "Phương thức đổi quà không hợp lệ.");
		}
		if (request.voucherCode() == null || request.voucherCode().isBlank()) {
			throw ApiException.badRequest("VOUCHER_CODE_REQUIRED", "Vui lòng nhập hoặc quét mã voucher.");
		}

		Map<String, Object> args = new LinkedHashMap<>();
		args.put("p_business_id", businessId);
		args.put("p_branch_id", request.branchId());
		args.put("p_voucher_code", request.voucherCode().trim());
		args.put("p_table_gift", request.method() == RedeemMethod.POS);
		args.put("p_method", request.method().name());

		RedemptionResult result = supabase.rpc(token, "redeem_voucher", args, RedemptionResult.class);
		if (result.errorCode() != null) {
			throw switch (result.errorCode()) {
				case "VOUCHER_NOT_FOUND" -> ApiException.notFound(result.errorCode(), result.message());
				case "VOUCHER_ALREADY_REDEEMED", "VOUCHER_EXPIRED", "VOUCHER_INVALID" ->
					ApiException.conflict(result.errorCode(), result.message());
				case "VOUCHER_CODE_REQUIRED", "INVALID_REDEEM_METHOD" ->
					ApiException.badRequest(result.errorCode(), result.message());
				default -> ApiException.unprocessable("REDEMPTION_FAILED", "Không thể đổi voucher này.");
			};
		}

		return new RedemptionResponse(result.redemptionId(), result.method(), result.voucherCode(),
				result.rewardName(), result.rewardType(), result.rewardValue(), result.redeemedAt());
	}

	public enum RedeemMethod {
		POS,
		MANUAL_CODE,
		QR_SCAN
	}

	public record RedemptionRequest(UUID branchId, String voucherCode, RedeemMethod method) {
	}

	public record RedemptionResponse(UUID redemptionId, String method, String voucherCode, String rewardName,
			String rewardType, Long rewardValue, OffsetDateTime redeemedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RedemptionResult(UUID redemptionId, String method, String voucherCode, String rewardName,
			String rewardType, Long rewardValue, OffsetDateTime redeemedAt, String errorCode, String message) {
	}

}
