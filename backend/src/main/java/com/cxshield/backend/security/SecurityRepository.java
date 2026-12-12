package com.cxshield.backend.security;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Kho dữ liệu bảo mật tài khoản (EPIC 32): 2FA, SSO domain policy và phiên đăng nhập.
 */
@Repository
public class SecurityRepository {

	private static final String TWO_FACTOR_SELECT = "select id, user_id, method, recovery_codes_hash, enabled_at, "
			+ "last_verified_at, created_at, updated_at from two_factor_settings";
	private static final String SSO_DOMAIN_SELECT = "select id, business_id, provider, allowed_domain, enforce_sso, "
			+ "verification_token, status, verified_at, updated_by, verified_by, created_at, updated_at "
			+ "from sso_domain_policies";
	private static final String SESSION_SELECT = "select id, user_id, auth_session_id, device_name, user_agent, ip_address, "
			+ "login_method, created_at, last_seen_at, revoked_at, revoked_by from login_sessions";
	private static final Duration REVOKED_CACHE_TTL = Duration.ofMinutes(10);
	private static final Duration ACTIVE_CACHE_TTL = Duration.ofSeconds(30);

	private final Db db;
	private final boolean smokeMode;

	private final Map<UUID, TwoFactorRow> twoFactorStore = new ConcurrentHashMap<>();
	private final Map<UUID, SsoDomainRow> ssoDomainStore = new ConcurrentHashMap<>();
	private final Map<UUID, LoginSessionRow> sessionStore = new ConcurrentHashMap<>();
	private final Map<String, RevocationCacheEntry> revocationCache = new ConcurrentHashMap<>();
	private final Map<UUID, OffsetDateTime> passwordChangedStore = new ConcurrentHashMap<>();

	public SecurityRepository() {
		this(null, true);
	}

	@Autowired
	public SecurityRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	SecurityRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null;
	}

	private boolean serviceEnabled() {
		return db != null && db.isEnabled();
	}

	// ---- Two Factor Settings ----

	public Optional<TwoFactorRow> findTwoFactorByUserId(String token, UUID userId) {
		if (smokeMode) {
			return Optional.ofNullable(twoFactorStore.get(userId));
		}
		return db.one(db.user(token), TwoFactorRow.class, TWO_FACTOR_SELECT + " where user_id = ?", userId);
	}

	/**
	 * Đọc trạng thái 2FA bằng service role để interceptor không phụ thuộc token người dùng.
	 * Smoke/test không có admin client thì trả rỗng (coi như chưa bật 2FA).
	 */
	public Optional<TwoFactorRow> findTwoFactorForEnforcement(UUID userId) {
		if (smokeMode) {
			return Optional.ofNullable(twoFactorStore.get(userId));
		}
		if (!serviceEnabled()) {
			return Optional.empty();
		}
		return db.one(db.service(), TwoFactorRow.class, TWO_FACTOR_SELECT + " where user_id = ?", userId);
	}

	public TwoFactorRow upsertTwoFactor(String token, UUID userId, String method, List<String> recoveryHashes,
			OffsetDateTime enabledAt, OffsetDateTime lastVerifiedAt, OffsetDateTime now) {
		if (smokeMode) {
			TwoFactorRow existing = twoFactorStore.get(userId);
			UUID id = existing != null ? existing.id() : UUID.randomUUID();
			OffsetDateTime createdAt = existing != null ? existing.createdAt() : now;
			TwoFactorRow row = new TwoFactorRow(id, userId, method, List.copyOf(recoveryHashes), enabledAt,
					lastVerifiedAt, createdAt, now);
			twoFactorStore.put(userId, row);
			return row;
		}
		Optional<TwoFactorRow> existing = findTwoFactorByUserId(token, userId);
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("method", method);
		body.put("recovery_codes_hash", recoveryHashes);
		body.put("enabled_at", enabledAt != null ? enabledAt.toString() : null);
		body.put("last_verified_at", lastVerifiedAt != null ? lastVerifiedAt.toString() : null);
		body.put("updated_at", now.toString());
		if (existing.isPresent()) {
			if (serviceEnabled()) {
				db.updateColumns(db.service(), "two_factor_settings", body, "user_id = ?", userId);
				return findTwoFactorByUserId(token, userId)
					.orElseThrow(() -> new IllegalStateException("Không đọc lại được cấu hình 2FA sau khi cập nhật."));
			}
			return db.updateColumnsReturning(db.user(token), TwoFactorRow.class, "two_factor_settings", body,
					"user_id = ?", userId)
				.getFirst();
		}
		body.put("id", UUID.randomUUID());
		body.put("user_id", userId);
		body.put("created_at", now.toString());
		if (serviceEnabled()) {
			return db.insertReturning(db.service(), TwoFactorRow.class, "two_factor_settings", body).orElseThrow();
		}
		return db.insertReturning(db.user(token), TwoFactorRow.class, "two_factor_settings", body).orElseThrow();
	}

	// ---- Password policy ----

	public Optional<UserSecurityRow> findUserSecurity(String token, UUID userId) {
		if (smokeMode) {
			return Optional.of(new UserSecurityRow(userId, passwordChangedStore.get(userId), null));
		}
		try {
			return db.one(db.user(token), UserSecurityRow.class,
					"select id, password_changed_at, created_at from users where id = ?", userId);
		}
		catch (com.cxshield.backend.db.DatabaseException ex) {
			// Chưa chạy migration thêm cột password_changed_at: trả rỗng để không chặn trang.
			if ("42703".equals(ex.getCode())) {
				return Optional.empty();
			}
			throw ex;
		}
	}

	public void markPasswordChanged(UUID userId, OffsetDateTime now) {
		if (smokeMode) {
			passwordChangedStore.put(userId, now);
			return;
		}
		if (!serviceEnabled()) {
			throw new IllegalStateException("DB_PASSWORD (kết nối JDBC) chưa được cấu hình.");
		}
		try {
			db.update(db.service(), "update users set password_changed_at = ?, updated_at = ? where id = ?", now, now,
					userId);
		}
		catch (com.cxshield.backend.db.DatabaseException ex) {
			// Chưa migrate thì bỏ qua; mật khẩu vẫn đã được đổi.
			if (!"42703".equals(ex.getCode())) {
				throw ex;
			}
		}
	}

	// ---- SSO Domain Policies ----

	public List<SsoDomainRow> findSsoDomainsByBusiness(String token, UUID businessId) {
		if (smokeMode) {
			return ssoDomainStore.values()
				.stream()
				.filter(r -> businessId.equals(r.businessId()))
				.sorted(Comparator.comparing(SsoDomainRow::createdAt))
				.toList();
		}
		return db.list(db.user(token), SsoDomainRow.class, SSO_DOMAIN_SELECT + " where business_id = ? order by created_at",
				businessId);
	}

	public Optional<SsoDomainRow> findSsoDomainById(String token, UUID businessId, UUID policyId) {
		if (smokeMode) {
			SsoDomainRow row = ssoDomainStore.get(policyId);
			if (row != null && businessId.equals(row.businessId())) {
				return Optional.of(row);
			}
			return Optional.empty();
		}
		return db.one(db.user(token), SsoDomainRow.class, SSO_DOMAIN_SELECT + " where id = ? and business_id = ?",
				policyId, businessId);
	}

	public List<SsoDomainRow> findVerifiedPoliciesByDomain(String domain) {
		if (smokeMode) {
			return ssoDomainStore.values()
				.stream()
				.filter(r -> domain.equalsIgnoreCase(r.allowedDomain()) && "VERIFIED".equals(r.status()))
				.toList();
		}
		if (!serviceEnabled()) {
			return List.of();
		}
		return db.list(db.service(), SsoDomainRow.class,
				SSO_DOMAIN_SELECT + " where allowed_domain = ? and status = 'VERIFIED'", domain);
	}

	public SsoDomainRow insertSsoDomain(String token, UUID businessId, String domain, String verificationToken,
			UUID updatedBy, OffsetDateTime now) {
		UUID id = UUID.randomUUID();
		if (smokeMode) {
			SsoDomainRow row = new SsoDomainRow(id, businessId, "GOOGLE", domain, false, verificationToken, "PENDING",
					null, updatedBy, now, now, null);
			ssoDomainStore.put(id, row);
			return row;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", id);
		body.put("business_id", businessId);
		body.put("provider", "GOOGLE");
		body.put("allowed_domain", domain);
		body.put("enforce_sso", false);
		body.put("verification_token", verificationToken);
		body.put("status", "PENDING");
		body.put("updated_by", updatedBy);
		body.put("created_at", now.toString());
		body.put("updated_at", now.toString());
		return db.insertReturning(db.user(token), SsoDomainRow.class, "sso_domain_policies", body).orElseThrow();
	}

	public SsoDomainRow markSsoDomainVerified(String token, UUID policyId, UUID updatedBy, OffsetDateTime now) {
		if (smokeMode) {
			SsoDomainRow existing = ssoDomainStore.get(policyId);
			SsoDomainRow updated = new SsoDomainRow(existing.id(), existing.businessId(), existing.provider(),
					existing.allowedDomain(), existing.enforceSso(), existing.verificationToken(), "VERIFIED", now,
					updatedBy, existing.createdAt(), now, updatedBy);
			ssoDomainStore.put(policyId, updated);
			return updated;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("status", "VERIFIED");
		body.put("verified_at", now.toString());
		body.put("updated_by", updatedBy);
		body.put("verified_by", updatedBy);
		body.put("updated_at", now.toString());
		return db.updateColumnsReturning(db.user(token), SsoDomainRow.class, "sso_domain_policies", body, "id = ?",
				policyId)
			.getFirst();
	}

	public void updateBusinessEnforceSso(String token, UUID businessId, boolean enforceSso, UUID updatedBy,
			OffsetDateTime now) {
		if (smokeMode) {
			for (Map.Entry<UUID, SsoDomainRow> entry : ssoDomainStore.entrySet()) {
				SsoDomainRow row = entry.getValue();
				if (businessId.equals(row.businessId())) {
					entry.setValue(new SsoDomainRow(row.id(), row.businessId(), row.provider(), row.allowedDomain(),
							enforceSso, row.verificationToken(), row.status(), row.verifiedAt(), updatedBy,
							row.createdAt(), now, row.verifiedBy()));
				}
			}
			return;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("enforce_sso", enforceSso);
		body.put("updated_by", updatedBy);
		body.put("updated_at", now.toString());
		db.updateColumns(db.user(token), "sso_domain_policies", body, "business_id = ?", businessId);
	}

	public void deleteSsoDomain(String token, UUID businessId, UUID policyId) {
		if (smokeMode) {
			SsoDomainRow row = ssoDomainStore.get(policyId);
			if (row != null && businessId.equals(row.businessId())) {
				ssoDomainStore.remove(policyId);
			}
			return;
		}
		db.update(db.user(token), "delete from sso_domain_policies where id = ? and business_id = ?", policyId,
				businessId);
	}

	// ---- Login Sessions ----

	public List<LoginSessionRow> findSessionsByUser(String token, UUID userId) {
		if (smokeMode) {
			return sessionStore.values()
				.stream()
				.filter(s -> userId.equals(s.userId()))
				.sorted(Comparator.comparing(LoginSessionRow::createdAt).reversed())
				.toList();
		}
		return db.list(db.user(token), LoginSessionRow.class,
				SESSION_SELECT + " where user_id = ? order by created_at desc limit 50", userId);
	}

	public Optional<LoginSessionRow> findSessionByAuthSessionId(String token, UUID userId, String authSessionId) {
		if (authSessionId == null || authSessionId.isBlank()) {
			return Optional.empty();
		}
		if (smokeMode) {
			return sessionStore.values()
				.stream()
				.filter(s -> userId.equals(s.userId()) && authSessionId.equals(s.authSessionId()))
				.findFirst();
		}
		return db.one(db.user(token), LoginSessionRow.class,
				SESSION_SELECT + " where user_id = ? and auth_session_id = ? limit 1", userId, authSessionId);
	}

	/**
	 * Kiểm tra nhanh phiên bị thu hồi cho interceptor. Kết quả được cache ngắn hạn để
	 * không phải đập DB trên mỗi request; thao tác revoke ghi đè cache ngay lập tức.
	 */
	public boolean existsRevokedSession(String authSessionId) {
		if (authSessionId == null || authSessionId.isBlank()) {
			return false;
		}
		Instant now = Instant.now();
		RevocationCacheEntry cached = revocationCache.get(authSessionId);
		if (cached != null) {
			if (cached.expiresAt().isAfter(now)) {
				return cached.revoked();
			}
			revocationCache.remove(authSessionId, cached);
		}
		boolean revoked;
		if (smokeMode) {
			revoked = sessionStore.values()
				.stream()
				.anyMatch(s -> authSessionId.equals(s.authSessionId()) && s.revokedAt() != null);
		}
		else if (serviceEnabled()) {
			revoked = !db.list(db.service(), LoginSessionRow.class,
					"select id from login_sessions where auth_session_id = ? and revoked_at is not null limit 1",
					authSessionId)
				.isEmpty();
		}
		else {
			revoked = false;
		}
		revocationCache.put(authSessionId,
				new RevocationCacheEntry(revoked, now.plus(revoked ? REVOKED_CACHE_TTL : ACTIVE_CACHE_TTL)));
		return revoked;
	}

	public LoginSessionRow insertSession(String token, UUID userId, String authSessionId, String deviceName,
			String userAgent, String ipAddress, String loginMethod, OffsetDateTime now) {
		UUID id = UUID.randomUUID();
		if (smokeMode) {
			LoginSessionRow row = new LoginSessionRow(id, userId, authSessionId, deviceName, userAgent, ipAddress,
					loginMethod, now, now, null, null);
			sessionStore.put(id, row);
			markActive(authSessionId);
			return row;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", id);
		body.put("user_id", userId);
		body.put("auth_session_id", authSessionId);
		body.put("device_name", deviceName);
		body.put("user_agent", userAgent);
		body.put("ip_address", ipAddress);
		body.put("login_method", loginMethod);
		body.put("created_at", now.toString());
		body.put("last_seen_at", now.toString());
		LoginSessionRow created = db.insertReturning(db.user(token), LoginSessionRow.class, "login_sessions", body)
			.orElseThrow();
		markActive(authSessionId);
		return created;
	}

	public LoginSessionRow touchSession(String token, UUID sessionId, String loginMethod, OffsetDateTime now) {
		if (smokeMode) {
			LoginSessionRow existing = sessionStore.get(sessionId);
			LoginSessionRow updated = new LoginSessionRow(existing.id(), existing.userId(), existing.authSessionId(),
					existing.deviceName(), existing.userAgent(), existing.ipAddress(), loginMethod,
					existing.createdAt(), now, existing.revokedAt(), existing.revokedBy());
			sessionStore.put(sessionId, updated);
			markActive(existing.authSessionId());
			return updated;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("last_seen_at", now.toString());
		body.put("login_method", loginMethod);
		LoginSessionRow touched = db
			.updateColumnsReturning(db.user(token), LoginSessionRow.class, "login_sessions", body, "id = ?", sessionId)
			.getFirst();
		markActive(touched.authSessionId());
		return touched;
	}

	/**
	 * Cập nhật "hoạt động gần nhất" cho phiên hiện tại. Interceptor gọi có giới hạn tần suất
	 * nên không tạo thêm ghi DB trên mỗi request.
	 */
	public void touchSessionByAuthSessionId(String authSessionId, OffsetDateTime now) {
		if (authSessionId == null || authSessionId.isBlank()) {
			return;
		}
		if (smokeMode) {
			for (Map.Entry<UUID, LoginSessionRow> entry : sessionStore.entrySet()) {
				LoginSessionRow row = entry.getValue();
				if (authSessionId.equals(row.authSessionId()) && row.revokedAt() == null) {
					entry.setValue(new LoginSessionRow(row.id(), row.userId(), row.authSessionId(), row.deviceName(),
							row.userAgent(), row.ipAddress(), row.loginMethod(), row.createdAt(), now, null, null));
				}
			}
			return;
		}
		if (!serviceEnabled()) {
			return;
		}
		db.update(db.service(),
				"update login_sessions set last_seen_at = ? where auth_session_id = ? and revoked_at is null", now,
				authSessionId);
	}

	public void revokeSession(String token, UUID userId, UUID sessionId, String authSessionId, OffsetDateTime now) {
		if (smokeMode) {
			LoginSessionRow existing = sessionStore.get(sessionId);
			if (existing != null && userId.equals(existing.userId()) && existing.revokedAt() == null) {
				sessionStore.put(sessionId,
						new LoginSessionRow(existing.id(), existing.userId(), existing.authSessionId(),
								existing.deviceName(), existing.userAgent(), existing.ipAddress(), existing.loginMethod(),
								existing.createdAt(), existing.lastSeenAt(), now, userId));
				markRevoked(existing.authSessionId());
			}
			return;
		}
		db.update(db.user(token), "update login_sessions set revoked_at = ?, revoked_by = ? where id = ? and user_id = ?",
				now, userId, sessionId, userId);
		markRevoked(authSessionId);
	}

	public void revokeOtherSessions(String token, UUID userId, String currentAuthSessionId, OffsetDateTime now) {
		// SCRUM-590: không có mã phiên hiện tại thì không thể phân biệt "phiên khác" với
		// "phiên đang dùng". Thoát sớm (fail-closed) thay vì thu hồi toàn bộ.
		if (currentAuthSessionId == null || currentAuthSessionId.isBlank()) {
			return;
		}
		List<LoginSessionRow> sessions = new ArrayList<>(findSessionsByUser(token, userId));
		for (LoginSessionRow row : sessions) {
			if (row.revokedAt() != null) {
				continue;
			}
			if (currentAuthSessionId.equals(row.authSessionId())) {
				continue;
			}
			revokeSession(token, userId, row.id(), row.authSessionId(), now);
		}
	}

	private void markActive(String authSessionId) {
		if (authSessionId != null && !authSessionId.isBlank()) {
			revocationCache.put(authSessionId,
					new RevocationCacheEntry(false, Instant.now().plus(ACTIVE_CACHE_TTL)));
		}
	}

	private void markRevoked(String authSessionId) {
		if (authSessionId != null && !authSessionId.isBlank()) {
			revocationCache.put(authSessionId,
					new RevocationCacheEntry(true, Instant.now().plus(REVOKED_CACHE_TTL)));
		}
	}

	private record RevocationCacheEntry(boolean revoked, Instant expiresAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record UserSecurityRow(UUID id, @JsonProperty("password_changed_at") OffsetDateTime passwordChangedAt,
			@JsonProperty("created_at") OffsetDateTime createdAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record TwoFactorRow(UUID id, @JsonProperty("user_id") UUID userId, String method,
			@JsonProperty("recovery_codes_hash") List<String> recoveryCodesHash,
			@JsonProperty("enabled_at") OffsetDateTime enabledAt,
			@JsonProperty("last_verified_at") OffsetDateTime lastVerifiedAt,
			@JsonProperty("created_at") OffsetDateTime createdAt,
			@JsonProperty("updated_at") OffsetDateTime updatedAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SsoDomainRow(UUID id, @JsonProperty("business_id") UUID businessId, String provider,
			@JsonProperty("allowed_domain") String allowedDomain, @JsonProperty("enforce_sso") boolean enforceSso,
			@JsonProperty("verification_token") String verificationToken, String status,
			@JsonProperty("verified_at") OffsetDateTime verifiedAt, @JsonProperty("updated_by") UUID updatedBy,
			@JsonProperty("created_at") OffsetDateTime createdAt,
			@JsonProperty("updated_at") OffsetDateTime updatedAt,
			@JsonProperty("verified_by") UUID verifiedBy) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record LoginSessionRow(UUID id, @JsonProperty("user_id") UUID userId,
			@JsonProperty("auth_session_id") String authSessionId, @JsonProperty("device_name") String deviceName,
			@JsonProperty("user_agent") String userAgent, @JsonProperty("ip_address") String ipAddress,
			@JsonProperty("login_method") String loginMethod, @JsonProperty("created_at") OffsetDateTime createdAt,
			@JsonProperty("last_seen_at") OffsetDateTime lastSeenAt,
			@JsonProperty("revoked_at") OffsetDateTime revokedAt, @JsonProperty("revoked_by") UUID revokedBy) {
	}

}
