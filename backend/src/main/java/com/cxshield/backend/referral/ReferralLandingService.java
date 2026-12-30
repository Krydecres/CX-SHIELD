package com.cxshield.backend.referral;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.referral.ReferralLandingDtos.ClaimReferralVoucherRequest;
import com.cxshield.backend.referral.ReferralLandingDtos.ClaimReferralVoucherResponse;
import com.cxshield.backend.referral.ReferralLandingDtos.ReferralLandingResponse;
import com.cxshield.backend.referral.ReferralLandingRepository.ReferralClickRow;
import com.cxshield.backend.referral.ReferralLandingRepository.ReferralDetailRow;
import com.cxshield.backend.referral.ReferralLandingRepository.RewardSummaryRow;

/**
 * SCRUM-294 (E25.2 / M2-04): Xử lý mở trang Landing Page giới thiệu và phát hành voucher khách mới.
 */
@Service
public class ReferralLandingService {

	private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ReferralLandingService.class);
	private static final Pattern VN_PHONE_PATTERN = Pattern.compile("^(0|\\+84)(3|5|7|8|9)[0-9]{8}$");
	private static final String VOUCHER_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
	private static final int DEFAULT_EXPIRY_DAYS = 30;
	private static final String DEFAULT_REWARD_NAME = "Ưu đãi chào mừng khách mới giảm 15%";
	private static final String DEFAULT_REWARD_TYPE = "DISCOUNT_PERCENT";
	private static final int DEFAULT_REWARD_VALUE = 15;

	private final ReferralLandingRepository repository;
	private final Clock clock;
	private final SecureRandom random = new SecureRandom();

	@Autowired
	public ReferralLandingService(ReferralLandingRepository repository) {
		this(repository, Clock.systemUTC());
	}

	ReferralLandingService(ReferralLandingRepository repository, Clock clock) {
		this.repository = repository;
		this.clock = clock;
	}

	/**
	 * Mở trang nhận quà theo mã giới thiệu: ghi nhận 1 lượt click vào referral_clicks và trả thông tin ưu đãi.
	 */
	public ReferralLandingResponse openLanding(String code, String clientIp, String userAgent) {
		String normalizedCode = requireCode(code);
		ReferralDetailRow referral = repository.findReferralByCode(normalizedCode)
			.orElseThrow(() -> ApiException.notFound("REFERRAL_NOT_FOUND",
					"Liên kết giới thiệu không tồn tại hoặc đã hết hạn."));

		Instant now = Instant.now(clock);
		repository.insertClick(new ReferralClickRow(UUID.randomUUID(), referral.id(), referral.businessId(),
				referral.branchId(), trimLimit(clientIp, 128), trimLimit(userAgent, 300), null, null, null, null, now,
				null));

		RewardSummaryRow reward = repository.findWelcomeReward(referral.businessId()).orElse(null);
		List<ReferralClickRow> clicks = repository.findClicksByReferral(referral.id());
		long totalClicks = clicks.size();
		long totalClaims = clicks.stream().filter(c -> c.convertedAt() != null).count();

		return new ReferralLandingResponse(
				referral.id(),
				referral.code(),
				referral.businessId(),
				defaultText(referral.businessName(), "CX-SHIELD Partner"),
				referral.branchName(),
				defaultText(referral.primaryColor(), "#1E3A8A"),
				referral.logoUrl(),
				maskReferrerName(referral.referrerName()),
				reward != null ? defaultText(reward.name(), DEFAULT_REWARD_NAME) : DEFAULT_REWARD_NAME,
				reward != null ? reward.description() : "Áp dụng cho lần trải nghiệm đầu tiên qua lời mời bạn bè.",
				reward != null ? defaultText(reward.type(), DEFAULT_REWARD_TYPE) : DEFAULT_REWARD_TYPE,
				reward != null && reward.value() != null ? reward.value() : DEFAULT_REWARD_VALUE,
				defaultText(referral.status(), "PENDING"),
				totalClicks,
				totalClaims);
	}

	/**
	 * Người được giới thiệu nhập số điện thoại để nhận voucher khách mới (chống tự giới thiệu & chống nhận trùng).
	 */
	public ClaimReferralVoucherResponse claimVoucher(String code, ClaimReferralVoucherRequest request,
			String clientIp, String userAgent) {
		String normalizedCode = requireCode(code);
		if (request == null) {
			throw ApiException.badRequest("REQUEST_REQUIRED", "Vui lòng nhập số điện thoại để nhận ưu đãi.");
		}
		String phone = normalizePhone(request.refereePhone());
		String refereeName = trimLimit(request.refereeName(), 100);

		ReferralDetailRow referral = repository.findReferralByCode(normalizedCode)
			.orElseThrow(() -> ApiException.notFound("REFERRAL_NOT_FOUND",
					"Liên kết giới thiệu không tồn tại hoặc đã hết hạn."));

		if (referral.referrerPhone() != null && !referral.referrerPhone().isBlank()) {
			String referrerPhone = referral.referrerPhone().trim().replaceAll("[\\s.-]", "");
			if (sameVnPhone(referrerPhone, phone)) {
				throw ApiException.unprocessable("SELF_REFERRAL_NOT_ALLOWED",
						"Bạn không thể dùng chính số điện thoại của người giới thiệu để nhận ưu đãi khách mới.");
			}
		}

		RewardSummaryRow reward = repository.findWelcomeReward(referral.businessId()).orElse(null);
		String rewardName = reward != null ? defaultText(reward.name(), DEFAULT_REWARD_NAME) : DEFAULT_REWARD_NAME;
		String rewardType = reward != null ? defaultText(reward.type(), DEFAULT_REWARD_TYPE) : DEFAULT_REWARD_TYPE;
		int rewardValue = reward != null && reward.value() != null ? reward.value() : DEFAULT_REWARD_VALUE;
		int expiryDays = reward != null && reward.expiryDays() != null && reward.expiryDays() > 0
				? reward.expiryDays()
				: DEFAULT_EXPIRY_DAYS;
		String businessName = defaultText(referral.businessName(), "CX-SHIELD Partner");

		Optional<ReferralClickRow> existing = repository.findExistingClaim(referral.id(), phone);
		if (existing.isPresent()) {
			ReferralClickRow claimed = existing.get();
			Instant expiresAt = claimed.convertedAt().plus(expiryDays, ChronoUnit.DAYS);
			return new ClaimReferralVoucherResponse(
					referral.id(),
					referral.code(),
					claimed.voucherId(),
					claimed.voucherCode(),
					rewardName,
					rewardType,
					rewardValue,
					businessName,
					expiresAt,
					true,
					"Số điện thoại này đã nhận voucher từ liên kết giới thiệu này. Dưới đây là mã ưu đãi của bạn.");
		}

		Instant now = Instant.now(clock);
		Instant expiresAt = now.plus(expiryDays, ChronoUnit.DAYS);
		UUID voucherId = UUID.randomUUID();
		String voucherCode = generateVoucherCode();

		repository.tryInsertVoucher(voucherId, referral.businessId(), reward != null ? reward.id() : null,
				voucherCode, expiresAt, phone, refereeName);
		repository.insertClick(new ReferralClickRow(UUID.randomUUID(), referral.id(), referral.businessId(),
				referral.branchId(), trimLimit(clientIp, 128), trimLimit(userAgent, 300), phone, refereeName,
				voucherId, voucherCode, now, now));
		repository.markReferralConverted(referral.id(), voucherId, now);

		return new ClaimReferralVoucherResponse(
				referral.id(),
				referral.code(),
				voucherId,
				voucherCode,
				rewardName,
				rewardType,
				rewardValue,
				businessName,
				expiresAt,
				false,
				"Chúc mừng! Bạn đã nhận thành công voucher ưu đãi khách mới.");
	}

	/**
	 * Khách mở khảo sát bằng link giới thiệu /s/{mã QR}?ref={mã}: ghi một lượt bấm. Id lượt bấm chính là id
	 * phiên khảo sát để {@link #convertSurveyVisit} tìm lại được. Lỗi ở đây không được chặn khảo sát.
	 */
	public void recordSurveyVisit(String code, UUID sessionId, String clientIp, String userAgent) {
		if (code == null || code.isBlank() || sessionId == null) {
			return;
		}
		try {
			repository.findReferralByCode(requireCode(code))
				.ifPresent(referral -> repository.insertSurveyVisit(new ReferralClickRow(sessionId, referral.id(),
						referral.businessId(), referral.branchId(), trimLimit(clientIp, 128), trimLimit(userAgent, 300),
						null, null, null, null, Instant.now(clock), null)));
		}
		catch (RuntimeException ex) {
			log.warn("Không ghi được lượt giới thiệu cho phiên {}: {}", sessionId, ex.getMessage());
		}
	}

	/** Khách đến từ link giới thiệu đã hoàn tất khảo sát và được cấp quà. */
	public void convertSurveyVisit(UUID sessionId, String voucherCode) {
		if (sessionId == null || voucherCode == null || voucherCode.isBlank()) {
			return;
		}
		try {
			repository.convertSurveyVisit(sessionId, voucherCode, Instant.now(clock));
		}
		catch (RuntimeException ex) {
			log.warn("Không ghi được chuyển đổi giới thiệu cho phiên {}: {}", sessionId, ex.getMessage());
		}
	}

	private String generateVoucherCode() {
		StringBuilder sb = new StringBuilder("REF-");
		for (int i = 0; i < 6; i++) {
			sb.append(VOUCHER_ALPHABET.charAt(random.nextInt(VOUCHER_ALPHABET.length())));
		}
		return sb.toString();
	}

	private static String requireCode(String code) {
		if (code == null || code.isBlank()) {
			throw ApiException.badRequest("REFERRAL_CODE_REQUIRED", "Mã giới thiệu không được để trống.");
		}
		String trimmed = code.trim().toUpperCase(Locale.ROOT);
		if (trimmed.length() > 32 || !trimmed.matches("^[A-Z0-9_-]+$")) {
			throw ApiException.unprocessable("INVALID_REFERRAL_CODE", "Mã giới thiệu không đúng định dạng.");
		}
		return trimmed;
	}

	private static String normalizePhone(String raw) {
		if (raw == null || raw.isBlank()) {
			throw ApiException.unprocessable("PHONE_REQUIRED", "Vui lòng nhập số điện thoại để nhận voucher.");
		}
		String sanitized = raw.trim().replaceAll("[\\s.-]", "");
		if (!VN_PHONE_PATTERN.matcher(sanitized).matches()) {
			throw ApiException.unprocessable("INVALID_PHONE",
					"Số điện thoại không đúng định dạng Việt Nam (ví dụ: 0901234567 hoặc +84901234567).");
		}
		return sanitized.startsWith("+84") ? "0" + sanitized.substring(3) : sanitized;
	}

	private static boolean sameVnPhone(String a, String b) {
		String normA = a.startsWith("+84") ? "0" + a.substring(3) : a;
		String normB = b.startsWith("+84") ? "0" + b.substring(3) : b;
		return normA.equals(normB);
	}

	private static String maskReferrerName(String name) {
		if (name == null || name.isBlank()) {
			return "Một người bạn của bạn";
		}
		return name.trim();
	}

	private static String defaultText(String value, String fallback) {
		return value == null || value.isBlank() ? fallback : value.trim();
	}

	private static String trimLimit(String value, int maxLen) {
		if (value == null || value.isBlank()) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
	}
}
