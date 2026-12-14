package com.cxshield.backend.security;

/**
 * Gửi mã OTP khôi phục tài khoản qua SMS. Tách interface để test và để dễ thay nhà cung cấp.
 */
public interface RecoverySmsSender {

	boolean isConfigured();

	void send(String phone, String content);

}
