package com.cxshield.backend.db;

import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

/**
 * Truy cập Supabase Postgres bằng JDBC ({@link JdbcTemplate}) cho mọi repository.
 *
 * <p>Repository viết câu SQL thuần với tham số {@code ?}. Mỗi lời gọi gửi kèm
 * {@code set_config('role', ...)} và {@code set_config('request.jwt.claims', ...)} trong cùng một lượt
 * (một giao dịch ngầm định) nên các RLS policy và {@code auth.uid()} trong CSDL vẫn áp dụng theo người
 * đang đăng nhập. Việc không có người đăng nhập (job định kỳ, cổng thanh toán, khách quét QR) dùng
 * {@link #service()} với vai trò {@code service_role}.
 *
 * <p>Kết quả SELECT được PostgreSQL gói thành JSON ({@code json_agg}) rồi đọc vào record DTO bằng Jackson,
 * nên tên cột snake_case khớp với {@code @JsonProperty} của DTO.
 */
@Component
public class Db {

	/** Vai trò Postgres và claims JWT áp cho một lời gọi. */
	public record Session(String role, String claimsJson) {

		public static final Session SERVICE = new Session("service_role", "{\"role\":\"service_role\"}");

		public static final Session ANON = new Session("anon", "{\"role\":\"anon\"}");

		/** Vai trò chủ CSDL, chỉ dùng cho bảng {@code auth.*} (tài khoản đăng nhập) mà service_role không đọc được. */
		public static final Session SYSTEM = new Session("postgres", "{}");

	}

	/** Bọc một giá trị để gửi dạng chuỗi JSON (dùng với {@code ?::jsonb} trong SQL). */
	public record Json(Object value) {
	}

	private static final Pattern IDENTIFIER = Pattern.compile("[a-z_][a-z0-9_]*");

	private static final Set<String> ALLOWED_ROLES = Set.of("anon", "authenticated", "service_role", "postgres");

	private static final String ROLE_PREFIX = "select set_config('role', ?, true), set_config('request.jwt.claims', ?, true); ";

	private final JdbcTemplate jdbc;
	private final JsonMapper jsonMapper;
	private final JwtDecoder jwtDecoder;
	private final boolean enabled;

	public Db(JdbcTemplate jdbc, JsonMapper jsonMapper, JwtDecoder jwtDecoder,
			@Value("${spring.datasource.password:}") String databasePassword) {
		this.jdbc = jdbc;
		this.jsonMapper = jsonMapper;
		this.jwtDecoder = jwtDecoder;
		this.enabled = databasePassword != null && !databasePassword.isBlank();
	}

	/** Có cấu hình kết nối JDBC (DB_PASSWORD) hay chưa. Thiếu thì các việc nền (cảnh báo, job) bỏ qua. */
	public boolean isEnabled() {
		return enabled;
	}

	public Session service() {
		return Session.SERVICE;
	}

	/** Chỉ dùng cho bảng {@code auth.users} / {@code auth.identities} khi backend tự xử lý đăng nhập. */
	public Session system() {
		return Session.SYSTEM;
	}

	/**
	 * Phiên của người đăng nhập: xác minh access token (JWT của backend hoặc của Supabase Auth) rồi dùng
	 * claims gốc của token. Token rỗng hoặc không phải JWT là khách ({@code anon}).
	 */
	public Session user(String accessToken) {
		if (accessToken == null || accessToken.isBlank() || accessToken.chars().filter(c -> c == '.').count() != 2) {
			return Session.ANON;
		}
		Jwt jwt;
		try {
			jwt = jwtDecoder.decode(accessToken);
		}
		catch (JwtException ex) {
			throw new DatabaseException(401, "PGRST301", "JWT không hợp lệ: " + ex.getMessage());
		}
		String role = jwt.getClaimAsString("role");
		if (!"authenticated".equals(role) && !"anon".equals(role)) {
			throw new DatabaseException(401, "PGRST301", "Vai trò trong JWT không được phép: " + role);
		}
		String payload = accessToken.split("\\.")[1];
		String claims = new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8);
		return new Session(role, claims);
	}

	// ---------------------------------------------------------------- Đọc

	/** Chạy SELECT (hoặc INSERT/UPDATE/DELETE ... RETURNING) và đọc mọi dòng vào {@code type}. */
	public <T> List<T> list(Session session, Class<T> type, String sql, Object... args) {
		String text = queryText(session, asJsonArray(sql), args);
		if (text == null) {
			return List.of();
		}
		JavaType listType = jsonMapper.getTypeFactory().constructCollectionType(List.class, type);
		List<T> rows = jsonMapper.readValue(text, listType);
		return rows == null ? List.of() : rows;
	}

	/** Như {@link #list} nhưng chỉ lấy dòng đầu. */
	public <T> Optional<T> one(Session session, Class<T> type, String sql, Object... args) {
		return list(session, type, sql, args).stream().findFirst();
	}

	/**
	 * Câu SQL trả về đúng một cột JSON dạng text (vd. {@code select to_json(public.fn(?, ?))::text}),
	 * đọc vào {@code type}. Dùng cho lời gọi hàm CSDL.
	 */
	public <T> T value(Session session, Class<T> type, String sql, Object... args) {
		String text = queryText(session, sql, args);
		return text == null ? null : jsonMapper.readValue(text, type);
	}

	// ---------------------------------------------------------------- Ghi

	/** Chạy INSERT/UPDATE/DELETE không đọc lại dòng; trả về số dòng bị ảnh hưởng. */
	public int update(Session session, String sql, Object... args) {
		Integer count = run(session, sql, args, false);
		return count == null ? 0 : count;
	}

	/**
	 * {@code INSERT INTO table (cột...) VALUES (?...)}. {@code columns} là cặp tên cột → giá trị;
	 * cột không có trong map lấy giá trị mặc định của bảng.
	 */
	public int insert(Session session, String table, Map<String, ?> columns) {
		List<Object> args = new ArrayList<>();
		return update(session, insertSql(table, columns, args), args.toArray());
	}

	/** Như {@link #insert} nhưng đọc lại dòng vừa tạo ({@code RETURNING *}). */
	public <T> Optional<T> insertReturning(Session session, Class<T> type, String table, Map<String, ?> columns) {
		List<Object> args = new ArrayList<>();
		return one(session, type, insertSql(table, columns, args) + " returning *", args.toArray());
	}

	/**
	 * {@code INSERT ... ON CONFLICT (conflict) DO UPDATE SET cột = EXCLUDED.cột}: thêm mới hoặc ghi đè các cột
	 * có trong {@code columns} của dòng trùng khoá.
	 */
	public int upsert(Session session, String table, String conflictColumns, Map<String, ?> columns) {
		List<Object> args = new ArrayList<>();
		StringBuilder sql = new StringBuilder(insertSql(table, columns, args));
		List<String> conflict = List.of(conflictColumns.split("\\s*,\\s*"));
		conflict.forEach(Db::identifier);
		List<String> sets = new ArrayList<>();
		for (String column : columns.keySet()) {
			if (!conflict.contains(column)) {
				sets.add(column + " = excluded." + column);
			}
		}
		sql.append(" on conflict (").append(String.join(", ", conflict)).append(')');
		sql.append(sets.isEmpty() ? " do nothing" : " do update set " + String.join(", ", sets));
		return update(session, sql.toString(), args.toArray());
	}

	/** {@code UPDATE table SET cột = ?... WHERE <where>}; trả về số dòng bị ảnh hưởng. */
	public int updateColumns(Session session, String table, Map<String, ?> values, String where, Object... whereArgs) {
		List<Object> args = new ArrayList<>();
		return update(session, updateSql(table, values, where, whereArgs, args), args.toArray());
	}

	/** Như {@link #updateColumns} nhưng đọc lại các dòng đã sửa ({@code RETURNING *}). */
	public <T> List<T> updateColumnsReturning(Session session, Class<T> type, String table, Map<String, ?> values,
			String where, Object... whereArgs) {
		List<Object> args = new ArrayList<>();
		return list(session, type, updateSql(table, values, where, whereArgs, args) + " returning *", args.toArray());
	}

	private static String updateSql(String table, Map<String, ?> values, String where, Object[] whereArgs,
			List<Object> args) {
		identifier(table);
		if (values.isEmpty()) {
			throw new DatabaseException(400, "PGRST100", "Không có cột nào để cập nhật");
		}
		List<String> sets = new ArrayList<>();
		for (Map.Entry<String, ?> entry : values.entrySet()) {
			sets.add(identifier(entry.getKey()) + " = ?");
			args.add(entry.getValue());
		}
		args.addAll(List.of(whereArgs));
		return "update " + table + " set " + String.join(", ", sets) + " where " + where;
	}

	/**
	 * Đổi entity/DTO thành map cột → giá trị theo {@code @JsonProperty} của nó, bỏ các trường null nếu lớp
	 * có {@code @JsonInclude(NON_NULL)}. Dùng để ghi entity bằng {@link #insert} / {@link #upsert}.
	 */
	public Map<String, Object> columns(Object entity) {
		@SuppressWarnings("unchecked")
		Map<String, Object> map = jsonMapper.convertValue(entity, LinkedHashMap.class);
		return map;
	}

	private static String insertSql(String table, Map<String, ?> columns, List<Object> args) {
		identifier(table);
		if (columns.isEmpty()) {
			return "insert into " + table + " default values";
		}
		List<String> names = new ArrayList<>();
		List<String> marks = new ArrayList<>();
		for (Map.Entry<String, ?> entry : columns.entrySet()) {
			names.add(identifier(entry.getKey()));
			marks.add("?");
			args.add(entry.getValue());
		}
		return "insert into " + table + " (" + String.join(", ", names) + ") values (" + String.join(", ", marks) + ")";
	}

	private static String identifier(String name) {
		if (name == null || !IDENTIFIER.matcher(name).matches()) {
			throw new DatabaseException(400, "PGRST100", "Tên bảng/cột không hợp lệ: " + name);
		}
		return name;
	}

	// ---------------------------------------------------------------- Thực thi

	private static String asJsonArray(String sql) {
		String head = sql.stripLeading().toLowerCase(Locale.ROOT);
		if (head.startsWith("select") || head.startsWith("with") || head.startsWith("(")) {
			return "select coalesce(json_agg(_q), '[]'::json)::text from (" + sql + ") _q";
		}
		return "with _q as (" + sql + ") select coalesce(json_agg(_q), '[]'::json)::text from _q";
	}

	private String queryText(Session session, String sql, Object[] args) {
		return run(session, sql, args, true);
	}

	@SuppressWarnings("unchecked")
	private <R> R run(Session session, String sql, Object[] args, boolean readText) {
		if (!ALLOWED_ROLES.contains(session.role())) {
			throw new DatabaseException(401, "PGRST301", "Vai trò không hợp lệ: " + session.role());
		}
		try {
			return jdbc.execute((ConnectionCallback<R>) connection -> {
				if (!connection.getAutoCommit()) {
					connection.setAutoCommit(true);
				}
				try (PreparedStatement ps = connection.prepareStatement(ROLE_PREFIX + sql)) {
					ps.setString(1, session.role());
					ps.setString(2, session.claimsJson());
					bind(ps, args);
					ps.execute();
					// Kết quả đầu thuộc set_config; kết quả thứ hai thuộc câu lệnh chính.
					boolean hasResultSet = ps.getMoreResults();
					if (readText) {
						if (!hasResultSet) {
							return null;
						}
						try (ResultSet rs = ps.getResultSet()) {
							return (R) (rs.next() ? rs.getString(1) : null);
						}
					}
					return (R) Integer.valueOf(hasResultSet ? 0 : ps.getUpdateCount());
				}
			});
		}
		catch (CannotGetJdbcConnectionException ex) {
			throw new DatabaseException(503, "PGRST000", "Không kết nối được cơ sở dữ liệu: " + rootMessage(ex));
		}
		catch (DataAccessException ex) {
			throw DatabaseException.from(ex, session.role());
		}
	}

	private void bind(PreparedStatement ps, Object[] args) throws SQLException {
		for (int i = 0; i < args.length; i++) {
			int index = i + 3;
			Object arg = args[i];
			if (arg == null) {
				ps.setNull(index, Types.OTHER);
			}
			else if (arg instanceof Json json) {
				ps.setObject(index, jsonMapper.writeValueAsString(json.value()), Types.OTHER);
			}
			else if (arg instanceof UUID || arg instanceof Number || arg instanceof Boolean
					|| arg instanceof OffsetDateTime || arg instanceof LocalDate || arg instanceof LocalDateTime) {
				ps.setObject(index, arg);
			}
			else if (arg instanceof Instant instant) {
				ps.setObject(index, OffsetDateTime.ofInstant(instant, ZoneOffset.UTC));
			}
			else if (arg instanceof Collection<?> values) {
				// Mảng gửi dạng literal "{...}" chưa định kiểu: PostgreSQL tự ép theo cột (uuid[], text[]...).
				ps.setObject(index, arrayLiteral(values), Types.OTHER);
			}
			else if (arg instanceof Map<?, ?> map) {
				ps.setObject(index, jsonMapper.writeValueAsString(map), Types.OTHER);
			}
			else if (arg instanceof Enum<?> e) {
				ps.setObject(index, e.name(), Types.OTHER);
			}
			else {
				// Chuỗi gửi dạng "chưa định kiểu" để PostgreSQL tự suy ra theo cột (text, enum, uuid, date...).
				ps.setObject(index, String.valueOf(arg), Types.OTHER);
			}
		}
	}

	static String arrayLiteral(Collection<?> values) {
		StringBuilder sb = new StringBuilder("{");
		boolean first = true;
		for (Object value : values) {
			if (!first) {
				sb.append(',');
			}
			first = false;
			if (value == null) {
				sb.append("NULL");
			}
			else {
				sb.append('"').append(String.valueOf(value).replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
			}
		}
		return sb.append('}').toString();
	}

	private static String rootMessage(Throwable ex) {
		Throwable current = ex;
		while (current.getCause() != null) {
			current = current.getCause();
		}
		return current.getMessage();
	}

}
