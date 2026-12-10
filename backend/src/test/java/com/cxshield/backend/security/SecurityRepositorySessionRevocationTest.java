package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.security.SecurityRepository.LoginSessionRow;

class SecurityRepositorySessionRevocationTest {

	private final SecurityRepository repository = new SecurityRepository(null, null, true);

	@Test
	void revokeIsVisibleImmediatelyThroughCache() {
		UUID userId = UUID.randomUUID();
		String authSessionId = "supabase-session-abc";
		OffsetDateTime now = OffsetDateTime.now();

		LoginSessionRow session = repository.insertSession("token", userId, authSessionId, "Chrome", "ua",
				"127.0.0.1", "PASSWORD", now);

		assertThat(repository.existsRevokedSession(authSessionId)).isFalse();

		repository.revokeSession("token", userId, session.id(), authSessionId, now.plusMinutes(1));

		assertThat(repository.existsRevokedSession(authSessionId)).isTrue();
	}

	@Test
	void revokeOtherSessionsMarksEverySessionExceptCurrent() {
		UUID userId = UUID.randomUUID();
		OffsetDateTime now = OffsetDateTime.now();
		String current = "current-session";
		String other = "other-session";

		repository.insertSession("token", userId, current, "Chrome", "ua", "127.0.0.1", "PASSWORD", now);
		repository.insertSession("token", userId, other, "Safari", "ua2", "127.0.0.2", "GOOGLE", now);

		repository.revokeOtherSessions("token", userId, current, now.plusMinutes(1));

		assertThat(repository.existsRevokedSession(current)).isFalse();
		assertThat(repository.existsRevokedSession(other)).isTrue();
	}

	@Test
	void unknownSessionIsNotRevoked() {
		assertThat(repository.existsRevokedSession("never-seen")).isFalse();
		assertThat(repository.existsRevokedSession(null)).isFalse();
	}

	// SCRUM-590: thiếu mã phiên hiện tại thì phải fail-closed, không thu hồi gì cả.
	@Test
	void revokeOtherSessionsWithoutCurrentSessionRevokesNothing() {
		UUID userId = UUID.randomUUID();
		OffsetDateTime now = OffsetDateTime.now();

		repository.insertSession("token", userId, "auth-1", "Chrome", "ua", "127.0.0.1", "PASSWORD", now);
		repository.insertSession("token", userId, "auth-2", "Safari", "ua2", "127.0.0.2", "GOOGLE", now);

		repository.revokeOtherSessions("token", userId, null, now.plusMinutes(1));
		repository.revokeOtherSessions("token", userId, "  ", now.plusMinutes(1));

		assertThat(repository.existsRevokedSession("auth-1")).isFalse();
		assertThat(repository.existsRevokedSession("auth-2")).isFalse();
		assertThat(repository.findSessionsByUser("token", userId)).hasSize(2);
	}

}
