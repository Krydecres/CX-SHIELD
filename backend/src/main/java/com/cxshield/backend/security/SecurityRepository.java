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
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.cxshield.backend.supabase.SupabaseDataClient;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Kho dữ liệu bảo mật tài khoản (EPIC 32): 2FA, SSO domain policy và phiên đăng nhập.
 */
@Repository
public class SecurityRepository {

	private static final ParameterizedTypeReference<List<TwoFactorRow>> TWO_FACTOR_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<SsoDomainRow>> SSO_DOMAIN_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<LoginSessionRow>> LOGIN_SESSION_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<UserSecurityRow>> USER_SECURITY_ROWS = new ParameterizedTypeReference<>() {
	};

	private static final String TWO_FACTOR_COLUMNS = "id,user_id,method,recovery_codes_hash,enabled_at,last_verified_at,created_at,updated_at";
	private static final String USER_SECURITY_COLUMNS = "id,password_changed_at,created_at";
	private static final String SSO_DOMAIN_COLUMNS = "id,business_id,provider,allowed_domain,enforce_sso,verification_token,status,verified_at,updated_by,verified_by,created_at,updated_at";
	private static final String SESSION_COLUMNS = "id,user_id,auth_session_id,device_name,user_agent,ip_address,login_method,created_at,last_seen_at,revoked_at,revoked_by";
	private static final Duration REVOKED_CACHE_TTL = Duration.ofMinutes(10);
	private static final Duration ACTIVE_CACHE_TTL = Duration.ofSeconds(30);

	private final SupabaseDataClient supabase;
	private final SupabaseAdminClient adminSupabase;
	private final boolean smokeMode;

	private final Map<UUID, TwoFactorRow> twoFactorStore = new ConcurrentHashMap<>();
	private final Map<UUID, SsoDomainRow> ssoDomainStore = new ConcurrentHashMap<>();
	private final Map<UUID, LoginSessionRow> sessionStore = new ConcurrentHashMap<>();
	private final Map<String, RevocationCacheEntry> revocationCache = new ConcurrentHashMap<>();
	private final Map<UUID, OffsetDateTime> passwordChangedStore = new ConcurrentHashMap<>();

	public SecurityRepository() {
		this(null, null, true);
	}

	@Autowired
	public SecurityRepository(SupabaseDataClient supabase, SupabaseAdminClient adminSupabase,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(supabase, adminSupabase, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	SecurityRepository(SupabaseDataClient supabase, SupabaseAdminClient adminSupabase, boolean smokeMode) {
		this.supabase = supabase;
		this.adminSupabase = adminSupabase;
		this.smokeMode = smokeMode || supabase == null;
	}

	// ---- Two Factor Settings ----

	public Optional<TwoFactorRow> findTwoFactorByUserId(String token, UUID userId) {
		if (smokeMode) {
			return Optional.ofNullable(twoFactorStore.get(userId));
		}
		return supabase
			.select(token, "two_factor_settings", Map.of("select", TWO_FACTOR_COLUMNS, "user_id", "eq." + userId),
					TWO_FACTOR_ROWS)
			.stream()
			.findFirst();
	}

	/**
	 * Đọc trạng thái 2FA bằng service role để interceptor không phụ thuộc token người dùng.
	 * Smoke/test không có admin client thì trả rỗng (coi như chưa bật 2FA).
	 */
	public Optional<TwoFactorRow> findTwoFactorForEnforcement(UUID userId) {
		if (smokeMode) {
			return Optional.ofNullable(twoFactorStore.get(userId));
		}
		if (adminSupabase == null || !adminSupabase.isEnabled()) {
			return Optional.empty();
		}
		return adminSupabase
			.select("two_factor_settings",
					Map.of("select", TWO_FACTOR_COLUMNS, "user_id", "eq." + userId), TWO_FACTOR_ROWS)
			.stream()
			.findFirst();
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
			if (adminSupabase != null && adminSupabase.isEnabled()) {
				adminSupabase.update("two_factor_settings", Map.of("user_id", "eq." + userId), body);
				return findTwoFactorByUserId(token, userId)
					.orElseThrow(() -> new IllegalStateException("Không đọc lại được cấu hình 2FA sau khi cập nhật."));
			}
			return supabase
				.update(token, "two_factor_settings", Map.of("user_id", "eq." + userId), body, TWO_FACTOR_ROWS)
				.getFirst();
		}
		body.put("id", UUID.randomUUID());
		body.put("user_id", userId);
		body.put("created_at", now.toString());
		if (adminSupabase != null && adminSupabase.isEnabled()) {
			return adminSupabase.insert("two_factor_settings", body, TWO_FACTOR_ROWS).getFirst();
		}
		return supabase.insert(token, "two_factor_settings", body, TWO_FACTOR_ROWS).getFirst();
	}

	// ---- Password policy ----

	public Optional<UserSecurityRow> findUserSecurity(String token, UUID userId) {
		if (smokeMode) {
			return Optional.of(new UserSecurityRow(userId, passwordChangedStore.get(userId), null));
		}
		try {
			return supabase
				.select(token, "users", Map.of("select", USER_SECURITY_COLUMNS, "id", "eq." + userId),
						USER_SECURITY_ROWS)
				.stream()
				.findFirst();
		}
		catch (com.cxshield.backend.supabase.SupabaseException ex) {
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
		if (adminSupabase == null || !adminSupabase.isEnabled()) {
			throw new IllegalStateException("Supabase service role chưa được cấu hình.");
		}
		try {
			adminSupabase.update("users", Map.of("id", "eq." + userId),
					Map.of("password_changed_at", now.toString(), "updated_at", now.toString()));
		}
		catch (com.cxshield.backend.supabase.SupabaseException ex) {
			// Chưa migrate thì bỏ qua; đổi mật khẩu ở Supabase vẫn thành công.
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
		return supabase.select(token, "sso_domain_policies", Map.of("select", SSO_DOMAIN_COLUMNS, "business_id",
				"eq." + businessId, "order", "created_at.asc"), SSO_DOMAIN_ROWS);
	}

	public Optional<SsoDomainRow> findSsoDomainById(String token, UUID businessId, UUID policyId) {
		if (smokeMode) {
			SsoDomainRow row = ssoDomainStore.get(policyId);
			if (row != null && businessId.equals(row.businessId())) {
				return Optional.of(row);
			}
			return Optional.empty();
		}
		return supabase
			.select(token, "sso_domain_policies",
					Map.of("select", SSO_DOMAIN_COLUMNS, "id", "eq." + policyId, "business_id", "eq." + businessId),
					SSO_DOMAIN_ROWS)
			.stream()
			.findFirst();
	}

	public List<SsoDomainRow> findVerifiedPoliciesByDomain(String domain) {
		if (smokeMode) {
			return ssoDomainStore.values()
				.stream()
				.filter(r -> domain.equalsIgnoreCase(r.allowedDomain()) && "VERIFIED".equals(r.status()))
				.toList();
		}
		if (adminSupabase == null || !adminSupabase.isEnabled()) {
			return List.of();
		}
		return adminSupabase.select("sso_domain_policies",
				Map.of("select", SSO_DOMAIN_COLUMNS, "allowed_domain", "eq." + domain, "status", "eq.VERIFIED"),
				SSO_DOMAIN_ROWS);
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
		return supabase.insert(token, "sso_domain_policies", body, SSO_DOMAIN_ROWS).getFirst();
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
		return supabase.update(token, "sso_domain_policies", Map.of("id", "eq." + policyId), body, SSO_DOMAIN_ROWS)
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
		supabase.update(token, "sso_domain_policies", Map.of("business_id", "eq." + businessId), body, SSO_DOMAIN_ROWS);
	}

	public void deleteSsoDomain(String token, UUID businessId, UUID policyId) {
		if (smokeMode) {
			SsoDomainRow row = ssoDomainStore.get(policyId);
			if (row != null && businessId.equals(row.businessId())) {
				ssoDomainStore.remove(policyId);
			}
			return;
		}
		supabase.delete(token, "sso_domain_policies",
				Map.of("id", "eq." + policyId, "business_id", "eq." + businessId));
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
		return supabase.select(token, "login_sessions",
				Map.of("select", SESSION_COLUMNS, "user_id", "eq." + userId, "order", "created_at.desc", "limit", "50"),
				LOGIN_SESSION_ROWS);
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
		return supabase
			.select(token, "login_sessions", Map.of("select", SESSION_COLUMNS, "user_id", "eq." + userId,
					"auth_session_id", "eq." + authSessionId, "limit", "1"), LOGIN_SESSION_ROWS)
			.stream()
			.findFirst();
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
		else if (adminSupabase != null && adminSupabase.isEnabled()) {
			revoked = !adminSupabase
				.select("login_sessions",
						Map.of("select", "id", "auth_session_id", "eq." + authSessionId, "revoked_at",
								"not.is.null", "limit", "1"), LOGIN_SESSION_ROWS)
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
		LoginSessionRow created = supabase.insert(token, "login_sessions", body, LOGIN_SESSION_ROWS).getFirst();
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
		LoginSessionRow touched = supabase
			.update(token, "login_sessions", Map.of("id", "eq." + sessionId), body, LOGIN_SESSION_ROWS)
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
		if (adminSupabase == null || !adminSupabase.isEnabled()) {
			return;
		}
		adminSupabase.update("login_sessions",
				Map.of("auth_session_id", "eq." + authSessionId, "revoked_at", "is.null"),
				Map.of("last_seen_at", now.toString()));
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
		supabase.update(token, "login_sessions", Map.of("id", "eq." + sessionId, "user_id", "eq." + userId),
				Map.of("revoked_at", now.toString(), "revoked_by", userId.toString()), LOGIN_SESSION_ROWS);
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
