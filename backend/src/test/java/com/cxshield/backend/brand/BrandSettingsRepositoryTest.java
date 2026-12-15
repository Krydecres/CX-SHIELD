package com.cxshield.backend.brand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.DatabaseException;
import com.cxshield.backend.db.Db;

class BrandSettingsRepositoryTest {

	@Test
	void khongTruyVanCsdlKhiChuaCauHinh() {
		Db db = mock(Db.class);
		when(db.isEnabled()).thenReturn(false);
		BrandSettingsRepository repository = new BrandSettingsRepository(db);

		assertThat(repository.findByBusinessId(UUID.randomUUID())).isEmpty();
		verify(db).isEnabled();
		verifyNoMoreInteractions(db);
	}

	@Test
	void khongTruyVanCsdlKhiSmokeTestModeBat() {
		Db db = mock(Db.class);
		when(db.isEnabled()).thenReturn(true);
		SmokeTestMode smokeMode = new SmokeTestMode(new MockEnvironment().withProperty("cxshield.smoke-mode", "true"));

		BrandSettingsRepository repository = new BrandSettingsRepository(db, smokeMode);

		assertThat(repository.findByBusinessId(UUID.randomUUID())).isEmpty();
		verifyNoMoreInteractions(db);
	}

	@Test
	void fallbackOptionalEmptyKhiDocBrandSettingsLoi() {
		Db db = mock(Db.class);
		when(db.isEnabled()).thenReturn(true);
		when(db.service()).thenReturn(Db.Session.SERVICE);
		when(db.one(any(), any(), anyString(), any()))
			.thenThrow(new DatabaseException(502, "PGRST000", "Upstream error"));

		BrandSettingsRepository repository = new BrandSettingsRepository(db);

		assertThat(repository.findByBusinessId(UUID.randomUUID())).isEmpty();
	}
}
