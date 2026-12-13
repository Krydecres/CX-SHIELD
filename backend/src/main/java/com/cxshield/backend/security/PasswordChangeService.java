package com.cxshield.backend.security;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.auth.AuthService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.security.dto.SecurityDtos.PasswordPolicyResponse;

/**
 * Đổi mật khẩu do backend thực hiện (D6-01 · SCRUM-587).
 *
 * <p>
 * Trước đây frontend tự gọi Supabase {@code updateUser} rồi báo backend
 * {@code POST /security/password-changed} để ghi mốc. Cách đó cho phép gọi thẳng endpoint
 * để "gia hạn" chu kỳ 90 ngày mà không đổi gì. Giờ backend xác thực mật khẩu hiện tại,
 * tự đặt mật khẩu mới qua GoTrue Admin API rồi mới ghi mốc — mốc chỉ đổi khi mật khẩu đổi thật.
 * </p>
 */
@Service
public class PasswordChangeService {

	private final AuthService authService;

	private final PasswordPolicyService passwordPolicyService;

	public PasswordChangeService(AuthService authService, PasswordPolicyService passwordPolicyService) {
		this.authService = authService;
		this.passwordPolicyService = passwordPolicyService;
	}

	/** Chỉ kiểm tra mật khẩu hiện tại (dùng cho bước xác nhận trước khi đổi). */
	public void verifyCurrentPassword(String email, String password) {
		if (email == null || email.isBlank()) {
			throw ApiException.badRequest("EMAIL_REQUIRED", "Không xác định được email tài khoản.");
		}
		if (password == null || password.isEmpty() || !authService.verifyPassword(email, password)) {
			throw ApiException.badRequest("INVALID_PASSWORD", "Mật khẩu hiện tại không đúng.");
		}
	}

	/**
	 * Đổi mật khẩu: xác thực mật khẩu hiện tại, kiểm tra chính sách, đặt mật khẩu mới
	 * (băm bcrypt, ghi auth.users bằng JDBC) rồi trả về mốc chính sách mới.
	 */
	public PasswordPolicyResponse changePassword(String email, UUID userId, String currentPassword,
			String newPassword) {
		verifyCurrentPassword(email, currentPassword);
		PasswordPolicyRules.validate(newPassword);
		if (newPassword.equals(currentPassword)) {
			throw ApiException.badRequest("PASSWORD_UNCHANGED", "Mật khẩu mới phải khác mật khẩu hiện tại.");
		}
		if (!authService.isEnabled()) {
			throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PASSWORD_CHANGE_UNAVAILABLE",
					"Chưa cấu hình kết nối CSDL nên không đổi được mật khẩu. Vui lòng liên hệ quản trị.");
		}
		authService.updatePassword(userId, newPassword);
		return passwordPolicyService.markChanged(userId);
	}

}
