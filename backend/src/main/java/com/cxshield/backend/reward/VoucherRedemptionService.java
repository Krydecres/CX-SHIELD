package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.db.DatabaseException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@Service
public class VoucherRedemptionService {

	private final Db db;
	private final AuditLogService auditLogService;

	public VoucherRedemptionService(Db db) {
		this(db, null);
	}

	@Autowired
	public VoucherRedemptionService(Db db, @Autowired(required = false) AuditLogService auditLogService) {
		this.db = db;
		this.auditLogService = auditLogService;
	}

	public RedemptionResponse redeem(String token, UUID businessId, RedemptionRequest request) {
		return redeem(token, null, businessId, request);
	}

	public RedemptionResponse redeem(String token, UUID actorUserId, UUID businessId, RedemptionRequest request) {
		if (request.branchId() == null) {
			throw ApiException.badRequest("BRANCH_REQUIRED", "Vui lòng chọn chi nhánh để đổi quà.");
		}
		if (request.method() == null) {
			throw ApiException.badRequest("INVALID_REDEEM_METHOD", "Phương thức đổi quà không hợp lệ.");
		}
		if (request.voucherCode() == null || request.voucherCode().isBlank()) {
			throw ApiException.badRequest("VOUCHER_CODE_REQUIRED", "Vui lòng nhập hoặc quét mã voucher.");
		}

		RedemptionResult result;
		try {
			result = db.value(db.user(token), RedemptionResult.class, """
					select to_json(redeem_voucher(p_business_id => ?, p_branch_id => ?, p_voucher_code => ?::text,
					                              p_table_gift => ?, p_method => ?::text))::text
					""", businessId, request.branchId(), request.voucherCode().trim(), request.method() == RedeemMethod.POS,
					request.method().name());
		}
		catch (DatabaseException ex) {
			// SCRUM-612: DB cũ còn RAISE P0001 cho lỗi nghiệp vụ — map sang ApiException sạch
			// thay vì để lỗi thượng nguồn (502) nổi lên client.
			if ("P0001".equals(ex.getCode())) {
				throw mapLegacyRaise(ex.getMessage());
			}
			throw ex;
		}
		if (result == null) {
			throw ApiException.badRequest("REDEEM_FAILED", "Không nhận được kết quả đổi voucher");
		}
		// SCRUM-612: RPC mới trả ok=false kèm errorCode; bản cũ chỉ có errorCode.
		if (Boolean.FALSE.equals(result.ok()) || result.errorCode() != null) {
			throw mapErrorCode(result.errorCode(), result.message());
		}

		RedemptionResponse response = new RedemptionResponse(result.redemptionId(), result.method(),
				result.voucherCode(), result.rewardName(), result.rewardType(), result.rewardValue(),
				result.redeemedAt());
		if (auditLogService != null && actorUserId != null) {
			auditLogService.recordForUser(token, businessId, actorUserId, "APPROVE", "VOUCHER_REDEMPTION",
					result.redemptionId() != null ? result.redemptionId().toString() : result.voucherCode(),
					request.branchId(),
					Map.of("voucherCode", request.voucherCode().trim(), "status", "ACTIVE"),
					Map.of("voucherCode", response.voucherCode() != null ? response.voucherCode() : "",
							"status", "REDEEMED", "method", response.method() != null ? response.method() : ""),
					"Đổi voucher cho khách tại quầy");
		}
		return response;
	}

	/** SCRUM-612: ánh xạ errorCode của RPC sang HTTP sạch — 404 không tìm thấy, 409 đã dùng, 400 còn lại. */
	static ApiException mapErrorCode(String errorCode, String message) {
		String code = errorCode == null || errorCode.isBlank() ? "INVALID_INPUT" : errorCode;
		String text = message == null || message.isBlank() ? "Không thể đổi voucher này." : message;
		return switch (code) {
			case "VOUCHER_NOT_FOUND", "BRANCH_NOT_FOUND" -> ApiException.notFound(code, text);
			case "VOUCHER_ALREADY_USED", "VOUCHER_ALREADY_REDEEMED", "VOUCHER_INVALID" ->
				ApiException.conflict(code, text);
			case "VOUCHER_EXPIRED", "VOUCHER_CANCELLED", "INVALID_INPUT",
					"VOUCHER_CODE_REQUIRED", "BRANCH_REQUIRED", "INVALID_REDEEM_METHOD" ->
				ApiException.badRequest(code, text);
			default -> ApiException.unprocessable("REDEMPTION_FAILED", text);
		};
	}

	/** SCRUM-612 fallback: nhận diện lỗi nghiệp vụ từ message của RAISE P0001 trên DB cũ. */
	static ApiException mapLegacyRaise(String rawMessage) {
		String text = rawMessage == null ? "" : rawMessage;
		String lower = text.toLowerCase(java.util.Locale.ROOT);
		if (lower.contains("không tìm thấy voucher") || lower.contains("voucher_not_found")) {
			return ApiException.notFound("VOUCHER_NOT_FOUND", "Không tìm thấy voucher thuộc cơ sở này.");
		}
		if (lower.contains("chi nhánh") && (lower.contains("không tìm thấy") || lower.contains("not found"))) {
			return ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh thuộc cơ sở này.");
		}
		if (lower.contains("đã được đổi") || lower.contains("đã sử dụng") || lower.contains("already")) {
			return ApiException.conflict("VOUCHER_ALREADY_USED", "Voucher này đã được đổi trước đó.");
		}
		if (lower.contains("hết hạn") || lower.contains("expired")) {
			return ApiException.badRequest("VOUCHER_EXPIRED", "Voucher đã hết hạn sử dụng.");
		}
		if (lower.contains("đã hủy") || lower.contains("bị hủy") || lower.contains("cancelled")) {
			return ApiException.badRequest("VOUCHER_CANCELLED", "Voucher đã bị hủy và không thể đổi.");
		}
		return ApiException.badRequest("INVALID_INPUT",
				text.isBlank() ? "Không thể đổi voucher này." : text);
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
	public record RedemptionResult(@JsonProperty("ok") Boolean ok, UUID redemptionId, String method, String voucherCode, String rewardName,
			String rewardType, Long rewardValue, OffsetDateTime redeemedAt, String errorCode, String message) {

		/** Tương thích ngược với test/constructor cũ (9 tham số, chưa có ok). */
		public RedemptionResult(UUID redemptionId, String method, String voucherCode, String rewardName,
				String rewardType, Long rewardValue, OffsetDateTime redeemedAt, String errorCode, String message) {
			this(null, redemptionId, method, voucherCode, rewardName, rewardType, rewardValue, redeemedAt,
					errorCode, message);
		}
	}

}
