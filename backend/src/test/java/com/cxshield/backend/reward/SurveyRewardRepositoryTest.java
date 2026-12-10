package com.cxshield.backend.reward;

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

class SurveyRewardRepositoryTest {

	@Test
	void khongGoiRpcKhiKhongEnabled() {
		SupabaseAdminClient supabase = Mockito.mock(SupabaseAdminClient.class);
		when(supabase.isEnabled()).thenReturn(false);

		SurveyRewardRepository repository = new SurveyRewardRepository(supabase);

		assertThat(repository.issue(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "CODE")).isEmpty();
		verify(supabase, never()).rpc(anyString(), anyMap(), any(Class.class));
	}
}
