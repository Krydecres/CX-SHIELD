package com.cxshield.backend.brand;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;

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

}
