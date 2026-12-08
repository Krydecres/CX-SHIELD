package com.cxshield.backend.security;

import java.time.OffsetDateTime;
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
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Lưu mã OTP khôi phục tài khoản và các thao tác admin đi kèm (đặt lại mật khẩu, thu hồi phiên).
 * Bảng {@code password_recovery_codes} không mở RLS cho client; mọi truy cập dùng service_role.
 */
@Repository
public class RecoveryCodeRepository {

	private static final ParameterizedTypeReference<List<RecoveryCodeRow>> CODE_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<RecoveryUserRow>> USER_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final String CODE_COLUMNS = "id,user_id,channel,code_hash,expires_at,consumed_at,attempts,created_at";

	private final SupabaseAdminClient admin;
	private final boolean smokeMode;
	private final Map<UUID, RecoveryCodeRow> codeStore = new ConcurrentHashMap<>();
	private final Map<String, RecoveryUserRow> userStore = new ConcurrentHashMap<>();

	public RecoveryCodeRepository() {
		this(null, true);
	}

	@Autowired
	public RecoveryCodeRepository(SupabaseAdminClient admin,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(admin, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	RecoveryCodeRepository(SupabaseAdminClient admin, boolean smokeMode) {
		this.admin = admin;
		this.smokeMode = smokeMode || admin == null || !admin.isEnabled();
	}

	public Optional<RecoveryUserRow> findUserByEmail(String email) {
		String normalized = email == null ? "" : email.trim().toLowerCase();
		if (smokeMode) {
			return Optional.ofNullable(userStore.get(normalized));
		}
		return admin
			.select("users", Map.of("select", "id,email,phone", "email", "ilike." + normalized, "limit", "1"),
					USER_ROWS)
			.stream()
			.findFirst();
	}

	public int countCodesSince(UUID userId, OffsetDateTime since) {
		if (smokeMode) {
			return (int) codeStore.values()
				.stream()
				.filter(c -> userId.equals(c.userId()) && c.createdAt() != null && !c.createdAt().isBefore(since))
				.count();
		}
		return admin
			.select("password_recovery_codes", Map.of("select", "id", "user_id", "eq." + userId, "created_at",
					"gte." + since, "limit", "20"), CODE_ROWS)
			.size();
	}

	public RecoveryCodeRow insertCode(UUID userId, String channel, String codeHash, OffsetDateTime expiresAt,
			OffsetDateTime now) {
		UUID id = UUID.randomUUID();
		if (smokeMode) {
			RecoveryCodeRow row = new RecoveryCodeRow(id, userId, channel, codeHash, expiresAt, null, 0, now);
			codeStore.put(id, row);
			return row;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", id);
		body.put("user_id", userId);
		body.put("channel", channel);
		body.put("code_hash", codeHash);
		body.put("expires_at", expiresAt.toString());
		body.put("attempts", 0);
		body.put("created_at", now.toString());
		return admin.insert("password_recovery_codes", body, CODE_ROWS).getFirst();
	}

	public Optional<RecoveryCodeRow> findLatestActive(UUID userId) {
		if (smokeMode) {
			return codeStore.values()
				.stream()
				.filter(c -> userId.equals(c.userId()) && c.consumedAt() == null)
				.sorted(Comparator.comparing(RecoveryCodeRow::createdAt).reversed())
				.findFirst();
		}
		return admin
			.select("password_recovery_codes", Map.of("select", CODE_COLUMNS, "user_id", "eq." + userId,
					"consumed_at", "is.null", "order", "created_at.desc", "limit", "1"), CODE_ROWS)
			.stream()
			.findFirst();
	}

	public void updateAttempts(UUID codeId, int attempts) {
		if (smokeMode) {
			RecoveryCodeRow row = codeStore.get(codeId);
			if (row != null) {
				codeStore.put(codeId, new RecoveryCodeRow(row.id(), row.userId(), row.channel(), row.codeHash(),
						row.expiresAt(), row.consumedAt(), attempts, row.createdAt()));
			}
			return;
		}
		admin.update("password_recovery_codes", Map.of("id", "eq." + codeId), Map.of("attempts", attempts));
	}

	public void markConsumed(UUID codeId, OffsetDateTime now) {
		if (smokeMode) {
			RecoveryCodeRow row = codeStore.get(codeId);
			if (row != null) {
				codeStore.put(codeId, new RecoveryCodeRow(row.id(), row.userId(), row.channel(), row.codeHash(),
						row.expiresAt(), now, row.attempts(), row.createdAt()));
			}
			return;
		}
		admin.update("password_recovery_codes", Map.of("id", "eq." + codeId),
				Map.of("consumed_at", now.toString()));
	}

	public void revokeAllSessions(UUID userId, OffsetDateTime now) {
		if (smokeMode) {
			return;
		}
		admin.update("login_sessions", Map.of("user_id", "eq." + userId, "revoked_at", "is.null"),
				Map.of("revoked_at", now.toString(), "revoked_by", userId.toString()));
	}

	public void markPasswordChanged(UUID userId, OffsetDateTime now) {
		if (smokeMode) {
			RecoveryUserRow row = userStore.values()
				.stream()
				.filter(u -> userId.equals(u.id()))
				.findFirst()
				.orElse(null);
			if (row != null) {
				userStore.put(row.email().toLowerCase(),
						new RecoveryUserRow(row.id(), row.email(), row.phone()));
			}
			return;
		}
		admin.update("users", Map.of("id", "eq." + userId),
				Map.of("password_changed_at", now.toString(), "updated_at", now.toString()));
	}

	/** Chỉ dùng trong test smoke. */
	void registerUser(UUID id, String email, String phone) {
		userStore.put(email.toLowerCase(), new RecoveryUserRow(id, email.toLowerCase(), phone));
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RecoveryUserRow(UUID id, String email, String phone) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RecoveryCodeRow(UUID id, @JsonProperty("user_id") UUID userId, String channel,
			@JsonProperty("code_hash") String codeHash, @JsonProperty("expires_at") OffsetDateTime expiresAt,
			@JsonProperty("consumed_at") OffsetDateTime consumedAt, int attempts,
			@JsonProperty("created_at") OffsetDateTime createdAt) {
	}

}
