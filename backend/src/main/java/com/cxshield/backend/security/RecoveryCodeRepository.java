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
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Lưu mã OTP khôi phục tài khoản và các thao tác admin đi kèm (đặt lại mật khẩu, thu hồi phiên).
 * Bảng {@code password_recovery_codes} không mở RLS cho client; mọi truy cập dùng service_role.
 */
@Repository
public class RecoveryCodeRepository {

	private static final String CODE_SELECT = "select id, user_id, channel, code_hash, expires_at, consumed_at, attempts, "
			+ "created_at from password_recovery_codes";

	private final Db db;
	private final boolean smokeMode;
	private final Map<UUID, RecoveryCodeRow> codeStore = new ConcurrentHashMap<>();
	private final Map<String, RecoveryUserRow> userStore = new ConcurrentHashMap<>();

	public RecoveryCodeRepository() {
		this(null, true);
	}

	@Autowired
	public RecoveryCodeRepository(Db db,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	RecoveryCodeRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public Optional<RecoveryUserRow> findUserByEmail(String email) {
		String normalized = email == null ? "" : email.trim().toLowerCase();
		if (smokeMode) {
			return Optional.ofNullable(userStore.get(normalized));
		}
		return db.one(db.service(), RecoveryUserRow.class,
				"select id, email, phone from users where lower(email) = ? limit 1", normalized);
	}

	public int countCodesSince(UUID userId, OffsetDateTime since) {
		if (smokeMode) {
			return (int) codeStore.values()
				.stream()
				.filter(c -> userId.equals(c.userId()) && c.createdAt() != null && !c.createdAt().isBefore(since))
				.count();
		}
		return db.list(db.service(), RecoveryCodeRow.class,
				"select id from password_recovery_codes where user_id = ? and created_at >= ? limit 20", userId, since)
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
		return db.insertReturning(db.service(), RecoveryCodeRow.class, "password_recovery_codes", body).orElseThrow();
	}

	public Optional<RecoveryCodeRow> findLatestActive(UUID userId) {
		if (smokeMode) {
			return codeStore.values()
				.stream()
				.filter(c -> userId.equals(c.userId()) && c.consumedAt() == null)
				.sorted(Comparator.comparing(RecoveryCodeRow::createdAt).reversed())
				.findFirst();
		}
		return db.one(db.service(), RecoveryCodeRow.class,
				CODE_SELECT + " where user_id = ? and consumed_at is null order by created_at desc limit 1", userId);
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
		db.update(db.service(), "update password_recovery_codes set attempts = ? where id = ?", attempts, codeId);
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
		db.update(db.service(), "update password_recovery_codes set consumed_at = ? where id = ?", now, codeId);
	}

	public void revokeAllSessions(UUID userId, OffsetDateTime now) {
		if (smokeMode) {
			return;
		}
		db.update(db.service(), """
				update login_sessions set revoked_at = ?, revoked_by = ?
				where user_id = ? and revoked_at is null
				""", now, userId, userId);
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
		db.update(db.service(), "update users set password_changed_at = ?, updated_at = ? where id = ?", now, now, userId);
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
