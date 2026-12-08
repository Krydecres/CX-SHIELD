package com.cxshield.backend.security;

import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;

/**
 * Xác thực mật khẩu hiện tại trước khi cho phép đổi mật khẩu.
 *
 * <p>
 * Trước đây frontend gọi lại {@code signInWithPassword} và tạo phiên mới, làm lệch
 * {@code login_sessions}. Endpoint này kiểm tra qua GoTrue rồi đăng xuất ngay phiên tạm,
 * nên phiên đang dùng không bị thay đổi.
 * </p>
 */
@Service
public class PasswordChangeService {

	private final SupabaseAuthAdminClient authAdmin;

	public PasswordChangeService(SupabaseAuthAdminClient authAdmin) {
		this.authAdmin = authAdmin;
	}

	public void verifyCurrentPassword(String email, String password) {
		if (email == null || email.isBlank()) {
			throw ApiException.badRequest("EMAIL_REQUIRED", "Không xác định được email tài khoản.");
		}
		if (password == null || password.isEmpty() || !authAdmin.verifyPassword(email, password)) {
			throw ApiException.badRequest("INVALID_PASSWORD", "Mật khẩu hiện tại không đúng.");
		}
	}

}
