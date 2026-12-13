package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@Service
public class VoucherRedemptionService {

	private final Db db;

	public VoucherRedemptionService(Db db) {
		this.db = db;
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

		RedemptionResult result = db.value(db.user(token), RedemptionResult.class, """
				select to_json(redeem_voucher(p_business_id => ?, p_branch_id => ?, p_voucher_code => ?::text,
				                              p_table_gift => ?, p_method => ?::text))::text
				""", businessId, request.branchId(), request.voucherCode().trim(), request.method() == RedeemMethod.POS,
				request.method().name());
		if (result == null) {
			throw ApiException.badRequest("REDEEM_FAILED", "Không nhận được kết quả đổi voucher");
		}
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
