package com.cxshield.backend.security;

import com.cxshield.backend.common.ApiException;

/**
 * Một chính sách mật khẩu duy nhất cho cả đổi mật khẩu lẫn khôi phục tài khoản (D6-01).
 *
 * <p>
 * Trước đây form đổi mật khẩu yêu cầu 10 ký tự có chữ hoa và chữ số, còn luồng khôi phục
 * chỉ yêu cầu 8 ký tự — người dùng có thể hạ cấp mật khẩu qua đường khôi phục. Mọi luồng
 * đặt mật khẩu giờ gọi cùng một hàm này.
 */
public final class PasswordPolicyRules {

	public static final int MIN_LENGTH = 10;

	public static final int MAX_LENGTH = 72;

	private PasswordPolicyRules() {
	}

	public static void validate(String password) {
		if (password == null || password.length() < MIN_LENGTH || password.length() > MAX_LENGTH) {
			throw ApiException.badRequest("WEAK_PASSWORD",
					"Mật khẩu mới phải từ " + MIN_LENGTH + " đến " + MAX_LENGTH + " ký tự.");
		}
		if (password.chars().noneMatch(Character::isUpperCase)) {
			throw ApiException.badRequest("WEAK_PASSWORD", "Mật khẩu mới cần có ít nhất 1 chữ hoa.");
		}
		if (password.chars().noneMatch(Character::isDigit)) {
			throw ApiException.badRequest("WEAK_PASSWORD", "Mật khẩu mới cần có ít nhất 1 chữ số.");
		}
	}

}
