package com.cxshield.backend.security;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AppUser(
		UUID id,
		String email,
		String passwordHash,
		String fullName,
		String role,
		boolean active,
		OffsetDateTime createdAt,
		OffsetDateTime updatedAt) {
}

