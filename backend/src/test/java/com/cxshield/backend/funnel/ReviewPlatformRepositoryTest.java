package com.cxshield.backend.funnel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.db.Db;
import com.cxshield.backend.funnel.ReviewPlatformRepository.ReviewPlatformRow;

class ReviewPlatformRepositoryTest {

	private static final String TOKEN = "token";
	private static final UUID ID = UUID.randomUUID();
	private static final Db.Session USER = new Db.Session("authenticated", "{}");

	private Db db;
	private ReviewPlatformRepository repository;

	@BeforeEach
	void setUp() {
		db = mock(Db.class);
		when(db.user(TOKEN)).thenReturn(USER);
		repository = new ReviewPlatformRepository(db);
	}

	@Test
	void findsOnlyGooglePlatformOfBranch() {
		when(db.one(eq(USER), eq(ReviewPlatformRow.class), anyString(), any(), any())).thenReturn(Optional.empty());

		assertThat(repository.findGoogle(TOKEN, ID)).isEmpty();

		verify(db).one(eq(USER), eq(ReviewPlatformRow.class),
				contains("where branch_id = ? and platform_name = ? order by created_at limit 1"), eq(ID),
				eq(ReviewPlatformRepository.GOOGLE));
	}

	@Test
	void updateIsEmptyWhenRlsBlocksIt() {
		Map<String, Object> values = Map.of("is_active", true);
		when(db.updateColumnsReturning(USER, ReviewPlatformRow.class, "review_platforms", values, "id = ?", ID))
			.thenReturn(List.of());

		assertThat(repository.update(TOKEN, ID, values)).isEmpty();
	}

}
