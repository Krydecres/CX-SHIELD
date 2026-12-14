package com.cxshield.backend.security;

import java.io.IOException;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * SCRUM-166 (E19.1): chặn IP bị khóa (403 IP_BLOCKED) và giới hạn tần suất
 * request/phút theo IP (429 RATE_LIMIT_EXCEEDED) cho các endpoint công khai
 * {@code /api/v1/public/**} và {@code /api/v1/feedbacks/**}.
 *
 * <p>Fail-open: khi CSDL chưa cấu hình hoặc bảng cấu hình chưa tồn tại
 * (migration E19.1 chưa chạy), filter cho request đi qua thay vì chặn nhầm.
 * Đăng ký qua FilterRegistrationBean trong SecurityConfig với order -90
 * (chạy sau chuỗi bảo mật, trước DispatcherServlet).</p>
 */
public class RateLimitIpBlockFilter extends OncePerRequestFilter {

	private static final Logger log = LoggerFactory.getLogger(RateLimitIpBlockFilter.class);

	private final SecurityFraudService service;
	private final ClientIpResolver ipResolver;

	public RateLimitIpBlockFilter(SecurityFraudService service, ClientIpResolver ipResolver) {
		this.service = service;
		this.ipResolver = ipResolver;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String path = request.getRequestURI();
		return !(path.startsWith("/api/v1/public/") || path.startsWith("/api/v1/feedbacks/"));
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		String path = request.getRequestURI();
		String ip = ipResolver.resolve(request, request.getHeader("X-Forwarded-For"));
		try {
			if (service.isBlocked(ip, parseBusinessId(path))) {
				writeError(response, HttpServletResponse.SC_FORBIDDEN, "IP_BLOCKED",
						"Địa chỉ IP của bạn đã bị chặn tạm thời. Vui lòng liên hệ quản trị viên cơ sở.");
				return;
			}
			SecurityFraudService.EffectiveRateLimit config = service.resolveRateLimit(path, parseBusinessId(path));
			SecurityFraudService.RateLimitDecision decision = service.checkRateLimit(ip, config);
			if (!decision.allowed()) {
				response.setHeader("Retry-After", Long.toString(decision.retryAfterSeconds()));
				writeError(response, 429, "RATE_LIMIT_EXCEEDED",
						"Bạn đã gửi quá nhiều yêu cầu. Vui lòng thử lại sau ít phút.");
				return;
			}
		}
		catch (RuntimeException ex) {
			log.warn("Bỏ qua kiểm tra chống gian lận cho {} do lỗi cấu hình: {}", path, ex.getMessage());
		}
		filterChain.doFilter(request, response);
	}

	private void writeError(HttpServletResponse response, int status, String code, String message) throws IOException {
		response.setStatus(status);
		response.setContentType("application/json;charset=UTF-8");
		response.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}");
	}

	static UUID parseBusinessId(String path) {
		String[] segments = path.split("/");
		// /api/v1/businesses/{businessId}/...
		if (segments.length > 3 && "businesses".equals(segments[3])) {
			try {
				return UUID.fromString(segments[4]);
			}
			catch (RuntimeException ex) {
				return null;
			}
		}
		return null;
	}

}
