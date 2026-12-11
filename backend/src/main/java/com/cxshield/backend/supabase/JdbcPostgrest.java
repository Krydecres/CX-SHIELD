package com.cxshield.backend.supabase;

import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import java.sql.PreparedStatement;
import java.sql.ResultSet;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

/**
 * Chạy câu lệnh trên Supabase Postgres qua JDBC. Mỗi lời gọi gửi {@code set_config('role', ...)},
 * {@code set_config('request.jwt.claims', ...)} và câu lệnh chính trong cùng một lượt (một Sync của giao thức
 * PostgreSQL), nên chúng chạy chung một giao dịch ngầm định và chỉ tốn một lượt đi về tới máy chủ.
 * Nhờ vậy các RLS policy và hàm {@code auth.uid()} trong CSDL vẫn áp dụng đúng theo người đang đăng nhập.
 */
@Component
public class JdbcPostgrest {

	/** Vai trò Postgres và claims JWT áp cho một giao dịch. */
	public record RoleContext(String role, String claimsJson) {

		public static final RoleContext SERVICE_ROLE = new RoleContext("service_role", "{\"role\":\"service_role\"}");

		public static final RoleContext ANON = new RoleContext("anon", "{\"role\":\"anon\"}");

	}

	private static final Set<String> ALLOWED_ROLES = Set.of("anon", "authenticated", "service_role");

	private static final String ROLE_PREFIX = "select set_config('role', ?, true), set_config('request.jwt.claims', ?, true); ";

	private final JdbcTemplate jdbc;
	private final JsonMapper jsonMapper;
	private final PgCatalog catalog;

	public JdbcPostgrest(JdbcTemplate jdbc, JsonMapper jsonMapper) {
		this.jdbc = jdbc;
		this.jsonMapper = jsonMapper;
		this.catalog = new PgCatalog(jdbc);
	}

	public String select(RoleContext context, String table, Map<String, String> query) {
		return queryText(context, () -> PostgrestSql.select(catalog, table, query));
	}

	public String insert(RoleContext context, String table, Object body, boolean returning, String onConflict) {
		ArrayNode rows = rows(body);
		List<String> columns = columnsOf(rows);
		String json = jsonMapper.writeValueAsString(rows);
		if (returning) {
			return queryText(context, () -> PostgrestSql.insert(table, columns, json, true, onConflict));
		}
		execute(context, () -> PostgrestSql.insert(table, columns, json, false, onConflict));
		return null;
	}

	public String update(RoleContext context, String table, Map<String, String> filter, Object body,
			boolean returning) {
		JsonNode values = jsonMapper.valueToTree(body);
		if (!values.isObject()) {
			throw new SupabaseException(400, "PGRST102", "Dữ liệu cập nhật phải là một object JSON");
		}
		List<String> columns = new ArrayList<>(values.propertyNames());
		String json = jsonMapper.writeValueAsString(values);
		if (returning) {
			return queryText(context, () -> PostgrestSql.update(catalog, table, filter, columns, json, true));
		}
		execute(context, () -> PostgrestSql.update(catalog, table, filter, columns, json, false));
		return null;
	}

	public void delete(RoleContext context, String table, Map<String, String> filter) {
		execute(context, () -> PostgrestSql.delete(catalog, table, filter));
	}

	public String rpc(RoleContext context, String function, Object args) {
		JsonNode values = args == null ? jsonMapper.createObjectNode() : jsonMapper.valueToTree(args);
		if (!values.isObject()) {
			throw new SupabaseException(400, "PGRST102", "Tham số hàm phải là một object JSON");
		}
		Set<String> names = new LinkedHashSet<>(values.propertyNames());
		String json = jsonMapper.writeValueAsString(values);
		return queryText(context, () -> PostgrestSql.rpc(findFunction(function, names), names, json));
	}

	private PgCatalog.Function findFunction(String name, Set<String> argumentNames) {
		PostgrestSql.identifier(name);
		PgCatalog.Function best = null;
		for (PgCatalog.Function candidate : catalog.functions(name)) {
			Set<String> declared = new LinkedHashSet<>();
			candidate.arguments().forEach(a -> declared.add(a.name()));
			if (declared.containsAll(argumentNames)
					&& (best == null || candidate.arguments().size() < best.arguments().size())) {
				best = candidate;
			}
		}
		if (best == null) {
			throw new SupabaseException(404, "PGRST202", "Không tìm thấy hàm public." + name + " với tham số "
					+ argumentNames);
		}
		return best;
	}

	private ArrayNode rows(Object body) {
		JsonNode node = jsonMapper.valueToTree(body);
		if (node.isArray()) {
			return (ArrayNode) node;
		}
		if (!node.isObject()) {
			throw new SupabaseException(400, "PGRST102", "Dữ liệu thêm mới phải là object hoặc mảng JSON");
		}
		ArrayNode array = jsonMapper.createArrayNode();
		array.add(node);
		return array;
	}

	private static List<String> columnsOf(ArrayNode rows) {
		Set<String> columns = new LinkedHashSet<>();
		for (JsonNode row : rows) {
			columns.addAll(row.propertyNames());
		}
		return new ArrayList<>(columns);
	}

	// ---------------------------------------------------------------- Thực thi

	private interface StatementFactory {

		PostgrestSql.Statement build();

	}

	private String queryText(RoleContext context, StatementFactory factory) {
		return run(context, factory, true);
	}

	private void execute(RoleContext context, StatementFactory factory) {
		run(context, factory, false);
	}

	private String run(RoleContext context, StatementFactory factory, boolean returnsText) {
		if (!ALLOWED_ROLES.contains(context.role())) {
			throw new SupabaseException(401, "PGRST301", "Vai trò không hợp lệ: " + context.role());
		}
		try {
			PostgrestSql.Statement statement = factory.build();
			return jdbc.execute((ConnectionCallback<String>) connection -> {
				if (!connection.getAutoCommit()) {
					connection.setAutoCommit(true);
				}
				try (PreparedStatement ps = connection.prepareStatement(ROLE_PREFIX + statement.sql())) {
					ps.setString(1, context.role());
					ps.setString(2, context.claimsJson());
					bind(ps, statement.params(), 2);
					ps.execute();
					// Kết quả đầu là của set_config; kết quả thứ hai là của câu lệnh chính.
					boolean hasResultSet = ps.getMoreResults();
					if (!returnsText || !hasResultSet) {
						return null;
					}
					try (ResultSet rs = ps.getResultSet()) {
						return rs.next() ? rs.getString(1) : null;
					}
				}
			});
		}
		catch (CannotGetJdbcConnectionException ex) {
			throw new SupabaseException(503, "PGRST000", "Không kết nối được cơ sở dữ liệu: " + rootMessage(ex));
		}
		catch (DataAccessException ex) {
			throw translate(ex, context);
		}
	}

	private static void bind(PreparedStatement ps, List<String> params, int offset) throws SQLException {
		for (int i = 0; i < params.size(); i++) {
			// Gửi dạng "chưa định kiểu" để PostgreSQL tự suy ra kiểu theo cột (uuid, date, enum...).
			ps.setObject(offset + i + 1, params.get(i), Types.OTHER);
		}
	}

	/** Đổi lỗi PostgreSQL thành {@link SupabaseException} với mã SQLSTATE và mã HTTP như PostgREST trả về trước đây. */
	static SupabaseException translate(DataAccessException ex, RoleContext context) {
		SQLException sql = findSqlException(ex);
		if (sql == null) {
			return new SupabaseException(500, null, rootMessage(ex));
		}
		String state = sql.getSQLState();
		String message = serverMessage(sql);
		return new SupabaseException(httpStatus(state, context), state, message);
	}

	static int httpStatus(String state, RoleContext context) {
		if (state == null) {
			return 500;
		}
		if (state.equals("42501")) {
			return "anon".equals(context.role()) ? 401 : 403;
		}
		if (state.equals("23505") || state.equals("23503")) {
			return 409;
		}
		if (state.equals("42P01") || state.equals("42883")) {
			return 404;
		}
		if (state.startsWith("08") || state.startsWith("53") || state.startsWith("57")) {
			return 503;
		}
		if (state.startsWith("22") || state.startsWith("23") || state.startsWith("42") || state.startsWith("P0")) {
			return 400;
		}
		return 500;
	}

	private static SQLException findSqlException(Throwable ex) {
		Throwable current = ex;
		while (current != null) {
			if (current instanceof SQLException sql) {
				return sql;
			}
			current = current.getCause();
		}
		return null;
	}

	/** Bỏ tiền tố "ERROR: " và các dòng Detail/Hint mà driver JDBC thêm vào. */
	private static String serverMessage(SQLException sql) {
		String message = sql.getMessage() == null ? "" : sql.getMessage();
		int newline = message.indexOf('\n');
		if (newline >= 0) {
			message = message.substring(0, newline);
		}
		return message.startsWith("ERROR: ") ? message.substring(7) : message;
	}

	private static String rootMessage(Throwable ex) {
		Throwable current = ex;
		while (current.getCause() != null) {
			current = current.getCause();
		}
		return current.getMessage();
	}

}
