package com.cxshield.backend.security;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.net.URLDecoder;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

/**
 * SCRUM-166 (E19.1) + SCRUM-614/615: chặn IP bị khóa (403 IP_BLOCKED) và giới
 * hạn tần suất request/phút theo IP (429 RATE_LIMIT_EXCEEDED) cho mọi endpoint
 * công khai của khách — {@code /api/v1/public/**}, {@code /api/v1/feedbacks/**}
 * (kể cả {@code POST /api/v1/feedbacks} không có dấu {@code /} cuối) và toàn bộ
 * {@code /api/v1/surveys/**} (quét QR, chấm sao, redirect Google, nhận voucher).
 *
 * <p>Chỉ bỏ qua OPTIONS preflight và các path ngoài phạm vi công khai (tĩnh,
 * healthcheck, Swagger đều nằm ngoài ba tiền tố trên).</p>
 *
 * <p>SCRUM-615: businessId được xác định từ path ({@code /businesses/{id}/...}),
 * mã QR ({@code /surveys/qr/{code}}), {@code sessionId} trên path, hoặc thân
 * JSON ({@code businessId} / {@code sessionId} / {@code responseId} / {@code qrCode})
 * để lệnh chặn theo IP chỉ áp dụng cho đúng cơ sở hoặc bản ghi toàn cục.
 * Không xác định được cơ sở thì chỉ bản ghi chặn toàn cục ({@code business_id IS NULL}) áp dụng.</p>
 *
 * <p>Fail-open: khi CSDL chưa cấu hình hoặc bảng cấu hình chưa tồn tại
 * (migration E19.1 chưa chạy), filter cho request đi qua thay vì chặn nhầm.
 * Đăng ký qua FilterRegistrationBean trong SecurityConfig với order -90
 * (chạy sau chuỗi bảo mật, trước DispatcherServlet).</p>
 */
public class RateLimitIpBlockFilter extends OncePerRequestFilter {

	private static final Logger log = LoggerFactory.getLogger(RateLimitIpBlockFilter.class);

	/** Các tiền tố endpoint công khai phải chịu chặn IP / rate-limit. */
	private static final String[] PROTECTED_PREFIXES = {
			"/api/v1/public", "/api/v1/feedbacks", "/api/v1/surveys" };

	/** Giới hạn thân JSON đọc để tra businessId — quá giới hạn này thì bỏ qua tra cứu body. */
	private static final int MAX_BODY_BYTES = 64 * 1024;

	private static final String UUID_REGEX = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";
	private static final Pattern BUSINESS_ID_FIELD = Pattern.compile("\"businessId\"\\s*:\\s*\"(" + UUID_REGEX + ")\"");
	private static final Pattern SESSION_ID_FIELD = Pattern.compile("\"sessionId\"\\s*:\\s*\"(" + UUID_REGEX + ")\"");
	private static final Pattern RESPONSE_ID_FIELD = Pattern.compile("\"responseId\"\\s*:\\s*\"(" + UUID_REGEX + ")\"");
	private static final Pattern QR_CODE_FIELD = Pattern.compile("\"qrCode\"\\s*:\\s*\"([^\"]+)\"");

	private final SecurityFraudService service;
	private final ClientIpResolver ipResolver;

	public RateLimitIpBlockFilter(SecurityFraudService service, ClientIpResolver ipResolver) {
		this.service = service;
		this.ipResolver = ipResolver;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		// SCRUM-614: preflight phải đi qua để trình duyệt nhận CORS headers.
		if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
			return true;
		}
		// Ngoài ba tiền tố công khai (trang tĩnh, healthcheck, Swagger...) thì không lọc.
		return !isProtectedPath(servletPath(request));
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		String path = servletPath(request);
		String ip = ipResolver.resolve(request, request.getHeader("X-Forwarded-For"));
		HttpServletRequest effectiveRequest = request;
		try {
			UUID businessId = parseBusinessId(path);
			if (businessId == null) {
				businessId = resolveBusinessIdFromPath(path);
			}
			CachedBodyRequestWrapper wrapped = wrapJsonBody(request);
			if (wrapped != null) {
				effectiveRequest = wrapped;
				if (businessId == null) {
					businessId = resolveBusinessIdFromBody(wrapped.bodyAsString());
				}
			}
			if (service.isBlocked(ip, businessId)) {
				writeError(response, HttpServletResponse.SC_FORBIDDEN, "IP_BLOCKED",
						"Địa chỉ IP của bạn đã bị chặn tạm thời. Vui lòng liên hệ quản trị viên cơ sở.");
				return;
			}
			SecurityFraudService.EffectiveRateLimit config = service.resolveRateLimit(path, businessId);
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
			// effectiveRequest (nếu đã bọc body thành công) vẫn đọc lại được toàn bộ body
			// cho controller phía sau; chưa bọc thì giữ request gốc.
		}
		filterChain.doFilter(effectiveRequest, response);
	}

	private void writeError(HttpServletResponse response, int status, String code, String message) throws IOException {
		response.setStatus(status);
		response.setContentType("application/json;charset=UTF-8");
		response.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}");
	}

	static boolean isProtectedPath(String path) {
		for (String prefix : PROTECTED_PREFIXES) {
			if (SecurityFraudService.isUnder(path, prefix)) {
				return true;
			}
		}
		return false;
	}

	/** Đường dẫn không gồm context path (vd. ứng dụng đặt dưới "/app"). */
	private static String servletPath(HttpServletRequest request) {
		String uri = request.getRequestURI();
		String context = request.getContextPath();
		if (context != null && !context.isBlank() && uri != null && uri.startsWith(context)) {
			uri = uri.substring(context.length());
		}
		return uri == null ? "" : uri;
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

	/**
	 * Tra businessId từ các tham số trên URL của luồng khảo sát:
	 * {@code /surveys/qr/{code}}, {@code /surveys/session/{sessionId}},
	 * {@code /surveys/{sessionId}/referral}.
	 */
	UUID resolveBusinessIdFromPath(String path) {
		String qrPrefix = "/api/v1/surveys/qr/";
			if (path.startsWith(qrPrefix)) {
				String code = path.substring(qrPrefix.length());
				if (code.endsWith("/")) {
					code = code.substring(0, code.length() - 1);
				}
				if (!code.isEmpty() && code.indexOf('/') < 0) {
					return service.resolveBusinessIdByQrCode(URLDecoder.decode(code, StandardCharsets.UTF_8));
				}
				return null;
			}
			String sessionPrefix = "/api/v1/surveys/session/";
			if (path.startsWith(sessionPrefix)) {
				try {
					return service.resolveBusinessIdBySessionId(
							UUID.fromString(path.substring(sessionPrefix.length()).split("/")[0]));
				}
				catch (RuntimeException ex) {
					return null;
				}
			}
			String[] segments = path.split("/");
			// /api/v1/surveys/{sessionId}/referral
			if (segments.length == 6 && "surveys".equals(segments[3]) && "referral".equals(segments[5])) {
				try {
					return service.resolveBusinessIdBySessionId(UUID.fromString(segments[4]));
				}
				catch (RuntimeException ex) {
					return null;
				}
			}
		return null;
	}

	/** Tra businessId từ khóa tham chiếu trong thân JSON: businessId → sessionId → responseId → qrCode. */
	UUID resolveBusinessIdFromBody(String body) {
		if (body == null || body.isBlank()) {
			return null;
		}
		UUID direct = uuidField(BUSINESS_ID_FIELD, body);
		if (direct != null) {
			return direct;
		}
		UUID sessionId = uuidField(SESSION_ID_FIELD, body);
		if (sessionId != null) {
			UUID bySession = service.resolveBusinessIdBySessionId(sessionId);
			if (bySession != null) {
				return bySession;
			}
		}
		UUID responseId = uuidField(RESPONSE_ID_FIELD, body);
		if (responseId != null) {
			UUID byResponse = service.resolveBusinessIdByResponseId(responseId);
			if (byResponse != null) {
				return byResponse;
			}
		}
		Matcher qrMatcher = QR_CODE_FIELD.matcher(body);
		if (qrMatcher.find()) {
			return service.resolveBusinessIdByQrCode(qrMatcher.group(1));
		}
		return null;
	}

	private static UUID uuidField(Pattern pattern, String body) {
		Matcher matcher = pattern.matcher(body);
		if (!matcher.find()) {
			return null;
		}
		try {
			return UUID.fromString(matcher.group(1));
		}
		catch (RuntimeException ex) {
			return null;
		}
	}

	/**
	 * Đọc và cache thân JSON (kích thước vừa phải) để tra businessId mà không làm
	 * mất body cho controller phía sau. Chỉ áp dụng cho POST/PUT/PATCH có khai báo
	 * độ dài thân rõ ràng; multipart và thân quá lớn/không rõ độ dài được bỏ qua
	 * (khi đó chỉ bản ghi chặn toàn cục áp dụng).
	 */
	private CachedBodyRequestWrapper wrapJsonBody(HttpServletRequest request) throws IOException {
		String method = request.getMethod();
		if (!("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method)
				|| "PATCH".equalsIgnoreCase(method))) {
			return null;
		}
		String contentType = request.getContentType();
		if (contentType == null || !contentType.toLowerCase(Locale.ROOT).contains("json")) {
			return null;
		}
		long length = request.getContentLengthLong();
		if (length < 0 || length > MAX_BODY_BYTES) {
			return null;
		}
		byte[] body = request.getInputStream().readAllBytes();
		if (body.length > MAX_BODY_BYTES) {
			return null;
		}
		return new CachedBodyRequestWrapper(request, body);
	}

	/** Request wrapper cho phép đọc lại thân JSON đã cache nhiều lần. */
	static class CachedBodyRequestWrapper extends HttpServletRequestWrapper {

		private final byte[] body;

		CachedBodyRequestWrapper(HttpServletRequest request, byte[] body) {
			super(request);
			this.body = body;
		}

		String bodyAsString() {
			return new String(body, StandardCharsets.UTF_8);
		}

		@Override
		public ServletInputStream getInputStream() {
			ByteArrayInputStream input = new ByteArrayInputStream(body);
			return new ServletInputStream() {
				@Override
				public boolean isFinished() {
					return input.available() == 0;
				}

				@Override
				public boolean isReady() {
					return true;
				}

				@Override
				public void setReadListener(ReadListener readListener) {
					// Đồng bộ hoàn toàn — không cần thông báo bất đồng bộ.
				}

				@Override
				public int read() {
					return input.read();
				}
			};
		}

		@Override
		public BufferedReader getReader() {
			return new BufferedReader(new InputStreamReader(new ByteArrayInputStream(body), StandardCharsets.UTF_8));
		}

		@Override
		public int getContentLength() {
			return body.length;
		}

		@Override
		public long getContentLengthLong() {
			return body.length;
		}

	}

}
