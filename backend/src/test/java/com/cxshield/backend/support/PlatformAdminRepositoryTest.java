package com.cxshield.backend.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.oauth2.jwt.Jwt;

import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.cxshield.backend.supabase.SupabaseException;

/**
 * SCRUM-534 / SCRUM-540 — khoá từng nhánh của {@link PlatformAdminRepository#isPlatformAdmin}.
 *
 * <p>
 * Thứ tự ưu tiên: claim {@code platform_role} → {@code app_metadata.role} → allowlist email →
 * allowlist user id → bảng {@code platform_admins}. {@code user_metadata} không bao giờ được
 * cấp quyền vì người dùng tự sửa được bằng publishable key. Bảng chưa migrate thì chỉ dựa
 * vào các nguồn cấu hình, không được ném lỗi ra ngoài.
 * </p>
 */
class PlatformAdminRepositoryTest {

	private static final String ADMIN_EMAIL = "ops@cxshield.vn";

	private static final String ADMIN_USER_ID = "11111111-1111-1111-1111-111111111111";

	/** Client Supabase tắt: mọi quyết định phải đến từ claim/allowlist. */
	private static PlatformAdminRepository offlineRepository(String adminEmails, String adminUserIds) {
		SupabaseAdminClient supabase = mock(SupabaseAdminClient.class);
		when(supabase.isEnabled()).thenReturn(false);
		return new PlatformAdminRepository(supabase, adminEmails, adminUserIds);
	}

	private static PlatformAdminRepository repository() {
		return offlineRepository("", "");
	}

	private static SupabaseAdminClient enabledClient() {
		SupabaseAdminClient supabase = mock(SupabaseAdminClient.class);
		when(supabase.isEnabled()).thenReturn(true);
		return supabase;
	}

	private static Jwt jwtWithMetadata(String claim, String role) {
		return Jwt.withTokenValue("token")
			.header("alg", "none")
			.subject(UUID.randomUUID().toString())
			.claim("email", "user@example.com")
			.claim(claim, Map.of("role", role))
			.build();
	}

	private static Jwt jwtFor(String userId, String email) {
		return Jwt.withTokenValue("token")
			.header("alg", "none")
			.subject(userId)
			.claim("email", email)
			.build();
	}

	// ---- claim / metadata ----

	@Test
	@DisplayName("user_metadata.role=PLATFORM_ADMIN không được cấp quyền")
	void userMetadataRoleKhongDuocCapQuyen() {
		assertThat(repository().isPlatformAdmin(jwtWithMetadata("user_metadata", "PLATFORM_ADMIN"))).isFalse();
	}

	@Test
	@DisplayName("app_metadata.role=PLATFORM_ADMIN được cấp quyền")
	void appMetadataRoleVanDuocCapQuyen() {
		assertThat(repository().isPlatformAdmin(jwtWithMetadata("app_metadata", "PLATFORM_ADMIN"))).isTrue();
	}

	@Test
	@DisplayName("claim platform_role=PLATFORM_ADMIN được cấp quyền")
	void platformRoleClaimVanDuocCapQuyen() {
		Jwt jwt = Jwt.withTokenValue("token")
			.header("alg", "none")
			.subject(UUID.randomUUID().toString())
			.claim("platform_role", "PLATFORM_ADMIN")
			.build();

		assertThat(repository().isPlatformAdmin(jwt)).isTrue();
	}

	@Test
	@DisplayName("claim platform_role khác PLATFORM_ADMIN thì không cấp quyền")
	void platformRoleClaimKhacKhongDuocCapQuyen() {
		Jwt jwt = Jwt.withTokenValue("token")
			.header("alg", "none")
			.subject(UUID.randomUUID().toString())
			.claim("platform_role", "OWNER")
			.build();

		assertThat(repository().isPlatformAdmin(jwt)).isFalse();
	}

	// ---- allowlist cấu hình ----

	@Test
	@DisplayName("email trong allowlist được cấp quyền, không phân biệt hoa thường")
	void emailTrongAllowlistDuocCapQuyen() {
		PlatformAdminRepository repository = offlineRepository(" " + ADMIN_EMAIL.toUpperCase() + " , ", "");

		assertThat(repository.isPlatformAdmin(jwtFor(UUID.randomUUID().toString(), ADMIN_EMAIL))).isTrue();
	}

	@Test
	@DisplayName("user id trong allowlist được cấp quyền")
	void userIdTrongAllowlistDuocCapQuyen() {
		PlatformAdminRepository repository = offlineRepository("", ADMIN_USER_ID);

		assertThat(repository.isPlatformAdmin(jwtFor(ADMIN_USER_ID, "khac@example.com"))).isTrue();
	}

	@Test
	@DisplayName("email ngoài allowlist thì không cấp quyền")
	void emailNgoaiAllowlistKhongDuocCapQuyen() {
		PlatformAdminRepository repository = offlineRepository(ADMIN_EMAIL, "");

		assertThat(repository.isPlatformAdmin(jwtFor(UUID.randomUUID().toString(), "user@example.com"))).isFalse();
	}

	// ---- bảng platform_admins ----

	@Test
	@DisplayName("có dòng trong bảng platform_admins thì được cấp quyền")
	void coDongTrongBangDuocCapQuyen() {
		SupabaseAdminClient supabase = enabledClient();
		when(supabase.select(eq("platform_admins"), anyMap(), any(ParameterizedTypeReference.class)))
			.thenReturn(List.of(Map.of("user_id", ADMIN_USER_ID)));
		PlatformAdminRepository repository = new PlatformAdminRepository(supabase, "", "");

		assertThat(repository.isPlatformAdmin(jwtFor(ADMIN_USER_ID, "user@example.com"))).isTrue();
	}

	@Test
	@DisplayName("bảng platform_admins không có dòng thì không cấp quyền")
	void khongCoDongTrongBangKhongDuocCapQuyen() {
		SupabaseAdminClient supabase = enabledClient();
		when(supabase.select(eq("platform_admins"), anyMap(), any(ParameterizedTypeReference.class)))
			.thenReturn(List.of());
		PlatformAdminRepository repository = new PlatformAdminRepository(supabase, "", "");

		assertThat(repository.isPlatformAdmin(jwtFor(ADMIN_USER_ID, "user@example.com"))).isFalse();
	}

	@Test
	@DisplayName("bảng chưa migrate (42P01) thì trả false, không ném lỗi")
	void bangChuaMigrateTraVeFalse() {
		SupabaseAdminClient supabase = enabledClient();
		when(supabase.select(eq("platform_admins"), anyMap(), any(ParameterizedTypeReference.class)))
			.thenThrow(new SupabaseException(400, "42P01", "relation \"platform_admins\" does not exist"));
		PlatformAdminRepository repository = new PlatformAdminRepository(supabase, "", "");

		assertThat(repository.isPlatformAdmin(jwtFor(ADMIN_USER_ID, "user@example.com"))).isFalse();
	}

	@Test
	@DisplayName("bảng chưa migrate (404/PGRST205) vẫn dùng được allowlist để bootstrap")
	void bangChuaMigrateVanDungDuocAllowlist() {
		SupabaseAdminClient supabase = enabledClient();
		when(supabase.select(eq("platform_admins"), anyMap(), any(ParameterizedTypeReference.class)))
			.thenThrow(new SupabaseException(404, "PGRST205", "Could not find the table"));
		PlatformAdminRepository repository = new PlatformAdminRepository(supabase, ADMIN_EMAIL, "");

		assertThat(repository.isPlatformAdmin(jwtFor(UUID.randomUUID().toString(), ADMIN_EMAIL))).isTrue();
	}

	@Test
	@DisplayName("lỗi Supabase khác thì ném ra để không âm thầm hạ quyền")
	void loiKhacThiNemRa() {
		SupabaseAdminClient supabase = enabledClient();
		when(supabase.select(eq("platform_admins"), anyMap(), any(ParameterizedTypeReference.class)))
			.thenThrow(new SupabaseException(500, "XX000", "internal error"));
		PlatformAdminRepository repository = new PlatformAdminRepository(supabase, "", "");

		assertThatThrownBy(() -> repository.isPlatformAdmin(jwtFor(ADMIN_USER_ID, "user@example.com")))
			.isInstanceOf(SupabaseException.class);
	}

	// ---- biên ----

	@Test
	@DisplayName("không có JWT thì không cấp quyền và không gọi Supabase")
	void khongCoJwtKhongDuocCapQuyen() {
		SupabaseAdminClient supabase = enabledClient();

		assertThat(new PlatformAdminRepository(supabase, "", "").isPlatformAdmin(null)).isFalse();
		verify(supabase, never()).select(any(), anyMap(), any(ParameterizedTypeReference.class));
	}

	@Test
	@DisplayName("không có JWT thì allowlist cũng không được xét")
	void khongCoJwtThiAllowlistKhongCoTacDung() {
		assertThat(offlineRepository(ADMIN_EMAIL, ADMIN_USER_ID).isPlatformAdmin(null)).isFalse();
	}

	@Test
	@DisplayName("Supabase tắt và không cấu hình allowlist thì không cấp quyền")
	void supabaseTatKhongAllowlistKhongDuocCapQuyen() {
		SupabaseAdminClient supabase = mock(SupabaseAdminClient.class);
		when(supabase.isEnabled()).thenReturn(false);

		assertThat(new PlatformAdminRepository(supabase, "", "").isPlatformAdmin(jwtFor(ADMIN_USER_ID, "a@b.c")))
			.isFalse();
		verify(supabase, never()).select(any(), anyMap(), any(ParameterizedTypeReference.class));
	}

}
