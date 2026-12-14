package com.cxshield.backend.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Lấy IP client an toàn.
 *
 * <p>
 * {@code X-Forwarded-For} chỉ được tin khi backend chạy sau proxy tin cậy
 * ({@code TRUST_FORWARDED_FOR=true}). Mặc định dùng {@code request.getRemoteAddr()} để
 * tránh việc client tự đặt header và làm sai lệch lịch sử truy cập.
 * </p>
 */
@Component
public class ClientIpResolver {

	private final boolean trustForwardedFor;

	public ClientIpResolver(@Value("${cxshield.security.trust-forwarded-for:false}") boolean trustForwardedFor) {
		this.trustForwardedFor = trustForwardedFor;
	}

	public String resolve(HttpServletRequest request, String forwardedFor) {
		if (trustForwardedFor && forwardedFor != null && !forwardedFor.isBlank()) {
			int comma = forwardedFor.indexOf(',');
			return (comma > 0 ? forwardedFor.substring(0, comma) : forwardedFor).trim();
		}
		return request.getRemoteAddr();
	}

}
