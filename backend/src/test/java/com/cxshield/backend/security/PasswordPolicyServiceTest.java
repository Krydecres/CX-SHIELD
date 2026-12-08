package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.security.dto.SecurityDtos.PasswordPolicyResponse;

class PasswordPolicyServiceTest {

	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-08T00:00:00Z"), ZoneOffset.UTC);

	private SecurityRepository repository;
	private PasswordPolicyService service;
	private final UUID userId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		repository = new SecurityRepository();
		service = new PasswordPolicyService(repository, 90, 14, CLOCK);
	}

	@Test
	void passwordOlderThanMaxAgeIsExpired() {
		repository.markPasswordChanged(userId, OffsetDateTime.parse("2026-06-01T00:00:00Z"));

		PasswordPolicyResponse policy = service.getPolicy("token", userId);

		assertThat(policy.expired()).isTrue();
		assertThat(policy.daysRemaining()).isZero();
		assertThat(policy.warning()).isFalse();
		assertThat(policy.maxAgeDays()).isEqualTo(90);
	}

	@Test
	void passwordInsideWarningWindowIsFlagged() {
		repository.markPasswordChanged(userId, OffsetDateTime.parse("2026-09-21T00:00:00Z"));

		PasswordPolicyResponse policy = service.getPolicy("token", userId);

		assertThat(policy.expired()).isFalse();
		assertThat(policy.daysRemaining()).isBetween(1, 14);
		assertThat(policy.warning()).isTrue();
	}

	@Test
	void markChangedResetsTheClock() {
		repository.markPasswordChanged(userId, OffsetDateTime.parse("2026-06-01T00:00:00Z"));

		PasswordPolicyResponse policy = service.markChanged(userId);

		assertThat(policy.expired()).isFalse();
		assertThat(policy.warning()).isFalse();
		assertThat(policy.daysRemaining()).isEqualTo(90);
		assertThat(policy.changedAt()).isEqualTo(OffsetDateTime.now(CLOCK));
	}

}
