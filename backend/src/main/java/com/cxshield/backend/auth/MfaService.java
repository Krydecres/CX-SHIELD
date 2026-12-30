package com.cxshield.backend.auth;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.security.AccountSecurityService;

/**
 * Xác thực hai lớp cho phiên do backend cấp, gồm email/mật khẩu và Google (E32.1).
 * <p>
 * Khoá TOTP được suy ra từ {@code JWT_SECRET} và id người dùng nên không phải lưu ở CSDL. Đổi {@code JWT_SECRET} thì
 * ứng dụng Authenticator đã quét không còn khớp; người dùng đăng nhập bằng mã dự phòng rồi bật lại.
 */
@Service
public class MfaService {

	private static final String ISSUER = "CX-SHIELD";

	static final int MAX_FAILED_CODES = 5;

	static final Duration FAILED_CODE_WINDOW = Duration.ofMinutes(15);

	private final JwtTokenService tokens;
	private final AuthUserRepository users;
	private final AccountSecurityService security;
	private final Clock clock;

	private final Map<UUID, Deque<Instant>> failures = new ConcurrentHashMap<>();

	/** Chu kỳ của mã đã dùng gần nhất: mỗi mã chỉ dùng được một lần. */
	private final Map<UUID, Long> lastUsedStep = new ConcurrentHashMap<>();

	@Autowired
	public MfaService(JwtTokenService tokens, AuthUserRepository users, AccountSecurityService security) {
		this(tokens, users, security, Clock.systemUTC());
	}

	MfaService(JwtTokenService tokens, AuthUserRepository users, AccountSecurityService security, Clock clock) {
		this.tokens = tokens;
		this.users = users;
		this.security = security;
		this.clock = clock;
	}

	public record Enrollment(String secret, String uri) {
	}

	/** Mã QR để quét vào ứng dụng Authenticator. Đã bật 2FA thì không hiện lại khoá. */
	public Enrollment enroll(Jwt jwt) {
		UUID userId = requireBackendSession(jwt);
		if (security.getTwoFactorStatus(jwt.getTokenValue(), userId).enabled()) {
			throw new ApiException(HttpStatus.CONFLICT, "MFA_ALREADY_ENABLED",
					"Tài khoản đã bật xác thực hai lớp. Hãy tắt trước khi thiết lập lại.");
		}
		String secret = Totp.base32(tokens.totpSecret(userId));
		String label = encode(ISSUER + ":" + jwt.getClaimAsString("email"));
		return new Enrollment(secret, "otpauth://totp/" + label + "?secret=" + secret + "&issuer=" + encode(ISSUER)
				+ "&algorithm=SHA1&digits=6&period=" + Totp.STEP_SECONDS);
	}

	/** Kiểm tra mã 6 số (hoặc mã dự phòng) rồi cấp lại token mức aal2 cho cùng phiên đăng nhập. */
	public JwtTokenService.Tokens verify(Jwt jwt, String code, String recoveryCode) {
		UUID userId = requireBackendSession(jwt);
		Deque<Instant> attempts = failures.computeIfAbsent(userId, id -> new ArrayDeque<>());
		// Khoá theo tài khoản để các lần thử song song không vượt được giới hạn.
		synchronized (attempts) {
			Instant now = clock.instant();
			while (!attempts.isEmpty() && attempts.peekFirst().isBefore(now.minus(FAILED_CODE_WINDOW))) {
				attempts.pollFirst();
			}
			if (attempts.size() >= MAX_FAILED_CODES) {
				throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
						"Bạn đã nhập sai quá nhiều lần. Vui lòng thử lại sau 15 phút.");
			}
			try {
				if (recoveryCode != null && !recoveryCode.isBlank()) {
					security.verifyRecoveryCode(jwt.getTokenValue(), userId, recoveryCode);
				}
				else {
					checkCode(userId, code == null ? "" : code.trim(), now);
				}
			}
			catch (ApiException ex) {
				attempts.addLast(now);
				throw ex;
			}
			attempts.clear();
		}
		AuthUserRepository.AuthUserRow user = users.findById(userId)
			.orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_SESSION",
					"Tài khoản không còn tồn tại."));
		return tokens.issue(user, UUID.fromString(jwt.getClaimAsString("session_id")), "aal2",
				JwtTokenService.loginMethod(jwt));
	}

	private void checkCode(UUID userId, String code, Instant now) {
		byte[] secret = tokens.totpSecret(userId);
		long current = Totp.step(now);
		long used = lastUsedStep.getOrDefault(userId, Long.MIN_VALUE);
		// Chấp nhận lệch một chu kỳ vì đồng hồ điện thoại có thể sai vài giây.
		for (long step = current - 1; step <= current + 1; step++) {
			if (step > used && MessageDigest.isEqual(Totp.code(secret, step).getBytes(StandardCharsets.UTF_8),
					code.getBytes(StandardCharsets.UTF_8))) {
				lastUsedStep.put(userId, step);
				return;
			}
		}
		throw ApiException.badRequest("INVALID_MFA_CODE",
				"Mã xác thực không đúng hoặc đã hết hạn. Vui lòng nhập mã mới trong ứng dụng.");
	}

	private static UUID requireBackendSession(Jwt jwt) {
		if (jwt == null) {
			throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Vui lòng đăng nhập trước.");
		}
		if (!JwtTokenService.ISSUER.equals(jwt.getClaimAsString("iss"))) {
			throw ApiException.badRequest("SESSION_OUTDATED",
					"Phiên đăng nhập này được tạo từ bản cũ. Vui lòng đăng xuất rồi đăng nhập lại.");
		}
		return UUID.fromString(jwt.getSubject());
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
	}

}
