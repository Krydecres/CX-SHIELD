package com.cxshield.backend.security;

import java.util.UUID;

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
 * Chặn API nghiệp vụ khi tài khoản đã bật 2FA nhưng phiên mới chỉ ở AAL1.
 * Các endpoint cần thiết để hoàn tất 2FA (/me, trạng thái 2FA, xác thực mã dự phòng)
 * được miễn ở {@link SsoWebConfig}.
 */
@Component
public class MfaEnforcementInterceptor implements HandlerInterceptor {

	private static final Logger log = LoggerFactory.getLogger(MfaEnforcementInterceptor.class);

	private final AccountSecurityService securityService;

	public MfaEnforcementInterceptor(AccountSecurityService securityService) {
		this.securityService = securityService;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
			return true;
		}
		UUID userId;
		try {
			userId = UUID.fromString(jwt.getSubject());
		}
		catch (IllegalArgumentException ex) {
			// Subject không phải UUID (token test/legacy): không thể tra bảng 2FA.
			return true;
		}
		try {
			boolean satisfied = securityService.isTwoFactorSatisfied(userId, jwt.getClaimAsString("aal"));
			if (satisfied) {
				return true;
			}
			write(response, HttpServletResponse.SC_FORBIDDEN, "MFA_REQUIRED",
					"Vui lòng xác thực 2FA trước khi tiếp tục.");
			return false;
		}
		catch (Exception ex) {
			// Không được fail-open: nếu không đọc được trạng thái 2FA thì chặn để tránh bypass.
			log.error("Không kiểm tra được trạng thái 2FA cho user {}", jwt.getSubject(), ex);
			write(response, HttpServletResponse.SC_SERVICE_UNAVAILABLE, "MFA_CHECK_UNAVAILABLE",
					"Không kiểm tra được trạng thái 2FA. Vui lòng thử lại.");
			return false;
		}
	}

	private static void write(HttpServletResponse response, int status, String code, String message) throws Exception {
		response.setStatus(status);
		response.setContentType("application/json;charset=UTF-8");
		response.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}");
	}
}
