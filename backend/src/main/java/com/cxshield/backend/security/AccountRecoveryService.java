package com.cxshield.backend.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.auth.AuthService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.security.RecoveryCodeRepository.RecoveryCodeRow;
import com.cxshield.backend.security.RecoveryCodeRepository.RecoveryUserRow;
import com.cxshield.backend.security.dto.SecurityDtos.RecoveryChannelResponse;
import com.cxshield.backend.security.dto.SecurityDtos.RecoveryVerifyResponse;

/**
 * D6-01 — tự khôi phục tài khoản khi quên mật khẩu.
 *
 * <p>
 * Backend gửi OTP 6 số (hết hạn 10 phút, tối đa 5 lần thử) tới email đăng ký, và qua SMS nếu
 * tài khoản có số điện thoại và nhà cung cấp SMS đã cấu hình. Xác thực thành công thì đặt lại
 * mật khẩu và thu hồi toàn bộ phiên cũ.
 * </p>
 */
@Service
public class AccountRecoveryService {

	private static final int CODE_TTL_MINUTES = 10;
	private static final int MAX_ATTEMPTS = 5;
	private static final int MAX_REQUESTS_PER_WINDOW = 3;
	private static final int REQUEST_WINDOW_MINUTES = 10;

	/**
	 * Một câu trả lời duy nhất cho mọi email: không cho biết tài khoản có tồn tại hay
	 * không, cũng không cho biết tài khoản có số điện thoại nhận SMS hay không.
	 */
	static final String GENERIC_MESSAGE = "Nếu tài khoản tồn tại, hướng dẫn khôi phục sẽ được gửi tới email đăng ký.";

	private final RecoveryCodeRepository repository;
	private final AuthService authService;
	private final RecoverySmsSender smsSender;
	private final RecoveryEmailSender emailSender;
	private final RecoveryRequestThrottle throttle;
	private final SecureRandom secureRandom;
	private final Clock clock;

	@Autowired
	public AccountRecoveryService(RecoveryCodeRepository repository, AuthService authService,
			RecoverySmsSender smsSender, RecoveryEmailSender emailSender, RecoveryRequestThrottle throttle) {
		this(repository, authService, smsSender, emailSender, throttle, new SecureRandom(), Clock.systemUTC());
	}

	AccountRecoveryService(RecoveryCodeRepository repository, AuthService authService,
			RecoverySmsSender smsSender, RecoveryEmailSender emailSender, SecureRandom secureRandom, Clock clock) {
		this(repository, authService, smsSender, emailSender, new RecoveryRequestThrottle(clock), secureRandom, clock);
	}

	AccountRecoveryService(RecoveryCodeRepository repository, AuthService authService,
			RecoverySmsSender smsSender, RecoveryEmailSender emailSender, RecoveryRequestThrottle throttle,
			SecureRandom secureRandom, Clock clock) {
		this.repository = repository;
		this.authService = authService;
		this.smsSender = smsSender;
		this.emailSender = emailSender;
		this.throttle = throttle;
		this.secureRandom = secureRandom;
		this.clock = clock;
	}

	public RecoveryChannelResponse requestCode(String rawEmail) {
		return requestCode(rawEmail, null);
	}

	public RecoveryChannelResponse requestCode(String rawEmail, String clientIp) {
		throttle.check(clientIp);
		String email = normalizeEmail(rawEmail);
		OffsetDateTime now = OffsetDateTime.now(clock);
		repository.findUserByEmail(email).ifPresent(user -> sendCode(user, now));
		// Luôn trả cùng một câu, cùng một kênh: không lộ email có thật hay không.
		return new RecoveryChannelResponse(true, "EMAIL", null, GENERIC_MESSAGE);
	}

	/**
	 * Gửi cùng một mã qua các kênh đang dùng được: SMS nếu tài khoản có số điện thoại, và email đăng ký.
	 * Vượt hạn mức thì bỏ qua im lặng: ném lỗi ở đây sẽ gián tiếp xác nhận email có thật.
	 */
	private void sendCode(RecoveryUserRow user, OffsetDateTime now) {
		boolean bySms = user.phone() != null && !user.phone().isBlank() && smsSender.isConfigured();
		boolean byEmail = user.email() != null && !user.email().isBlank() && emailSender.isConfigured();
		if (!bySms && !byEmail) {
			return;
		}
		if (repository.countCodesSince(user.id(), now.minusMinutes(REQUEST_WINDOW_MINUTES)) >= MAX_REQUESTS_PER_WINDOW) {
			return;
		}
		String code = generateCode();
		repository.insertCode(user.id(), bySms ? "SMS" : "EMAIL", hashCode(code), now.plusMinutes(CODE_TTL_MINUTES),
				now);
		if (byEmail) {
			emailSender.send(user.email(), "Mã khôi phục tài khoản Review Funnel",
					"Xin chào,\n\nMã khôi phục tài khoản của bạn là: " + code + "\nMã hết hạn sau " + CODE_TTL_MINUTES
							+ " phút và chỉ dùng được một lần.\n\nNếu bạn không yêu cầu đặt lại mật khẩu, hãy bỏ qua email này.");
		}
		if (bySms) {
			smsSender.send(user.phone(),
					"Ma khoi phuc Review Funnel: " + code + ". Ma het han sau " + CODE_TTL_MINUTES + " phut.");
		}
	}

	public RecoveryVerifyResponse verifyAndReset(String rawEmail, String rawCode, String newPassword) {
		String email = normalizeEmail(rawEmail);
		validatePassword(newPassword);
		RecoveryUserRow user = repository.findUserByEmail(email)
			.orElseThrow(() -> invalidCode());
		RecoveryCodeRow codeRow = repository.findLatestActive(user.id())
			.orElseThrow(() -> invalidCode());
		OffsetDateTime now = OffsetDateTime.now(clock);
		if (codeRow.expiresAt() != null && !now.isBefore(codeRow.expiresAt())) {
			throw invalidCode();
		}
		if (codeRow.attempts() >= MAX_ATTEMPTS) {
			throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
					"Mã đã bị khoá do nhập sai quá nhiều lần. Vui lòng yêu cầu mã mới.");
		}
		String normalizedCode = rawCode == null ? "" : rawCode.trim();
		if (!matchesHash(normalizedCode, codeRow.codeHash())) {
			repository.updateAttempts(codeRow.id(), codeRow.attempts() + 1);
			throw invalidCode();
		}
		repository.markConsumed(codeRow.id(), now);
		authService.updatePassword(user.id(), newPassword);
		repository.revokeAllSessions(user.id(), now);
		repository.markPasswordChanged(user.id(), now);
		return new RecoveryVerifyResponse(true);
	}

	private static ApiException invalidCode() {
		return ApiException.badRequest("INVALID_RECOVERY_CODE",
				"Mã xác thực không đúng hoặc đã hết hạn. Vui lòng yêu cầu mã mới.");
	}

	private static void validatePassword(String password) {
		// Cùng chính sách với form đổi mật khẩu (D6-01): 10 ký tự, có chữ hoa và chữ số.
		PasswordPolicyRules.validate(password);
	}

	private String generateCode() {
		return String.valueOf(100000 + secureRandom.nextInt(900000));
	}

	private String hashCode(String code) {
		byte[] salt = new byte[12];
		secureRandom.nextBytes(salt);
		String saltHex = HexFormat.of().formatHex(salt);
		return saltHex + ":" + sha256Hex(saltHex + ":" + code);
	}

	private static boolean matchesHash(String code, String storedHash) {
		if (storedHash == null) {
			return false;
		}
		int sep = storedHash.indexOf(':');
		if (sep <= 0) {
			return false;
		}
		String saltHex = storedHash.substring(0, sep);
		String expected = storedHash.substring(sep + 1);
		String actual = sha256Hex(saltHex + ":" + code);
		return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
				actual.getBytes(StandardCharsets.UTF_8));
	}

	private static String sha256Hex(String input) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static String normalizeEmail(String email) {
		return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
	}

	static String maskPhone(String phone) {
		return HttpRecoverySmsSender.maskPhone(phone);
	}

}
