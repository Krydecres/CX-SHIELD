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

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.security.RecoveryCodeRepository.RecoveryCodeRow;
import com.cxshield.backend.security.RecoveryCodeRepository.RecoveryUserRow;
import com.cxshield.backend.security.dto.SecurityDtos.RecoveryChannelResponse;
import com.cxshield.backend.security.dto.SecurityDtos.RecoveryVerifyResponse;

/**
 * D6-01 — tự khôi phục tài khoản khi quên mật khẩu.
 *
 * <p>
 * Nếu tài khoản có số điện thoại và nhà cung cấp SMS đã cấu hình, backend gửi OTP 6 số
 * (hết hạn 10 phút, tối đa 5 lần thử). Xác thực thành công thì đặt lại mật khẩu qua GoTrue
 * Admin API và thu hồi toàn bộ phiên cũ. Không có SMS thì trả về kênh {@code EMAIL} để
 * frontend dùng luồng email của Supabase.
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
	private final SupabaseAuthAdminClient authAdmin;
	private final RecoverySmsSender smsSender;
	private final RecoveryRequestThrottle throttle;
	private final SecureRandom secureRandom;
	private final Clock clock;

	@Autowired
	public AccountRecoveryService(RecoveryCodeRepository repository, SupabaseAuthAdminClient authAdmin,
			RecoverySmsSender smsSender, RecoveryRequestThrottle throttle) {
		this(repository, authAdmin, smsSender, throttle, new SecureRandom(), Clock.systemUTC());
	}

	AccountRecoveryService(RecoveryCodeRepository repository, SupabaseAuthAdminClient authAdmin,
			RecoverySmsSender smsSender, SecureRandom secureRandom, Clock clock) {
		this(repository, authAdmin, smsSender, new RecoveryRequestThrottle(clock), secureRandom, clock);
	}

	AccountRecoveryService(RecoveryCodeRepository repository, SupabaseAuthAdminClient authAdmin,
			RecoverySmsSender smsSender, RecoveryRequestThrottle throttle, SecureRandom secureRandom, Clock clock) {
		this.repository = repository;
		this.authAdmin = authAdmin;
		this.smsSender = smsSender;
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
		repository.findUserByEmail(email).ifPresent(user -> sendSmsIfPossible(user, now));
		// Luôn trả cùng một câu, cùng một kênh: không lộ email có thật hay không.
		return new RecoveryChannelResponse(true, "EMAIL", null, GENERIC_MESSAGE);
	}

	/**
	 * Gửi OTP qua SMS nếu tài khoản có số điện thoại và nhà cung cấp đã cấu hình.
	 * Vượt hạn mức thì bỏ qua im lặng: ném lỗi ở đây sẽ gián tiếp xác nhận email có thật.
	 */
	private void sendSmsIfPossible(RecoveryUserRow user, OffsetDateTime now) {
		if (user.phone() == null || user.phone().isBlank() || !smsSender.isConfigured()) {
			return;
		}
		if (repository.countCodesSince(user.id(), now.minusMinutes(REQUEST_WINDOW_MINUTES)) >= MAX_REQUESTS_PER_WINDOW) {
			return;
		}
		String code = generateCode();
		repository.insertCode(user.id(), "SMS", hashCode(code), now.plusMinutes(CODE_TTL_MINUTES), now);
		smsSender.send(user.phone(),
				"Ma khoi phuc Review Funnel: " + code + ". Ma het han sau " + CODE_TTL_MINUTES + " phut.");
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
		authAdmin.updatePassword(user.id(), newPassword);
		repository.revokeAllSessions(user.id(), now);
		repository.markPasswordChanged(user.id(), now);
		return new RecoveryVerifyResponse(true);
	}

	private static ApiException invalidCode() {
		return ApiException.badRequest("INVALID_RECOVERY_CODE",
				"Mã xác thực không đúng hoặc đã hết hạn. Vui lòng yêu cầu mã mới.");
	}

	private static void validatePassword(String password) {
		if (password == null || password.length() < 8 || password.length() > 72) {
			throw ApiException.badRequest("WEAK_PASSWORD", "Mật khẩu mới phải từ 8 đến 72 ký tự.");
		}
		boolean hasLetter = password.chars().anyMatch(Character::isLetter);
		boolean hasDigit = password.chars().anyMatch(Character::isDigit);
		if (!hasLetter || !hasDigit) {
			throw ApiException.badRequest("WEAK_PASSWORD", "Mật khẩu mới cần có cả chữ và số.");
		}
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
