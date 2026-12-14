package com.cxshield.backend.security.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class SecurityDtos {

	private SecurityDtos() {
	}

	public record TwoFactorStatusResponse(boolean enabled, String method, int remainingRecoveryCodes,
			OffsetDateTime enabledAt, OffsetDateTime lastVerifiedAt) {
	}

	public record RecoveryCodesResponse(List<String> codes) {
	}

	public record VerifyRecoveryCodeRequest(@NotBlank(message = "Vui lòng nhập mã dự phòng.") String code) {
	}

	public record VerifyRecoveryCodeResponse(boolean verified, int remainingRecoveryCodes) {
	}

	public record SsoDomainListResponse(boolean enforceSso, List<SsoDomainPolicyResponse> domains) {
	}

	public record SsoDomainPolicyResponse(UUID id, UUID businessId, String provider, String allowedDomain,
			boolean enforceSso, String verificationToken, String status, OffsetDateTime verifiedAt,
			OffsetDateTime updatedAt, UUID verifiedBy) {
	}

	public record CreateSsoDomainRequest(
			@NotBlank(message = "Vui lòng nhập domain.") @Size(max = 253, message = "Domain không hợp lệ.") String allowedDomain) {
	}

	public record UpdateSsoEnforceRequest(boolean enforceSso) {
	}

	public record DomainPolicyCheckResponse(boolean hasPolicy, boolean googleRequired, String allowedDomain) {
	}

	public record SsoStatusResponse(boolean satisfied, String reason, String allowedDomain) {
	}

	public record LoginSessionsResponse(List<LoginSessionItem> activeSessions, List<LoginSessionItem> recentHistory,
			String anomalyWarning) {
	}

	public record LoginSessionItem(UUID id, String deviceName, String ipAddress, String loginMethod,
			OffsetDateTime createdAt, OffsetDateTime lastSeenAt, OffsetDateTime revokedAt, boolean current) {
	}

	public record RegisterSessionRequest(String deviceName) {
	}

	// ---- D6-01 bổ sung: chính sách đổi mật khẩu định kỳ ----

	public record PasswordPolicyResponse(OffsetDateTime changedAt, OffsetDateTime expiresAt, int daysRemaining,
			boolean expired, boolean warning, int maxAgeDays) {
	}

	public record VerifyPasswordRequest(@NotBlank(message = "Vui lòng nhập mật khẩu hiện tại.") String password) {
	}

	public record VerifyPasswordResponse(boolean valid) {
	}

	// ---- D6-01 bổ sung: khôi phục tài khoản qua SMS OTP ----

	public record RecoveryChannelRequest(@NotBlank(message = "Vui lòng nhập email.") @Email(
			message = "Email không hợp lệ.") String email) {
	}

	public record RecoveryChannelResponse(boolean accepted, String channel, String maskedPhone, String message) {
	}

	public record RecoveryVerifyRequest(@NotBlank(message = "Vui lòng nhập email.") @Email(
			message = "Email không hợp lệ.") String email,
			@NotBlank(message = "Vui lòng nhập mã xác thực.") String code,
			@NotBlank(message = "Vui lòng nhập mật khẩu mới.") @Size(min = 10, max = 72,
					message = "Mật khẩu mới phải từ 10 đến 72 ký tự.") String newPassword) {
	}

	/** D6-01 / SCRUM-587: backend tự đổi mật khẩu để chỉ ghi mốc khi mật khẩu thật sự đổi. */
	public record ChangePasswordRequest(@NotBlank(message = "Vui lòng nhập mật khẩu hiện tại.") String currentPassword,
			@NotBlank(message = "Vui lòng nhập mật khẩu mới.") @Size(min = 10, max = 72,
					message = "Mật khẩu mới phải từ 10 đến 72 ký tự.") String newPassword) {
	}

	public record RecoveryVerifyResponse(boolean reset) {
	}

}
