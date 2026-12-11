package com.cxshield.backend.supabase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import tools.jackson.databind.json.JsonMapper;

class SupabaseJdbcClientsTest {

	private static final ParameterizedTypeReference<List<Row>> ROWS = new ParameterizedTypeReference<>() {
	};

	record Row(String id, String name) {
	}

	private final JsonMapper jsonMapper = JsonMapper.builder().build();
	private JdbcPostgrest db;
	private JwtDecoder jwtDecoder;
	private SupabaseDataClient data;
	private SupabaseAdminClient admin;

	@BeforeEach
	void setUp() {
		db = mock(JdbcPostgrest.class);
		jwtDecoder = mock(JwtDecoder.class);
		data = new SupabaseDataClient(db, jsonMapper, jwtDecoder);
		admin = new SupabaseAdminClient(db, jsonMapper, "secret");
	}

	private static String token(String payloadJson) {
		String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));
		return "eyJhbGciOiJFUzI1NiJ9." + payload + ".sig";
	}

	private void decoderAccepts(String token, String role) {
		Jwt jwt = Jwt.withTokenValue(token).header("alg", "ES256").claim("role", role).claim("sub", "u-1")
			.issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
		when(jwtDecoder.decode(token)).thenReturn(jwt);
	}

	@Test
	void verifiedTokenBecomesAuthenticatedRoleWithRawClaims() {
		String token = token("{\"sub\":\"u-1\",\"role\":\"authenticated\"}");
		decoderAccepts(token, "authenticated");

		JdbcPostgrest.RoleContext context = data.context(token);

		assertThat(context.role()).isEqualTo("authenticated");
		assertThat(context.claimsJson()).isEqualTo("{\"sub\":\"u-1\",\"role\":\"authenticated\"}");
	}

	@Test
	void missingOrNonJwtTokenIsAnonymous() {
		assertThat(data.context(null)).isEqualTo(JdbcPostgrest.RoleContext.ANON);
		assertThat(data.context(" ")).isEqualTo(JdbcPostgrest.RoleContext.ANON);
		assertThat(data.context("sb_publishable_abc")).isEqualTo(JdbcPostgrest.RoleContext.ANON);
	}

	@Test
	void invalidOrPrivilegedTokenIsRejected() {
		String bad = token("{}");
		when(jwtDecoder.decode(bad)).thenThrow(new BadJwtException("expired"));
		assertThatThrownBy(() -> data.context(bad)).isInstanceOf(SupabaseException.class)
			.extracting("status").isEqualTo(401);

		String service = token("{\"role\":\"service_role\"}");
		decoderAccepts(service, "service_role");
		assertThatThrownBy(() -> data.context(service)).isInstanceOf(SupabaseException.class)
			.hasMessageContaining("service_role");
	}

	@Test
	void dataClientMapsJsonRowsAndDelegates() {
		when(db.select(eq(JdbcPostgrest.RoleContext.ANON), eq("branches"), any()))
			.thenReturn("[{\"id\":\"1\",\"name\":\"A\"}]");
		when(db.insert(any(), eq("branches"), any(), eq(true), isNull())).thenReturn("[{\"id\":\"2\",\"name\":\"B\"}]");
		when(db.update(any(), eq("branches"), any(), any(), eq(true))).thenReturn(null);
		String uuid = UUID.randomUUID().toString();
		when(db.rpc(any(), eq("create_business_onboarding"), any())).thenReturn("\"" + uuid + "\"");

		assertThat(data.select(null, "branches", Map.of(), ROWS)).containsExactly(new Row("1", "A"));
		assertThat(data.insert(null, "branches", Map.of("name", "B"), ROWS)).containsExactly(new Row("2", "B"));
		assertThat(data.update(null, "branches", Map.of("id", "eq.1"), Map.of("name", "C"), ROWS)).isEmpty();
		assertThat(data.rpc(null, "create_business_onboarding", Map.of(), UUID.class)).isEqualTo(UUID.fromString(uuid));

		data.insertWithoutReturn(null, "branches", Map.of("name", "D"));
		data.delete(null, "branches", Map.of("id", "eq.1"));
		verify(db).insert(JdbcPostgrest.RoleContext.ANON, "branches", Map.of("name", "D"), false, null);
		verify(db).delete(JdbcPostgrest.RoleContext.ANON, "branches", Map.of("id", "eq.1"));
	}

	@Test
	void adminClientUsesServiceRole() {
		when(db.select(eq(JdbcPostgrest.RoleContext.SERVICE_ROLE), eq("plans"), any())).thenReturn("[]");
		when(db.insert(eq(JdbcPostgrest.RoleContext.SERVICE_ROLE), eq("plans"), any(), eq(true), isNull()))
			.thenReturn("[{\"id\":\"1\",\"name\":\"P\"}]");
		when(db.rpc(JdbcPostgrest.RoleContext.SERVICE_ROLE, "confirm_payment_success", Map.of())).thenReturn("\"OK\"");

		assertThat(admin.isEnabled()).isTrue();
		assertThat(new SupabaseAdminClient(db, jsonMapper, "").isEnabled()).isFalse();
		assertThat(admin.select("plans", Map.of(), ROWS)).isEmpty();
		assertThat(admin.insert("plans", Map.of(), ROWS)).hasSize(1);
		assertThat(admin.rpc("confirm_payment_success", Map.of(), String.class)).isEqualTo("OK");

		admin.insertWithoutReturn("plans", Map.of("a", 1));
		admin.update("plans", Map.of("id", "eq.1"), Map.of("a", 2));
		admin.upsert("metrics", "branch_id", Map.of("branch_id", "b"));
		admin.delete("plans", Map.of("id", "eq.1"));
		verify(db).insert(JdbcPostgrest.RoleContext.SERVICE_ROLE, "plans", Map.of("a", 1), false, null);
		verify(db).update(JdbcPostgrest.RoleContext.SERVICE_ROLE, "plans", Map.of("id", "eq.1"), Map.of("a", 2), false);
		verify(db).insert(JdbcPostgrest.RoleContext.SERVICE_ROLE, "metrics", Map.of("branch_id", "b"), false, "branch_id");
		verify(db).delete(JdbcPostgrest.RoleContext.SERVICE_ROLE, "plans", Map.of("id", "eq.1"));
	}

	@Test
	void postgresErrorsKeepSqlStateAndPostgrestLikeStatus() {
		SQLException unique = new SQLException("ERROR: duplicate key value violates unique constraint \"x\"\n  Detail: ...",
				"23505");
		SupabaseException ex = JdbcPostgrest.translate(new DataIntegrityViolationException("dup", unique),
				JdbcPostgrest.RoleContext.SERVICE_ROLE);

		assertThat(ex.isUniqueViolation()).isTrue();
		assertThat(ex.getStatus()).isEqualTo(409);
		assertThat(ex.getMessage()).isEqualTo("duplicate key value violates unique constraint \"x\"");

		JdbcPostgrest.RoleContext user = new JdbcPostgrest.RoleContext("authenticated", "{}");
		assertThat(JdbcPostgrest.httpStatus("42501", user)).isEqualTo(403);
		assertThat(JdbcPostgrest.httpStatus("42501", JdbcPostgrest.RoleContext.ANON)).isEqualTo(401);
		assertThat(JdbcPostgrest.httpStatus("42P01", user)).isEqualTo(404);
		assertThat(JdbcPostgrest.httpStatus("42703", user)).isEqualTo(400);
		assertThat(JdbcPostgrest.httpStatus("P0001", user)).isEqualTo(400);
		assertThat(JdbcPostgrest.httpStatus("08006", user)).isEqualTo(503);
		assertThat(JdbcPostgrest.httpStatus("XX000", user)).isEqualTo(500);
		assertThat(JdbcPostgrest.httpStatus(null, user)).isEqualTo(500);
		assertThat(JdbcPostgrest.translate(new DataIntegrityViolationException("no sql"), user).getStatus())
			.isEqualTo(500);
	}

}
