package com.cxshield.backend.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.db.DatabaseException;
import com.cxshield.backend.security.PasswordPolicyRules;

/**
 * Đăng nhập, đăng ký, làm mới phiên và đăng xuất bằng email/mật khẩu do backend tự xử lý:
 * đọc/ghi {@code auth.users} bằng JDBC, so mật khẩu bằng bcrypt, cấp JWT bằng {@link JwtTokenService}.
 * Đăng nhập Google vẫn đi qua Supabase Auth.
 */
@Service
public class AuthService {

	private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

	/** Chặn dò mật khẩu: tối đa 10 lần sai cho một email trong 15 phút. */
	static final int MAX_FAILED_LOGINS = 10;

	static final Duration FAILED_LOGIN_WINDOW = Duration.ofMinutes(15);

	private final AuthUserRepository users;
	private final JwtTokenService tokens;
	private final PasswordEncoder passwordEncoder;
	private final Clock clock;

	/** Băm giả để vẫn chạy bcrypt khi email không tồn tại, thời gian phản hồi không lộ email nào có thật. */
	private final String dummyHash;

	private final Map<String, Deque<Instant>> failedLogins = new ConcurrentHashMap<>();

	@Autowired(required = false)
	private com.cxshield.backend.account.StaffService staffService;

	@Autowired
	public AuthService(AuthUserRepository users, JwtTokenService tokens) {
		this(users, tokens, new BCryptPasswordEncoder(), Clock.systemUTC());
	}

	AuthService(AuthUserRepository users, JwtTokenService tokens, PasswordEncoder passwordEncoder, Clock clock) {
		this.users = users;
		this.tokens = tokens;
		this.passwordEncoder = passwordEncoder;
		this.clock = clock;
		this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
	}

	public JwtTokenService.Tokens login(String rawEmail, String password) {
		requireEnabled();
		String email = normalizeEmail(rawEmail);
		checkNotLocked(email);
		AuthUserRepository.AuthUserRow user = users.findByEmail(email).orElse(null);
		String hash = user == null || user.encryptedPassword() == null || user.encryptedPassword().isBlank() ? null
				: user.encryptedPassword();
		boolean matches = password != null && passwordEncoder.matches(password, hash == null ? dummyHash : hash);
		if (user == null || hash == null || !matches) {
			// Tài khoản chỉ có Google (không có mật khẩu) cũng nhận cùng thông báo.
			recordFailure(email);
			throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email hoặc mật khẩu không đúng.");
		}
		if (user.bannedUntil() != null && user.bannedUntil().isAfter(OffsetDateTime.now(clock))) {
			throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED", "Tài khoản đang bị khoá.");
		}
		if (user.emailConfirmedAt() == null) {
			throw new ApiException(HttpStatus.FORBIDDEN, "EMAIL_NOT_CONFIRMED",
					"Email chưa được xác nhận. Vui lòng mở thư xác nhận rồi đăng nhập lại.");
		}
		failedLogins.remove(email);
		users.touchLastSignIn(user.id());
		return tokens.issue(user, UUID.randomUUID());
	}

	public JwtTokenService.Tokens register(String rawEmail, String password, String fullName) {
		requireEnabled();
		String email = normalizeEmail(rawEmail);
		if (!EMAIL.matcher(email).matches()) {
			throw ApiException.badRequest("INVALID_EMAIL", "Email không hợp lệ.");
		}
		PasswordPolicyRules.validate(password);
		if (users.findByEmail(email).isPresent()) {
			throw new ApiException(HttpStatus.CONFLICT, "EMAIL_EXISTS", "Email này đã được đăng ký.");
		}
		Map<String, Object> metadata = new LinkedHashMap<>();
		metadata.put("email", email);
		metadata.put("email_verified", true);
		if (fullName != null && !fullName.isBlank()) {
			metadata.put("full_name", fullName.trim());
		}
		UUID id = UUID.randomUUID();
		try {
			users.create(id, email, passwordEncoder.encode(password), metadata);
		}
		catch (DatabaseException ex) {
			if (ex.isUniqueViolation()) {
				throw new ApiException(HttpStatus.CONFLICT, "EMAIL_EXISTS", "Email này đã được đăng ký.");
			}
			throw ex;
		}
		AuthUserRepository.AuthUserRow created = users.findById(id)
			.orElseThrow(() -> new IllegalStateException("Không đọc lại được tài khoản vừa tạo " + id));
		if (staffService != null) {
			staffService.claimPendingInvitations(created.id(), created.email());
		}
		return tokens.issue(created, UUID.randomUUID());
	}

	/** Cấp access token mới từ refresh token; giữ nguyên {@code session_id} để phiên ở D6-03 không đổi. */
	public JwtTokenService.Tokens refresh(String refreshToken) {
		requireEnabled();
		Jwt jwt;
		try {
			jwt = tokens.decodeRefresh(refreshToken == null ? "" : refreshToken);
		}
		catch (JwtException ex) {
			throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN",
					"Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.");
		}
		String sessionId = jwt.getClaimAsString("session_id");
		if (sessionId == null || users.isSessionRevoked(sessionId)) {
			throw new ApiException(HttpStatus.UNAUTHORIZED, "SESSION_REVOKED",
					"Phiên đăng nhập đã bị đăng xuất từ thiết bị khác.");
		}
		AuthUserRepository.AuthUserRow user = users.findById(UUID.fromString(jwt.getSubject()))
			.orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN",
					"Tài khoản không còn tồn tại."));
		return tokens.issue(user, UUID.fromString(sessionId),
				"aal2".equals(jwt.getClaimAsString("aal")) ? "aal2" : "aal1", JwtTokenService.loginMethod(jwt));
	}

	/** Đăng xuất: thu hồi phiên để refresh token và access token của phiên này không dùng được nữa. */
	public void logout(UUID userId, String sessionId) {
		if (sessionId != null && !sessionId.isBlank() && users.isEnabled()) {
			users.revokeSession(userId, sessionId);
		}
	}

	/** Mật khẩu hiện tại có đúng không (dùng cho đổi mật khẩu ở D6-01). */
	public boolean verifyPassword(String rawEmail, String password) {
		if (!users.isEnabled() || rawEmail == null || password == null || password.isEmpty()) {
			return false;
		}
		return users.findByEmail(normalizeEmail(rawEmail))
			.map(AuthUserRepository.AuthUserRow::encryptedPassword)
			.filter(hash -> hash != null && !hash.isBlank())
			.map(hash -> passwordEncoder.matches(password, hash))
			.orElse(false);
	}

	/** Đặt mật khẩu mới (đổi mật khẩu D6-01, khôi phục bằng mã D6-01). */
	public void updatePassword(UUID userId, String newPassword) {
		requireEnabled();
		users.updatePassword(userId, passwordEncoder.encode(newPassword));
	}

	public boolean isEnabled() {
		return users.isEnabled();
	}

	private void checkNotLocked(String email) {
		Deque<Instant> attempts = failedLogins.get(email);
		if (attempts == null) {
			return;
		}
		synchronized (attempts) {
			Instant since = clock.instant().minus(FAILED_LOGIN_WINDOW);
			while (!attempts.isEmpty() && attempts.peekFirst().isBefore(since)) {
				attempts.pollFirst();
			}
			if (attempts.size() >= MAX_FAILED_LOGINS) {
				throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
						"Bạn đã nhập sai quá nhiều lần. Vui lòng thử lại sau 15 phút.");
			}
		}
	}

	private void recordFailure(String email) {
		Deque<Instant> attempts = failedLogins.computeIfAbsent(email, key -> new ArrayDeque<>());
		synchronized (attempts) {
			attempts.addLast(clock.instant());
		}
	}

	private void requireEnabled() {
		if (!users.isEnabled()) {
			throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_NOT_CONFIGURED",
					"Máy chủ chưa cấu hình kết nối cơ sở dữ liệu (DB_PASSWORD).");
		}
	}

	private static String normalizeEmail(String email) {
		return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
	}

}
