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
			select id, email, encrypted_password, email_confirmed_at, banned_until, deleted_at,
			       raw_app_meta_data, raw_user_meta_data
			from auth.users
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
		db.update(db.system(), """
				with u as (
				  insert into auth.users (instance_id, id, aud, role, email, encrypted_password, email_confirmed_at,
				                          raw_app_meta_data, raw_user_meta_data, created_at, updated_at,
				                          confirmation_token, recovery_token, email_change_token_new, email_change)
				  values ('00000000-0000-0000-0000-000000000000', ?, 'authenticated', 'authenticated', ?, ?, now(),
				          '{"provider":"email","providers":["email"]}'::jsonb, ?::jsonb, now(), now(), '', '', '', '')
				  returning id, email
				)
				insert into auth.identities (provider_id, user_id, identity_data, provider, last_sign_in_at,
				                             created_at, updated_at)
				select id::text, id,
				       jsonb_build_object('sub', id::text, 'email', email, 'email_verified', true, 'phone_verified', false),
				       'email', now(), now(), now()
				from u
				""", id, email, passwordHash, new Db.Json(userMetadata));
	}

	public void updatePassword(UUID id, String passwordHash) {
		db.update(db.system(), "update auth.users set encrypted_password = ?, updated_at = now() where id = ?",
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
		db.update(db.system(), "update auth.users set last_sign_in_at = now() where id = ?", id);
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
