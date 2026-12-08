package com.cxshield.backend.support;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.cxshield.backend.supabase.SupabaseException;

/**
 * D6-13 / E36.4 — nhận diện nhân sự vận hành nền tảng (PLATFORM_ADMIN).
 *
 * <p>
 * Quyền được xác định theo thứ tự: claim {@code platform_role} hoặc
 * {@code app_metadata.role} / {@code user_metadata.role}; danh sách email/user id
 * cấu hình qua biến môi trường; cuối cùng là bảng {@code public.platform_admins}.
 * Danh sách cấu hình giúp bootstrap quyền trước khi migration được apply.
 * </p>
 */
@Repository
public class PlatformAdminRepository {

	private static final ParameterizedTypeReference<List<Map<String, Object>>> ROWS = new ParameterizedTypeReference<>() {
	};

	private final SupabaseAdminClient supabase;
	private final Set<String> allowedEmails;
	private final Set<String> allowedUserIds;

	public PlatformAdminRepository(SupabaseAdminClient supabase,
			@Value("${cxshield.platform.admin-emails:}") String adminEmails,
			@Value("${cxshield.platform.admin-user-ids:}") String adminUserIds) {
		this.supabase = supabase;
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
		if ("PLATFORM_ADMIN".equalsIgnoreCase(roleFromMetadata(jwt, "app_metadata"))
				|| "PLATFORM_ADMIN".equalsIgnoreCase(roleFromMetadata(jwt, "user_metadata"))) {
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
		if (userId == null || !supabase.isEnabled()) {
			return false;
		}
		try {
			return !supabase
				.select("platform_admins", Map.of("select", "user_id", "user_id", "eq." + userId), ROWS)
				.isEmpty();
		}
		catch (SupabaseException ex) {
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
