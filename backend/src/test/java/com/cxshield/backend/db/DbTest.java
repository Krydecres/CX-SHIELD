package com.cxshield.backend.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.json.JsonMapper;

/**
 * Kiểm tra {@link Db} bằng một Connection giả: ghi lại câu SQL và tham số được gửi tới PostgreSQL.
 */
class DbTest {

	record Row(String id, String name) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	record Entity(UUID id, @JsonProperty("brand_name") String brandName, String phone) {
	}

	private final List<String> sqls = new ArrayList<>();
	private final List<Object[]> params = new ArrayList<>();
	private String resultText;
	private int updateCount;

	private JwtDecoder jwtDecoder;
	private Db db;

	@BeforeEach
	void setUp() throws SQLException {
		DataSource dataSource = mock(DataSource.class);
		Connection connection = mock(Connection.class);
		when(dataSource.getConnection()).thenReturn(connection);
		when(connection.getAutoCommit()).thenReturn(true);
		when(connection.prepareStatement(any(String.class))).thenAnswer(invocation -> {
			sqls.add(invocation.getArgument(0));
			Object[] bound = new Object[20];
			params.add(bound);
			PreparedStatement ps = mock(PreparedStatement.class);
			Mockito.doAnswer(i -> bound[(int) i.getArgument(0)] = i.getArgument(1)).when(ps).setString(Mockito.anyInt(), any());
			Mockito.doAnswer(i -> bound[(int) i.getArgument(0)] = i.getArgument(1)).when(ps).setObject(Mockito.anyInt(), any());
			Mockito.doAnswer(i -> bound[(int) i.getArgument(0)] = i.getArgument(1))
				.when(ps)
				.setObject(Mockito.anyInt(), any(), Mockito.anyInt());
			Mockito.doAnswer(i -> bound[(int) i.getArgument(0)] = "NULL").when(ps).setNull(Mockito.anyInt(), Mockito.eq(Types.OTHER));
			when(ps.getMoreResults()).thenReturn(resultText != null);
			when(ps.getUpdateCount()).thenReturn(updateCount);
			ResultSet rs = mock(ResultSet.class);
			when(rs.next()).thenReturn(true);
			when(rs.getString(1)).thenReturn(resultText);
			when(ps.getResultSet()).thenReturn(rs);
			return ps;
		});
		jwtDecoder = mock(JwtDecoder.class);
		db = new Db(new JdbcTemplate(dataSource), JsonMapper.builder().build(), jwtDecoder, "secret");
	}

	@Test
	void listWrapsSelectInJsonAggAndSetsRoleInSameRoundTrip() {
		resultText = "[{\"id\":\"1\",\"name\":\"A\"}]";

		List<Row> rows = db.list(Db.Session.SERVICE, Row.class, "select id, name from branches where id = ?", "1");

		assertThat(rows).containsExactly(new Row("1", "A"));
		assertThat(sqls.getFirst()).isEqualTo("select set_config('role', ?, true), set_config('request.jwt.claims', ?, true); "
				+ "select coalesce(json_agg(_q), '[]'::json)::text from (select id, name from branches where id = ?) _q");
		assertThat(params.getFirst()[1]).isEqualTo("service_role");
		assertThat(params.getFirst()[3]).isEqualTo("1");
	}

	@Test
	void writeStatementsWithReturningUseCte() {
		resultText = "[]";

		db.list(Db.Session.SERVICE, Row.class, "update branches set name = ? where id = ? returning *", "B", "1");

		assertThat(sqls.getFirst()).endsWith("with _q as (update branches set name = ? where id = ? returning *) "
				+ "select coalesce(json_agg(_q), '[]'::json)::text from _q");
	}

	@Test
	void insertUpsertAndUpdateColumnsBuildExplicitSql() {
		updateCount = 1;
		Map<String, Object> values = new LinkedHashMap<>();
		values.put("id", 7);
		values.put("name", "X");

		db.insert(Db.Session.SERVICE, "branches", values);
		db.upsert(Db.Session.SERVICE, "metrics", "id", values);
		assertThat(db.updateColumns(Db.Session.SERVICE, "branches", Map.of("name", "Y"), "id = ?", 7)).isEqualTo(1);
		db.insert(Db.Session.SERVICE, "branches", Map.of());

		assertThat(sqls.get(0)).endsWith("insert into branches (id, name) values (?, ?)");
		assertThat(sqls.get(1)).endsWith("insert into metrics (id, name) values (?, ?) on conflict (id) do update set name = excluded.name");
		assertThat(sqls.get(2)).endsWith("update branches set name = ? where id = ?");
		assertThat(sqls.get(3)).endsWith("insert into branches default values");
		assertThat(params.get(2)[3]).isEqualTo("Y");
		assertThat(params.get(2)[4]).isEqualTo(7);
	}

	@Test
	void rejectsUnsafeIdentifiersAndEmptyUpdate() {
		assertThatThrownBy(() -> db.insert(Db.Session.SERVICE, "branches; drop table x", Map.of("id", 1)))
			.isInstanceOf(DatabaseException.class);
		assertThatThrownBy(() -> db.insert(Db.Session.SERVICE, "branches", Map.of("name\"--", 1)))
			.isInstanceOf(DatabaseException.class);
		assertThatThrownBy(() -> db.updateColumns(Db.Session.SERVICE, "branches", Map.of(), "id = ?", 1))
			.isInstanceOf(DatabaseException.class);
	}

	@Test
	void bindsTypesForPostgres() {
		updateCount = 1;
		UUID id = UUID.randomUUID();
		Instant at = Instant.parse("2026-12-11T10:00:00Z");

		db.update(Db.Session.SERVICE, "update t set a = ?, b = ?, c = ?, d = ?, e = ?", id, at, null,
				List.of("x", "y\"z"), new Db.Json(Map.of("k", 1)));

		Object[] bound = params.getFirst();
		assertThat(bound[3]).isEqualTo(id);
		assertThat(bound[4].toString()).isEqualTo("2026-12-11T10:00Z");
		assertThat(bound[5]).isEqualTo("NULL");
		assertThat(bound[6]).isEqualTo("{\"x\",\"y\\\"z\"}");
		assertThat(bound[7]).isEqualTo("{\"k\":1}");
	}

	@Test
	void columnsFollowJsonPropertyNamesAndSkipNulls() {
		UUID id = UUID.randomUUID();

		Map<String, Object> columns = db.columns(new Entity(id, "Maison", null));

		assertThat(columns).containsOnlyKeys("id", "brand_name");
	}

	@Test
	void userSessionVerifiesTokenAndKeepsRawClaims() {
		String payload = "{\"sub\":\"u-1\",\"role\":\"authenticated\"}";
		String token = "h." + Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8))
				+ ".s";
		when(jwtDecoder.decode(token)).thenReturn(jwt(token, "authenticated"));

		Db.Session session = db.user(token);

		assertThat(session.role()).isEqualTo("authenticated");
		assertThat(session.claimsJson()).isEqualTo(payload);
		assertThat(db.user(null)).isEqualTo(Db.Session.ANON);
		assertThat(db.user("not-a-jwt")).isEqualTo(Db.Session.ANON);
	}

	@Test
	void invalidOrPrivilegedTokensAreRejected() {
		when(jwtDecoder.decode("a.b.c")).thenThrow(new BadJwtException("expired"));
		when(jwtDecoder.decode("a.b.d")).thenReturn(jwt("a.b.d", "service_role"));

		assertThatThrownBy(() -> db.user("a.b.c")).isInstanceOf(DatabaseException.class)
			.extracting("status")
			.isEqualTo(401);
		assertThatThrownBy(() -> db.user("a.b.d")).isInstanceOf(DatabaseException.class)
			.hasMessageContaining("service_role");
	}

	@Test
	void enabledDependsOnDatabasePassword() {
		assertThat(db.isEnabled()).isTrue();
		assertThat(new Db(null, null, null, " ").isEnabled()).isFalse();
		assertThat(db.service()).isEqualTo(Db.Session.SERVICE);
	}

	@Test
	void arrayLiteralEscapesQuotesAndNulls() {
		assertThat(Db.arrayLiteral(Arrays.asList("a", null, "b\\c"))).isEqualTo("{\"a\",NULL,\"b\\\\c\"}");
	}

	@Test
	void postgresErrorsKeepSqlStateAndHttpStatus() {
		SQLException unique = new SQLException("ERROR: duplicate key value\n  Detail: x", "23505");

		DatabaseException ex = DatabaseException.from(new DataIntegrityViolationException("dup", unique), "service_role");

		assertThat(ex.isUniqueViolation()).isTrue();
		assertThat(ex.getStatus()).isEqualTo(409);
		assertThat(ex.getMessage()).isEqualTo("duplicate key value");
		assertThat(DatabaseException.httpStatus("42501", "authenticated")).isEqualTo(403);
		assertThat(DatabaseException.httpStatus("42501", "anon")).isEqualTo(401);
		assertThat(DatabaseException.httpStatus("42P01", "authenticated")).isEqualTo(404);
		assertThat(DatabaseException.httpStatus("P0001", "authenticated")).isEqualTo(400);
		assertThat(DatabaseException.httpStatus("08006", "authenticated")).isEqualTo(503);
		assertThat(DatabaseException.httpStatus("XX000", "authenticated")).isEqualTo(500);
		assertThat(DatabaseException.httpStatus(null, "authenticated")).isEqualTo(500);
		assertThat(DatabaseException.from(new DataIntegrityViolationException("no sql"), "anon").getStatus())
			.isEqualTo(500);
	}

	private static Jwt jwt(String token, String role) {
		return Jwt.withTokenValue(token).header("alg", "ES256").claim("role", role).claim("sub", "u-1").build();
	}

}
