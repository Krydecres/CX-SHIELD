package com.cxshield.backend.pos.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** DTO cho màn D5-08 Kết nối POS (E10.1). */
public final class PosDtos {

	private PosDtos() {
	}

	/** Tạo / sửa kết nối. {@code clientSecret} để trống khi sửa nghĩa là giữ nguyên secret cũ. */
	public record PosIntegrationRequest(
			@NotBlank(message = "Vui lòng chọn phần mềm POS.")
			String provider,
			@Size(max = 120, message = "Tên kết nối tối đa 120 ký tự.")
			String connectionName,
			@Size(max = 200, message = "Client ID tối đa 200 ký tự.")
			String clientId,
			@Size(max = 500, message = "Client Secret tối đa 500 ký tự.")
			String clientSecret,
			@Size(max = 120, message = "Tên gian hàng tối đa 120 ký tự.")
			String externalAccount,
			@Size(max = 60, message = "Mã chi nhánh POS tối đa 60 ký tự.")
			String externalBranchId,
			Map<String, String> fieldMapping,
			Boolean enabled) {
	}

	public record PosIntegrationResponse(
			UUID id,
			UUID branchId,
			String provider,
			String providerLabel,
			boolean supportsApi,
			String connectionName,
			String clientId,
			boolean hasClientSecret,
			String externalAccount,
			String externalBranchId,
			String webhookUrl,
			String inboundTokenPrefix,
			boolean webhookRegistered,
			Map<String, String> fieldMapping,
			String status,
			String lastError,
			Instant lastConnectedAt,
			Instant lastSyncedAt,
			long transactionCount,
			Instant createdAt,
			Instant updatedAt) {
	}

	/** Trả khi tạo kết nối hoặc cấp lại mã webhook: mã chỉ hiển thị một lần. */
	public record PosIntegrationWithTokenResponse(PosIntegrationResponse integration, String inboundToken,
			String webhookUrl) {
	}

	public record PosTransactionResponse(
			UUID id,
			String invoiceCode,
			String externalId,
			String tableCode,
			Instant paidAt,
			long amount,
			String customerPhone,
			String customerName,
			String source,
			String surveyStatus,
			Instant createdAt) {
	}

	public record PosSyncResponse(int received, int saved, int skipped, List<String> messages, Instant syncedAt) {
	}

	public record PosExternalBranch(String id, String name) {
	}

	public record PosConnectionTestResponse(boolean ok, String message, List<PosExternalBranch> branches) {
	}

	public record PosProviderResponse(String code, String label, boolean supportsApi,
			Map<String, String> defaultMapping) {
	}

}
