package com.cxshield.backend.auth;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Tài khoản đăng nhập trong bảng {@code auth.users} (Supabase tạo sẵn trong cùng Postgres), đọc/ghi bằng JDBC.
 * Mật khẩu lưu dạng băm bcrypt ({@code $2a$}) nên tài khoản tạo trước đây vẫn đăng nhập được.
 * Trigger {@code on_auth_user_created} tự tạo dòng {@code public.users} khi thêm tài khoản mới.
 */
@Repository
public class AuthUserRepository {

	private static final String USER_SELECT = """
			select id, email, password_hash as encrypted_password, created_at as email_confirmed_at,
			       null::timestamptz as banned_until, deleted_at,
			       '{}'::jsonb as raw_app_meta_data,
			       jsonb_build_object('full_name', full_name) as raw_user_meta_data
			from public.users
			""";

	private final Db db;

	public AuthUserRepository(Db db) {
		this.db = db;
	}

	public boolean isEnabled() {
		return db != null && db.isEnabled();
	}

	public Optional<AuthUserRow> findByEmail(String email) {
		return db.one(db.system(), AuthUserRow.class,
				USER_SELECT + " where lower(email) = lower(?) and deleted_at is null limit 1", email);
	}

	public Optional<AuthUserRow> findById(UUID id) {
		return db.one(db.system(), AuthUserRow.class, USER_SELECT + " where id = ? and deleted_at is null", id);
	}

	/**
	 * Tạo tài khoản email/mật khẩu cùng identity {@code email} (để Supabase Auth vẫn nhận ra nếu sau này
	 * người dùng liên kết thêm Google). Email coi như đã xác nhận.
	 */
	public void create(UUID id, String email, String passwordHash, Map<String, Object> userMetadata) {
		String fullName = userMetadata != null && userMetadata.get("full_name") != null
				? String.valueOf(userMetadata.get("full_name"))
				: null;
		db.update(db.system(), """
				insert into public.users (id, email, password_hash, full_name, created_at, updated_at)
				values (?, ?, ?, ?, now(), now())
				""", id, email, passwordHash, fullName);
	}

	public void updatePassword(UUID id, String passwordHash) {
		db.update(db.system(), "update public.users set password_hash = ?, updated_at = now() where id = ?",
				passwordHash, id);
	}

	/** Phiên đã bị thu hồi ở D6-03 (đăng xuất, đổi mật khẩu, đăng xuất thiết bị khác). */
	public boolean isSessionRevoked(String sessionId) {
		return db.one(db.service(), Map.class,
				"select id from login_sessions where auth_session_id = ? and revoked_at is not null limit 1", sessionId)
			.isPresent();
	}

	public void revokeSession(UUID userId, String sessionId) {
		db.update(db.service(), """
				update login_sessions set revoked_at = now(), revoked_by = ?
				where user_id = ? and auth_session_id = ? and revoked_at is null
				""", userId, userId, sessionId);
	}

	public void touchLastSignIn(UUID id) {
		db.update(db.system(), "update public.users set updated_at = now() where id = ?", id);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record AuthUserRow(UUID id, String email,
			@JsonProperty("encrypted_password") String encryptedPassword,
			@JsonProperty("email_confirmed_at") OffsetDateTime emailConfirmedAt,
			@JsonProperty("banned_until") OffsetDateTime bannedUntil,
			@JsonProperty("deleted_at") OffsetDateTime deletedAt,
			@JsonProperty("raw_app_meta_data") Map<String, Object> appMetadata,
			@JsonProperty("raw_user_meta_data") Map<String, Object> userMetadata) {

		/** Không in mật khẩu băm ra log. */
		@Override
		public String toString() {
			return "AuthUserRow[id=" + id + "]";
		}

	}

}
