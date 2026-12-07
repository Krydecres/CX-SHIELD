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
 * Chặn các API nghiệp vụ khi phiên đăng nhập không thỏa chính sách SSO của cơ sở.
 * Trả 403 để frontend đăng xuất và hiển thị lý do; không chặn /me và /security/sso-status
 * để người dùng còn đọc được thông báo.
 */
@Component
public class SsoEnforcementInterceptor implements HandlerInterceptor {

	private static final Logger log = LoggerFactory.getLogger(SsoEnforcementInterceptor.class);

	private final AccountSecurityService securityService;

	public SsoEnforcementInterceptor(AccountSecurityService securityService) {
		this.securityService = securityService;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
			return true;
		}
		try {
			boolean satisfied = securityService.isSsoSatisfied(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()),
					jwt.getClaimAsString("email"), SsoClaims.authProvider(jwt));
			if (satisfied) {
				return true;
			}
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			response.setContentType("application/json;charset=UTF-8");
			response.getWriter()
				.write("{\"code\":\"SSO_REQUIRED\",\"message\":\"Phiên đăng nhập không thỏa chính sách Google Workspace của cơ sở.\"}");
			return false;
		}
		catch (Exception ex) {
			// Không để lỗi tra cứu chính sách làm sập toàn bộ API; ghi log để điều tra.
			log.warn("Không kiểm tra được chính sách SSO cho user {}", jwt.getSubject(), ex);
			return true;
		}
	}

}
