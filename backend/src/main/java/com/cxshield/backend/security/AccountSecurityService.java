package com.cxshield.backend.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.security.SecurityRepository.LoginSessionRow;
import com.cxshield.backend.security.SecurityRepository.SsoDomainRow;
import com.cxshield.backend.security.SecurityRepository.TwoFactorRow;
import com.cxshield.backend.security.dto.SecurityDtos.DomainPolicyCheckResponse;
import com.cxshield.backend.security.dto.SecurityDtos.LoginSessionItem;
import com.cxshield.backend.security.dto.SecurityDtos.LoginSessionsResponse;
import com.cxshield.backend.security.dto.SecurityDtos.RecoveryCodesResponse;
import com.cxshield.backend.security.dto.SecurityDtos.SsoDomainListResponse;
import com.cxshield.backend.security.dto.SecurityDtos.SsoDomainPolicyResponse;
import com.cxshield.backend.security.dto.SecurityDtos.SsoStatusResponse;
import com.cxshield.backend.security.dto.SecurityDtos.TwoFactorStatusResponse;
import com.cxshield.backend.security.dto.SecurityDtos.VerifyRecoveryCodeResponse;

@Service
public class AccountSecurityService {

	private static final Pattern DOMAIN_PATTERN = Pattern
		.compile("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)+$");
	private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
	private static final int RECOVERY_CODE_COUNT = 8;

	/**
	 * Nhãn thay thế khi không xác định được IP (proxy nội bộ, thiếu header). Đây không phải
	 * địa chỉ thật nên không được tính vào tập IP khác nhau (SCRUM-589).
	 */
	static final String UNKNOWN_IP = "Không rõ";

	private final SecurityRepository securityRepository;
	private final AccountRepository accountRepository;
	private final DnsTxtVerifier dnsTxtVerifier;
	private final boolean smokeMode;
	private final SecureRandom secureRandom;
	private final Clock clock;

	@Autowired
	public AccountSecurityService(SecurityRepository securityRepository, AccountRepository accountRepository,
			DnsTxtVerifier dnsTxtVerifier, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(securityRepository, accountRepository, dnsTxtVerifier,
				smokeTestMode != null && smokeTestMode.isEnabled(), new SecureRandom(), Clock.systemUTC());
	}

	AccountSecurityService(SecurityRepository securityRepository, AccountRepository accountRepository,
			DnsTxtVerifier dnsTxtVerifier, boolean smokeMode, SecureRandom secureRandom, Clock clock) {
		this.securityRepository = securityRepository;
		this.accountRepository = accountRepository;
		this.dnsTxtVerifier = dnsTxtVerifier;
		this.smokeMode = smokeMode;
		this.secureRandom = secureRandom;
		this.clock = clock;
	}

	// ---- E32.1: Two-Factor Authentication & Recovery Codes ----

	public TwoFactorStatusResponse getTwoFactorStatus(String token, UUID userId) {
		return securityRepository.findTwoFactorByUserId(token, userId)
			.map(row -> new TwoFactorStatusResponse(row.enabledAt() != null, row.method(),
					row.recoveryCodesHash() == null ? 0 : row.recoveryCodesHash().size(), row.enabledAt(),
					row.lastVerifiedAt()))
			.orElseGet(() -> new TwoFactorStatusResponse(false, "TOTP", 0, null, null));
	}

	/**
	 * Kiểm tra phiên hiện tại đã đủ mạnh để gọi API nghiệp vụ chưa.
	 * Tài khoản chưa bật 2FA luôn đạt; tài khoản đã bật cần AAL2 hoặc vừa xác thực mã dự phòng.
	 */
	public boolean isTwoFactorSatisfied(UUID userId, String assuranceLevel) {
		// JWT của Supabase luôn có aal; token test/legacy không có thì không thể xác định.
		if (assuranceLevel == null || assuranceLevel.isBlank()) {
			return true;
		}
		TwoFactorRow row = securityRepository.findTwoFactorForEnforcement(userId).orElse(null);
		if (row == null || row.enabledAt() == null) {
			return true;
		}
		if ("aal2".equalsIgnoreCase(assuranceLevel)) {
			return true;
		}
		OffsetDateTime lastVerified = row.lastVerifiedAt();
		return lastVerified != null && lastVerified.isAfter(OffsetDateTime.now(clock).minusMinutes(15));
	}

	public RecoveryCodesResponse enableTwoFactor(String token, UUID userId, String assuranceLevel) {
		if (!"aal2".equalsIgnoreCase(assuranceLevel)) {
			throw ApiException.badRequest("MFA_NOT_VERIFIED",
					"Vui lòng xác thực mã 6 số từ ứng dụng OTP trước khi bật xác thực hai lớp.");
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		List<String> plainCodes = generateRecoveryCodes();
		List<String> hashes = plainCodes.stream().map(this::hashCode).toList();
		// last_verified_at chỉ đánh dấu lần xác thực mã dự phòng gần nhất, không đặt khi bật 2FA.
		securityRepository.upsertTwoFactor(token, userId, "TOTP", hashes, now, null, now);
		return new RecoveryCodesResponse(plainCodes);
	}

	public RecoveryCodesResponse regenerateRecoveryCodes(String token, UUID userId, String assuranceLevel) {
		requireStrongAuth(token, userId, assuranceLevel);
		TwoFactorRow existing = securityRepository.findTwoFactorByUserId(token, userId)
			.filter(row -> row.enabledAt() != null)
			.orElseThrow(() -> new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "MFA_NOT_ENABLED",
					"Vui lòng bật xác thực hai lớp trước khi tạo mã dự phòng."));
		OffsetDateTime now = OffsetDateTime.now(clock);
		List<String> plainCodes = generateRecoveryCodes();
		List<String> hashes = plainCodes.stream().map(this::hashCode).toList();
		securityRepository.upsertTwoFactor(token, userId, existing.method(), hashes, existing.enabledAt(),
				existing.lastVerifiedAt(), now);
		return new RecoveryCodesResponse(plainCodes);
	}

	public VerifyRecoveryCodeResponse verifyRecoveryCode(String token, UUID userId, String rawCode) {
		TwoFactorRow existing = securityRepository.findTwoFactorByUserId(token, userId)
			.filter(row -> row.enabledAt() != null)
			.orElseThrow(() -> new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "MFA_NOT_ENABLED",
					"Tài khoản chưa bật xác thực hai lớp."));
		String normalized = normalizeRecoveryCode(rawCode);
		List<String> currentHashes = existing.recoveryCodesHash() == null ? List.of() : existing.recoveryCodesHash();
		int matchedIndex = -1;
		for (int i = 0; i < currentHashes.size(); i++) {
			if (matchesHash(normalized, currentHashes.get(i))) {
				matchedIndex = i;
				break;
			}
		}
		if (matchedIndex < 0) {
			throw ApiException.badRequest("INVALID_RECOVERY_CODE", "Mã dự phòng không đúng hoặc đã được sử dụng.");
		}
		List<String> remaining = new ArrayList<>(currentHashes);
		remaining.remove(matchedIndex);
		OffsetDateTime now = OffsetDateTime.now(clock);
		securityRepository.upsertTwoFactor(token, userId, existing.method(), remaining, existing.enabledAt(), now, now);
		return new VerifyRecoveryCodeResponse(true, remaining.size());
	}

	public TwoFactorStatusResponse disableTwoFactor(String token, UUID userId, String assuranceLevel) {
		requireStrongAuth(token, userId, assuranceLevel);
		OffsetDateTime now = OffsetDateTime.now(clock);
		securityRepository.upsertTwoFactor(token, userId, "TOTP", List.of(), null, null, now);
		return new TwoFactorStatusResponse(false, "TOTP", 0, null, null);
	}

	// ---- E32.2: Google OAuth Domain Policy ----

	public SsoDomainListResponse listSsoDomains(String token, UUID userId, UUID businessId) {
		requireBusinessMember(token, userId, businessId);
		List<SsoDomainRow> rows = securityRepository.findSsoDomainsByBusiness(token, businessId);
		boolean enforce = rows.stream().anyMatch(SsoDomainRow::enforceSso);
		return new SsoDomainListResponse(enforce, rows.stream().map(AccountSecurityService::toDomainDto).toList());
	}

	public SsoDomainPolicyResponse addSsoDomain(String token, UUID userId, UUID businessId, String rawDomain) {
		requireBusinessOwner(token, userId, businessId);
		String domain = normalizeDomain(rawDomain);
		boolean duplicate = securityRepository.findSsoDomainsByBusiness(token, businessId)
			.stream()
			.anyMatch(d -> d.allowedDomain().equalsIgnoreCase(domain));
		if (duplicate) {
			throw ApiException.conflict("DOMAIN_EXISTS", "Domain " + domain + " đã có trong danh sách.");
		}
		byte[] tokenBytes = new byte[12];
		secureRandom.nextBytes(tokenBytes);
		String verificationToken = "cx-shield-verify=" + HexFormat.of().formatHex(tokenBytes);
		SsoDomainRow inserted = securityRepository.insertSsoDomain(token, businessId, domain, verificationToken, userId,
				OffsetDateTime.now(clock));
		return toDomainDto(inserted);
	}

	public SsoDomainPolicyResponse verifySsoDomain(String token, UUID userId, UUID businessId, UUID policyId) {
		requireBusinessOwner(token, userId, businessId);
		SsoDomainRow policy = securityRepository.findSsoDomainById(token, businessId, policyId)
			.orElseThrow(() -> ApiException.notFound("DOMAIN_NOT_FOUND", "Không tìm thấy domain cần xác minh."));
		if ("VERIFIED".equals(policy.status())) {
			return toDomainDto(policy);
		}
		List<String> txtRecords = dnsTxtVerifier.lookupTxtRecords(policy.allowedDomain());
		boolean matched = (smokeMode && policy.allowedDomain().endsWith(".local"))
				|| txtRecords.stream().anyMatch(r -> r.contains(policy.verificationToken()));
		if (!matched) {
			throw ApiException.badRequest("DNS_TXT_NOT_FOUND",
					"Chưa tìm thấy bản ghi DNS TXT chứa \"" + policy.verificationToken() + "\" cho domain "
							+ policy.allowedDomain() + ".");
		}
		SsoDomainRow updated = securityRepository.markSsoDomainVerified(token, policyId, userId,
				OffsetDateTime.now(clock));
		return toDomainDto(updated);
	}

	public SsoDomainListResponse updateSsoEnforce(String token, UUID userId, UUID businessId, String email,
			boolean enforce) {
		requireBusinessOwner(token, userId, businessId);
		List<SsoDomainRow> rows = securityRepository.findSsoDomainsByBusiness(token, businessId);
		if (rows.isEmpty()) {
			throw ApiException.badRequest("NO_DOMAIN", "Cần thêm ít nhất một domain công ty trước khi bật chế độ này.");
		}
		if (enforce) {
			if (rows.stream().noneMatch(r -> "VERIFIED".equals(r.status()))) {
				throw ApiException.badRequest("NO_VERIFIED_DOMAIN",
						"Cần xác minh ít nhất một domain (DNS TXT) trước khi bắt buộc đăng nhập Google.");
			}
			String callerDomain = emailDomain(email);
			boolean callerAllowed = callerDomain != null && rows.stream()
				.anyMatch(r -> "VERIFIED".equals(r.status()) && callerDomain.equalsIgnoreCase(r.allowedDomain()));
			if (!callerAllowed) {
				throw ApiException.badRequest("OWNER_EMAIL_NOT_ALLOWED",
						"Email của bạn không thuộc domain đã xác minh. Hãy thêm và xác minh domain của chính bạn trước khi bật bắt buộc Google.");
			}
		}
		securityRepository.updateBusinessEnforceSso(token, businessId, enforce, userId, OffsetDateTime.now(clock));
		return listSsoDomains(token, userId, businessId);
	}

	private static String emailDomain(String email) {
		if (email == null || email.isBlank() || !email.contains("@")) {
			return null;
		}
		return email.substring(email.lastIndexOf('@') + 1).trim().toLowerCase(Locale.ROOT);
	}

	public void deleteSsoDomain(String token, UUID userId, UUID businessId, UUID policyId) {
		requireBusinessOwner(token, userId, businessId);
		securityRepository.findSsoDomainById(token, businessId, policyId)
			.orElseThrow(() -> ApiException.notFound("DOMAIN_NOT_FOUND", "Không tìm thấy domain cần xoá."));
		securityRepository.deleteSsoDomain(token, businessId, policyId);
	}

	public DomainPolicyCheckResponse checkDomainPolicy(String emailOrDomain) {
		if (emailOrDomain == null || emailOrDomain.isBlank()) {
			return new DomainPolicyCheckResponse(false, false, null);
		}
		String trimmed = emailOrDomain.trim().toLowerCase(Locale.ROOT);
		int atIdx = trimmed.lastIndexOf('@');
		String domain = atIdx >= 0 ? trimmed.substring(atIdx + 1) : trimmed;
		if (!DOMAIN_PATTERN.matcher(domain).matches()) {
			return new DomainPolicyCheckResponse(false, false, null);
		}
		List<SsoDomainRow> verified = securityRepository.findVerifiedPoliciesByDomain(domain);
		if (verified.isEmpty()) {
			return new DomainPolicyCheckResponse(false, false, null);
		}
		boolean googleRequired = verified.stream().anyMatch(SsoDomainRow::enforceSso);
		return new DomainPolicyCheckResponse(true, googleRequired, domain);
	}

	/**
	 * Kiểm tra phiên hiện tại có thỏa chính sách SSO của mọi cơ sở mà người dùng thuộc về.
	 * Dùng cho cả màn đăng nhập và bộ chặn API phía sau.
	 */
	public SsoStatusResponse getSsoStatus(String token, UUID userId, String email, String authProvider) {
		if (email == null || email.isBlank() || !email.contains("@")) {
			return new SsoStatusResponse(true, null, null);
		}
		String domain = email.substring(email.lastIndexOf('@') + 1).toLowerCase(Locale.ROOT);
		List<MembershipRow> memberships = accountRepository.findActiveMemberships(token, userId);
		for (MembershipRow membership : memberships) {
			List<SsoDomainRow> policies = securityRepository.findSsoDomainsByBusiness(token, membership.businessId());
			boolean enforce = policies.stream().anyMatch(SsoDomainRow::enforceSso);
			if (!enforce) {
				continue;
			}
			boolean domainAllowed = policies.stream()
				.anyMatch(p -> "VERIFIED".equals(p.status()) && domain.equalsIgnoreCase(p.allowedDomain()));
			if (!domainAllowed) {
				return new SsoStatusResponse(false,
						"Domain email " + domain + " không nằm trong danh sách domain được phép của cơ sở.", null);
			}
			if (!"google".equalsIgnoreCase(authProvider)) {
				return new SsoStatusResponse(false,
						"Cơ sở yêu cầu đăng nhập bằng Google Workspace. Vui lòng đăng xuất và đăng nhập lại bằng Google.",
						domain);
			}
		}
		return new SsoStatusResponse(true, null, null);
	}

	public boolean isSsoSatisfied(String token, UUID userId, String email, String authProvider) {
		return getSsoStatus(token, userId, email, authProvider).satisfied();
	}

	// ---- E32.3: Login Sessions & Devices ----

	public LoginSessionItem registerCurrentSession(String token, UUID userId, String authSessionId,
			String loginMethod, String userAgent, String ipAddress, String requestedDeviceName) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		if (authSessionId != null && !authSessionId.isBlank()) {
			LoginSessionRow existing = securityRepository.findSessionByAuthSessionId(token, userId, authSessionId)
				.orElse(null);
			if (existing != null) {
				if (existing.revokedAt() != null) {
					throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "SESSION_REVOKED",
							"Phiên đăng nhập này đã bị thu hồi từ thiết bị khác.");
				}
				LoginSessionRow touched = securityRepository.touchSession(token, existing.id(), loginMethod, now);
				return toSessionItem(touched, authSessionId);
			}
		}
		String deviceName = (requestedDeviceName != null && !requestedDeviceName.isBlank())
				? requestedDeviceName.trim()
				: parseDeviceName(userAgent);
		String maskedOrCleanIp = sanitizeIp(ipAddress);
		LoginSessionRow inserted = securityRepository.insertSession(token, userId, authSessionId, deviceName,
				userAgent, maskedOrCleanIp, loginMethod, now);
		return toSessionItem(inserted, authSessionId);
	}

	public LoginSessionsResponse listSessions(String token, UUID userId, String currentAuthSessionId) {
		List<LoginSessionRow> all = securityRepository.findSessionsByUser(token, userId);
		OffsetDateTime sevenDaysAgo = OffsetDateTime.now(clock).minusDays(7);

		List<LoginSessionItem> active = all.stream()
			.filter(row -> row.revokedAt() == null)
			.map(row -> toSessionItem(row, currentAuthSessionId))
			.toList();
		List<LoginSessionItem> history = all.stream()
			.filter(row -> row.createdAt() != null && !row.createdAt().isBefore(sevenDaysAgo))
			.map(row -> toSessionItem(row, currentAuthSessionId))
			.toList();

		// SCRUM-589: chỉ đếm địa chỉ IP thật. Nhãn "Không rõ" là fallback khi thiếu header
		// nên nếu tính vào đây sẽ luôn tạo cảnh báo giả khi vừa có một phiên không rõ IP.
		Set<String> distinctIps = new LinkedHashSet<>();
		for (LoginSessionItem item : active) {
			if (isKnownIp(item.ipAddress())) {
				distinctIps.add(item.ipAddress().trim());
			}
		}
		String anomalyWarning = distinctIps.size() >= 2
				? "Phát hiện đăng nhập từ nhiều địa chỉ IP khác nhau (" + String.join(", ", distinctIps)
						+ "). Nếu không phải bạn, hãy thu hồi phiên lạ và đổi mật khẩu."
				: null;
		return new LoginSessionsResponse(active, history, anomalyWarning);
	}

	public void revokeSession(String token, UUID userId, UUID sessionId, String currentAuthSessionId,
			String assuranceLevel) {
		requireStrongAuth(token, userId, assuranceLevel);
		List<LoginSessionRow> all = securityRepository.findSessionsByUser(token, userId);
		LoginSessionRow target = all.stream()
			.filter(row -> sessionId.equals(row.id()))
			.findFirst()
			.orElseThrow(() -> ApiException.notFound("SESSION_NOT_FOUND", "Không tìm thấy phiên đăng nhập."));
		if (currentAuthSessionId != null && currentAuthSessionId.equals(target.authSessionId())) {
			throw ApiException.badRequest("CANNOT_REVOKE_CURRENT",
					"Không thể thu hồi thiết bị đang dùng tại đây. Hãy dùng nút Đăng xuất.");
		}
		securityRepository.revokeSession(token, userId, sessionId, target.authSessionId(), OffsetDateTime.now(clock));
	}

	public void revokeOtherSessions(String token, UUID userId, String currentAuthSessionId,
			String assuranceLevel) {
		requireStrongAuth(token, userId, assuranceLevel);
		// SCRUM-590: thiếu session_id thì không xác định được phiên nào đang dùng. Nếu vẫn
		// chạy tiếp, repository sẽ coi như "không có phiên hiện tại" và thu hồi sạch 100%
		// phiên — kể cả phiên đang thao tác. Từ chối giống guard CANNOT_REVOKE_CURRENT.
		if (currentAuthSessionId == null || currentAuthSessionId.isBlank()) {
			throw ApiException.badRequest("MISSING_SESSION_ID",
					"Không xác định được phiên đang dùng nên không thể thu hồi các phiên khác. Vui lòng đăng nhập lại.");
		}
		securityRepository.revokeOtherSessions(token, userId, currentAuthSessionId, OffsetDateTime.now(clock));
	}

	/**
	 * Thao tác nhạy cảm khi tài khoản đã bật 2FA phải có AAL2 hoặc vừa xác thực mã dự phòng
	 * trong 15 phút (verifyRecoveryCode cập nhật last_verified_at).
	 */
	private void requireStrongAuth(String token, UUID userId, String assuranceLevel) {
		if (!isTwoFactorSatisfied(userId, assuranceLevel)) {
			throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "MFA_REQUIRED",
					"Vui lòng xác thực 2FA trước khi thực hiện thao tác bảo mật này.");
		}
	}

	// ---- Helpers ----

	private void requireBusinessMember(String token, UUID userId, UUID businessId) {
		boolean member = accountRepository.findActiveMemberships(token, userId)
			.stream()
			.anyMatch(m -> businessId.equals(m.businessId()));
		if (!member) {
			throw ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở.");
		}
	}

	private void requireBusinessOwner(String token, UUID userId, UUID businessId) {
		List<MembershipRow> memberships = accountRepository.findActiveMemberships(token, userId);
		MembershipRow membership = memberships.stream()
			.filter(m -> businessId.equals(m.businessId()))
			.findFirst()
			.orElseThrow(() -> ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở."));
		if (!"OWNER".equalsIgnoreCase(membership.roleName())) {
			throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "FORBIDDEN",
					"Chỉ chủ cơ sở mới được thay đổi chính sách bảo mật doanh nghiệp.");
		}
	}

	static String normalizeDomain(String rawDomain) {
		if (rawDomain == null || rawDomain.isBlank()) {
			throw ApiException.badRequest("INVALID_DOMAIN", "Vui lòng nhập domain hợp lệ (ví dụ: nhakhoa.vn).");
		}
		String domain = rawDomain.trim().toLowerCase(Locale.ROOT);
		if (domain.startsWith("http://") || domain.startsWith("https://")) {
			domain = domain.replaceFirst("^https?://", "");
		}
		int slash = domain.indexOf('/');
		if (slash >= 0) {
			domain = domain.substring(0, slash);
		}
		if (domain.startsWith("@")) {
			domain = domain.substring(1);
		}
		if (!DOMAIN_PATTERN.matcher(domain).matches()) {
			throw ApiException.badRequest("INVALID_DOMAIN", "Domain không đúng định dạng (ví dụ: nhakhoa.vn).");
		}
		return domain;
	}

	static String parseDeviceName(String userAgent) {
		if (userAgent == null || userAgent.isBlank()) {
			return "Trình duyệt web";
		}
		String ua = userAgent.toLowerCase(Locale.ROOT);
		String browser = ua.contains("edg/") ? "Edge"
				: ua.contains("chrome/") && !ua.contains("edg/") ? "Chrome"
						: ua.contains("firefox/") ? "Firefox"
								: ua.contains("safari/") && !ua.contains("chrome/") ? "Safari"
										: ua.contains("dart") ? "Ứng dụng di động" : "Trình duyệt";
		String os = ua.contains("iphone") || ua.contains("ipad") ? "iOS"
				: ua.contains("android") ? "Android"
						: ua.contains("windows") ? "Windows"
								: ua.contains("mac os") || ua.contains("macintosh") ? "macOS"
										: ua.contains("linux") ? "Linux" : "Thiết bị";
		return browser + " · " + os;
	}

	private static String sanitizeIp(String ip) {
		if (ip == null || ip.isBlank()) {
			return UNKNOWN_IP;
		}
		int comma = ip.indexOf(',');
		return (comma > 0 ? ip.substring(0, comma) : ip).trim();
	}

	/**
	 * SCRUM-589: IP chỉ được coi là "biết" khi có giá trị thật, khác nhãn fallback
	 * {@link #UNKNOWN_IP}. Dùng cho cảnh báo đa IP để tránh báo động giả trên UI D6-03.
	 */
	static boolean isKnownIp(String ip) {
		if (ip == null || ip.isBlank()) {
			return false;
		}
		return !UNKNOWN_IP.equalsIgnoreCase(ip.trim());
	}

	private List<String> generateRecoveryCodes() {
		List<String> codes = new ArrayList<>(RECOVERY_CODE_COUNT);
		for (int i = 0; i < RECOVERY_CODE_COUNT; i++) {
			StringBuilder sb = new StringBuilder(9);
			for (int j = 0; j < 8; j++) {
				if (j == 4) {
					sb.append('-');
				}
				sb.append(CODE_ALPHABET.charAt(secureRandom.nextInt(CODE_ALPHABET.length())));
			}
			codes.add(sb.toString());
		}
		return codes;
	}

	private String hashCode(String code) {
		byte[] salt = new byte[12];
		secureRandom.nextBytes(salt);
		String saltHex = HexFormat.of().formatHex(salt);
		String digest = sha256Hex(saltHex + ":" + normalizeRecoveryCode(code));
		return saltHex + ":" + digest;
	}

	private static boolean matchesHash(String normalizedCode, String storedHash) {
		if (storedHash == null) {
			return false;
		}
		int sep = storedHash.indexOf(':');
		if (sep <= 0) {
			return false;
		}
		String saltHex = storedHash.substring(0, sep);
		String expectedHex = storedHash.substring(sep + 1);
		String actualHex = sha256Hex(saltHex + ":" + normalizedCode);
		return MessageDigest.isEqual(expectedHex.getBytes(StandardCharsets.UTF_8),
				actualHex.getBytes(StandardCharsets.UTF_8));
	}

	private static String normalizeRecoveryCode(String raw) {
		return raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT).replace("-", "").replace(" ", "");
	}

	private static String sha256Hex(String input) {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static SsoDomainPolicyResponse toDomainDto(SsoDomainRow row) {
		return new SsoDomainPolicyResponse(row.id(), row.businessId(), row.provider(), row.allowedDomain(),
				row.enforceSso(), row.verificationToken(), row.status(), row.verifiedAt(), row.updatedAt(),
				row.verifiedBy());
	}

	private static LoginSessionItem toSessionItem(LoginSessionRow row, String currentAuthSessionId) {
		boolean isCurrent = currentAuthSessionId != null && currentAuthSessionId.equals(row.authSessionId());
		return new LoginSessionItem(row.id(), row.deviceName(), row.ipAddress(), row.loginMethod(), row.createdAt(),
				row.lastSeenAt(), row.revokedAt(), isCurrent);
	}

}
