package com.cxshield.backend.support;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.DatabaseException;
import com.cxshield.backend.db.Db;

/**
 * Hạ tầng quyền vận hành nền tảng — dùng chung E36.1 / E36.2 / E36.3.
 *
 * <p>
 * Quyền được xác định theo thứ tự: claim {@code platform_role} hoặc
 * {@code app_metadata.role}; danh sách email/user id cấu hình qua biến môi trường;
 * cuối cùng là bảng {@code public.platform_admins}. Không đọc {@code user_metadata}
 * vì người dùng có thể tự sửa metadata này bằng publishable key.
 * Danh sách cấu hình giúp bootstrap quyền trước khi migration được apply.
 * </p>
 */
@Repository
public class PlatformAdminRepository {

	private final Db db;
	private final Set<String> allowedEmails;
	private final Set<String> allowedUserIds;

	public PlatformAdminRepository(Db db,
			@Value("${cxshield.platform.admin-emails:}") String adminEmails,
			@Value("${cxshield.platform.admin-user-ids:}") String adminUserIds) {
		this.db = db;
		this.allowedEmails = split(adminEmails).stream()
			.map(value -> value.toLowerCase(Locale.ROOT))
			.collect(Collectors.toUnmodifiableSet());
		this.allowedUserIds = split(adminUserIds);
	}

	public boolean isPlatformAdmin(Jwt jwt) {
		if (jwt == null) {
			return false;
		}
		if ("PLATFORM_ADMIN".equalsIgnoreCase(jwt.getClaimAsString("platform_role"))) {
			return true;
		}
		if ("PLATFORM_ADMIN".equalsIgnoreCase(roleFromMetadata(jwt, "app_metadata"))) {
			return true;
		}
		String email = jwt.getClaimAsString("email");
		if (email != null && allowedEmails.contains(email.toLowerCase(Locale.ROOT))) {
			return true;
		}
		String userId = jwt.getSubject();
		if (userId != null && allowedUserIds.contains(userId)) {
			return true;
		}
		if (userId == null || !db.isEnabled()) {
			return false;
		}
		try {
			return db.one(db.service(), Map.class, "select user_id from platform_admins where user_id = ?::uuid", userId)
				.isPresent();
		}
		catch (DatabaseException ex) {
			// Migration chưa apply: vẫn cho phép bootstrap bằng claim/allowlist.
			if (ex.getStatus() == 404 || "42P01".equals(ex.getCode()) || "42703".equals(ex.getCode())
					|| "PGRST205".equals(ex.getCode())) {
				return false;
			}
			throw ex;
		}
	}

	private static String roleFromMetadata(Jwt jwt, String claimName) {
		Object claim = jwt.getClaim(claimName);
		if (claim instanceof Map<?, ?> metadata) {
			Object role = metadata.get("role");
			return role == null ? null : role.toString();
		}
		return null;
	}

	private static Set<String> split(String raw) {
		if (raw == null || raw.isBlank()) {
			return Set.of();
		}
		return Arrays.stream(raw.split(","))
			.map(String::trim)
			.filter(value -> !value.isBlank())
			.collect(Collectors.toUnmodifiableSet());
	}
}
