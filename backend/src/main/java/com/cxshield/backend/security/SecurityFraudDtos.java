package com.cxshield.backend.security;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * SCRUM-166 (E19.1): DTO cấu hình rate-limit và quản lý IP bị chặn cho màn /fraud.
 */
public final class SecurityFraudDtos {

	private SecurityFraudDtos() {
	}

	public record RateLimitSettingsResponse(UUID businessId, int publicRequestsPerMinute,
			int feedbackRequestsPerMinute) {
	}

	public record UpdateRateLimitRequest(
			@NotNull(message = "Vui lòng nhập hạn mức cho endpoint công khai.")
			@Min(value = 1, message = "Hạn mức tối thiểu là 1 request/phút.")
			Integer publicRequestsPerMinute,
			@NotNull(message = "Vui lòng nhập hạn mức cho endpoint góp ý.")
			@Min(value = 1, message = "Hạn mức tối thiểu là 1 request/phút.")
			Integer feedbackRequestsPerMinute) {
	}

	public record BlockedIpResponse(UUID id, UUID businessId, String ipAddress, String reason,
			OffsetDateTime blockedUntil, OffsetDateTime createdAt) {

		public static BlockedIpResponse from(SecurityFraudRepository.BlockedIpRow row) {
			return new BlockedIpResponse(row.id(), row.businessId(), row.ipAddress(), row.reason(),
					row.blockedUntil(), row.createdAt());
		}
	}

	public record BlockIpRequest(
			// SCRUM-615: validate định dạng IPv4/IPv6 ngay ở DTO — chuỗi rác/hostname
			// bị trả 400 thay vì ghi vào blocked_ips.
			@NotBlank(message = "Địa chỉ IP không được để trống.")
			@Size(max = 64, message = "Địa chỉ IP quá dài.")
			@ValidIpAddress(message = "Địa chỉ IP không đúng định dạng IPv4 hoặc IPv6.")
			String ipAddress,
			@Size(max = 500, message = "Lý do chặn quá dài.")
			String reason,
			/** Số giờ chặn; null = chặn vĩnh viễn đến khi mở chặn thủ công. */
			@Min(value = 1, message = "Thời gian chặn tối thiểu là 1 giờ.")
			Integer blockedForHours) {
	}

}
