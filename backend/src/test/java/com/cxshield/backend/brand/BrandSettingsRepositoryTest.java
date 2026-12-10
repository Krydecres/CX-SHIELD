package com.cxshield.backend.brand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.cxshield.backend.supabase.SupabaseAdminClient;

class BrandSettingsRepositoryTest {

	@Test
	void khongGoiSupabaseKhiKhongEnabled() {
		SupabaseAdminClient supabase = Mockito.mock(SupabaseAdminClient.class);
		when(supabase.isEnabled()).thenReturn(false);

		BrandSettingsRepository repository = new BrandSettingsRepository(supabase);

		assertThat(repository.findByBusinessId(UUID.randomUUID())).isEmpty();
		verify(supabase, never()).select(anyString(), anyMap(), any());
	}
}
