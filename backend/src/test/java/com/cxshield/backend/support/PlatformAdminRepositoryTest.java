package com.cxshield.backend.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import com.cxshield.backend.supabase.SupabaseAdminClient;

class PlatformAdminRepositoryTest {

	private static PlatformAdminRepository repository() {
		SupabaseAdminClient supabase = mock(SupabaseAdminClient.class);
		when(supabase.isEnabled()).thenReturn(false);
		return new PlatformAdminRepository(supabase, "", "");
	}

	private static Jwt jwtWithMetadata(String claim, String role) {
		return Jwt.withTokenValue("token")
			.header("alg", "none")
			.subject(UUID.randomUUID().toString())
			.claim("email", "user@example.com")
			.claim(claim, Map.of("role", role))
			.build();
	}

	@Test
	void userMetadataRoleKhongDuocCapQuyen() {
		assertThat(repository().isPlatformAdmin(jwtWithMetadata("user_metadata", "PLATFORM_ADMIN"))).isFalse();
	}

	@Test
	void appMetadataRoleVanDuocCapQuyen() {
		assertThat(repository().isPlatformAdmin(jwtWithMetadata("app_metadata", "PLATFORM_ADMIN"))).isTrue();
	}

	@Test
	void platformRoleClaimVanDuocCapQuyen() {
		Jwt jwt = Jwt.withTokenValue("token")
			.header("alg", "none")
			.subject(UUID.randomUUID().toString())
			.claim("platform_role", "PLATFORM_ADMIN")
			.build();

		assertThat(repository().isPlatformAdmin(jwt)).isTrue();
	}
}
