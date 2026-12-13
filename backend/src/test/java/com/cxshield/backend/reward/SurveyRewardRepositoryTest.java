package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.db.Db;

class SurveyRewardRepositoryTest {

	@Test
	void khongGoiHamPhatQuaKhiChuaCauHinhCsdl() {
		Db db = mock(Db.class);
		when(db.isEnabled()).thenReturn(false);
		SurveyRewardRepository repository = new SurveyRewardRepository(db);

		assertThat(repository.issue(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "CODE")).isEmpty();
		verify(db).isEnabled();
		verifyNoMoreInteractions(db);
	}

}
