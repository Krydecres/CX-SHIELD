package com.cxshield.backend.security;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.HandlerInterceptor;

import com.cxshield.backend.account.AccountRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Chặn API ngoài phạm vi vai trò theo ma trận quyền ở trang Nhân sự: thu ngân chỉ đổi voucher và xem giao dịch,
 * nhân viên phục vụ chỉ xem mã QR. Khoá API và webhook chỉ dành cho chủ cơ sở và quản lý chi nhánh.
 */
@Component
public class RoleAccessInterceptor implements HandlerInterceptor {

	private static final Set<String> COUNTER_ROLES = Set.of("CASHIER", "SERVER");

	private static final Set<String> NON_MANAGER_ROLES = Set.of("CASHIER", "SERVER", "CS_STAFF", "SHIFT_MANAGER");

	/** Đường dẫn → vai trò không được gọi. */
	static final Map<String, Set<String>> DENIED = Map.ofEntries(
			Map.entry("/api/v1/businesses/*/branches/*/api-keys/**", NON_MANAGER_ROLES),
			Map.entry("/api/v1/businesses/*/branches/*/webhooks/**", NON_MANAGER_ROLES),
			Map.entry("/api/v1/branches/*/complaints/**", COUNTER_ROLES),
			Map.entry("/api/v1/branches/*/alert-channels/**", COUNTER_ROLES),
			Map.entry("/api/v1/branches/*/alert-rules/**", COUNTER_ROLES),
			Map.entry("/api/v1/businesses/*/staff/**", COUNTER_ROLES),
			Map.entry("/api/v1/businesses/*/staff-invitations/**", COUNTER_ROLES),
			Map.entry("/api/v1/businesses/*/audit-logs/**", COUNTER_ROLES),
			Map.entry("/api/v1/businesses/*/retention-campaigns/**", COUNTER_ROLES),
			Map.entry("/api/v1/customer-segments/**", COUNTER_ROLES));

	private static final Logger log = LoggerFactory.getLogger(RoleAccessInterceptor.class);

	private final AntPathMatcher matcher = new AntPathMatcher();

	private final AccountRepository accountRepository;

	private final BusinessStatusInterceptor businessResolver;

	public RoleAccessInterceptor(AccountRepository accountRepository, BusinessStatusInterceptor businessResolver) {
		this.accountRepository = accountRepository;
		this.businessResolver = businessResolver;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
		Set<String> denied = DENIED.entrySet()
			.stream()
			.filter(rule -> matcher.match(rule.getKey(), request.getRequestURI()))
			.map(Map.Entry::getValue)
			.findFirst()
			.orElse(null);
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (denied == null || authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
			return true;
		}
		UUID userId;
		try {
			userId = UUID.fromString(jwt.getSubject());
		}
		catch (IllegalArgumentException ex) {
			return true;
		}
		if (!isDenied(request, jwt, userId, denied)) {
			return true;
		}
		response.setStatus(HttpServletResponse.SC_FORBIDDEN);
		response.setContentType("application/json;charset=UTF-8");
		response.getWriter()
			.write("{\"code\":\"ROLE_FORBIDDEN\",\"message\":\"Vai trò của bạn không có quyền dùng chức năng này.\"}");
		return false;
	}

	private boolean isDenied(HttpServletRequest request, Jwt jwt, UUID userId, Set<String> denied) {
		try {
			UUID businessId = businessResolver.resolveBusinessId(request);
			return accountRepository.findActiveMemberships(jwt.getTokenValue(), userId)
				.stream()
				.anyMatch(member -> (businessId == null || businessId.equals(member.businessId()))
						&& denied.contains(member.roleName()));
		}
		catch (RuntimeException ex) {
			// CSDL lỗi thì chính API phía sau cũng không đọc được dữ liệu; không biến lỗi tra cứu thành 403.
			log.warn("Không kiểm tra được vai trò cho {} {}: {}", request.getMethod(), request.getRequestURI(),
					ex.getMessage());
			return false;
		}
	}

}
