package com.cxshield.backend.security;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AppUserRepository {

	private final JdbcTemplate jdbcTemplate;

	public AppUserRepository(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	public Optional<AppUser> findByEmail(String email) {
		var list = jdbcTemplate.query(
				"SELECT id, email, password_hash, full_name, created_at, updated_at, deleted_at FROM public.users WHERE lower(email) = lower(?) AND deleted_at IS NULL",
				(rs, rowNum) -> mapRow(rs),
				email);
		return list.stream().findFirst();
	}

	public Optional<AppUser> findById(UUID id) {
		var list = jdbcTemplate.query(
				"SELECT id, email, password_hash, full_name, created_at, updated_at, deleted_at FROM public.users WHERE id = ? AND deleted_at IS NULL",
				(rs, rowNum) -> mapRow(rs),
				id);
		return list.stream().findFirst();
	}

	public boolean existsByEmail(String email) {
		Boolean exists = jdbcTemplate.queryForObject(
				"SELECT EXISTS(SELECT 1 FROM public.users WHERE lower(email) = lower(?) AND deleted_at IS NULL)",
				Boolean.class,
				email);
		return Boolean.TRUE.equals(exists);
	}

	public AppUser create(String email, String passwordHash, String fullName, String role) {
		UUID id = UUID.randomUUID();
		return jdbcTemplate.queryForObject(
				"""
				INSERT INTO public.users (id, email, password_hash, full_name)
				VALUES (?, ?, ?, ?)
				RETURNING id, email, password_hash, full_name, created_at, updated_at, deleted_at
				""",
				(rs, rowNum) -> mapRow(rs),
				id,
				email.trim().toLowerCase(),
				passwordHash,
				fullName);
	}

	public AppUser createGoogleUser(String email, String fullName) {
		UUID id = UUID.randomUUID();
		return jdbcTemplate.queryForObject(
				"""
				INSERT INTO public.users (id, email, password_hash, auth_provider, full_name)
				VALUES (?, ?, NULL, 'GOOGLE'::auth_provider, ?)
				RETURNING id, email, password_hash, full_name, created_at, updated_at, deleted_at
				""",
				(rs, rowNum) -> mapRow(rs),
				id,
				email.trim().toLowerCase(),
				fullName);
	}

	private static AppUser mapRow(ResultSet rs) throws SQLException {
		return new AppUser(
				rs.getObject("id", UUID.class),
				rs.getString("email"),
				rs.getString("password_hash"),
				rs.getString("full_name"),
				"USER",
				rs.getObject("deleted_at", OffsetDateTime.class) == null,
				rs.getObject("created_at", OffsetDateTime.class),
				rs.getObject("updated_at", OffsetDateTime.class));
	}
}
