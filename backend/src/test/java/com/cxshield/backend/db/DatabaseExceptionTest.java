package com.cxshield.backend.db;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SupabaseExceptionTest {

	@Test
	void detectsUniqueViolation() {
		assertThat(new DatabaseException(409, "23505", "duplicate").isUniqueViolation()).isTrue();
		assertThat(new DatabaseException(400, "22P02", "bad input").isUniqueViolation()).isFalse();
	}

	@Test
	void detectsPermissionDeniedByStatusOrPostgresCode() {
		assertThat(new DatabaseException(403, null, "forbidden").isPermissionDenied()).isTrue();
		assertThat(new DatabaseException(401, "42501", "rls").isPermissionDenied()).isTrue();
		assertThat(new DatabaseException(500, "XX000", "error").isPermissionDenied()).isFalse();
	}

}
