package com.cxshield.backend.security;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * E32.3: chặn ngay request của phiên đã bị thu hồi từ thiết bị khác.
 *
 * {@code revokeSession()} chỉ ghi {@code revoked_at} vào DB; nếu không có bước này,
 * JWT cũ vẫn dùng được tới khi hết hạn. Interceptor đọc claim {@code session_id}
 * của Supabase và tra cache ngắn hạn trong SecurityRepository.
 */
@Component
public class RevokedSessionInterceptor implements HandlerInterceptor {

	private static final Logger log = LoggerFactory.getLogger(RevokedSessionInterceptor.class);

	private static final Duration TOUCH_INTERVAL = Duration.ofMinutes(5);

	private final SecurityRepository securityRepository;
	private final Map<String, Instant> lastTouch = new ConcurrentHashMap<>();

	public RevokedSessionInterceptor(SecurityRepository securityRepository) {
		this.securityRepository = securityRepository;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
			return true;
		}
		String authSessionId = jwt.getClaimAsString("session_id");
		if (authSessionId == null || authSessionId.isBlank()) {
			// Token máy chủ / token cũ không có session_id: không có gì để đối chiếu.
			return true;
		}
		try {
			if (!securityRepository.existsRevokedSession(authSessionId)) {
				touchIfStale(authSessionId);
				return true;
			}
			response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
			response.setContentType("application/json;charset=UTF-8");
			response.getWriter()
				.write("{\"code\":\"SESSION_REVOKED\",\"message\":\"Phiên đăng nhập này đã bị thu hồi từ thiết bị khác. Vui lòng đăng nhập lại.\"}");
			return false;
		}
		catch (Exception ex) {
			// Lỗi tra cứu không được làm sập API; cache sẽ tự thử lại ở request sau.
			log.warn("Không kiểm tra được trạng thái thu hồi của phiên {}", authSessionId, ex);
			return true;
		}
	}

	/** Cập nhật last_seen_at tối đa 5 phút một lần cho mỗi phiên. */
	private void touchIfStale(String authSessionId) {
		Instant now = Instant.now();
		Instant last = lastTouch.get(authSessionId);
		if (last != null && last.plus(TOUCH_INTERVAL).isAfter(now)) {
			return;
		}
		lastTouch.put(authSessionId, now);
		try {
			securityRepository.touchSessionByAuthSessionId(authSessionId, OffsetDateTime.now());
		}
		catch (Exception ex) {
			log.debug("Không cập nhật được last_seen_at cho phiên {}", authSessionId, ex);
		}
	}

}
