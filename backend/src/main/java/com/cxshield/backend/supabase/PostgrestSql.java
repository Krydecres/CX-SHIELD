package com.cxshield.backend.supabase;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Dịch bộ tham số kiểu PostgREST mà các repository đang dùng ({@code select}, {@code eq.}, {@code in.},
 * {@code order}, tài nguyên nhúng {@code plans(name)}, {@code !inner}...) thành câu SQL có tham số để chạy
 * qua JDBC. Kết quả SELECT được PostgreSQL gói thành JSON ({@code json_agg}) nên các DTO đọc như trước.
 * Mọi tên bảng/cột đều được kiểm tra là định danh hợp lệ; giá trị luôn đi qua tham số {@code ?}.
 */
final class PostgrestSql {

	private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
	private static final Pattern TYPE_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_ ]*(\\[\\])?");
	private static final Set<String> RESERVED_KEYS = Set.of("select", "order", "limit", "offset", "on_conflict",
			"columns");

	/** Tra quan hệ khoá ngoại giữa hai bảng (thực thi bởi {@link PgCatalog}). */
	interface Relations {

		PgCatalog.Relation relation(String parent, String embedded, String hint);

	}

	/** Câu SQL kèm tham số theo đúng thứ tự dấu {@code ?}. Mọi tham số được gửi dạng chuỗi chưa định kiểu. */
	record Statement(String sql, List<String> params) {
	}

	private final Relations relations;
	private final List<String> params = new ArrayList<>();
	private final Map<String, List<Filter>> filtersByPath = new LinkedHashMap<>();
	private final List<String> rootLogic = new ArrayList<>();
	private int aliasSeq;

	private PostgrestSql(Relations relations) {
		this.relations = relations;
	}

	// ---------------------------------------------------------------- SELECT

	static Statement select(Relations relations, String table, Map<String, String> query) {
		PostgrestSql sql = new PostgrestSql(relations);
		return sql.buildSelect(identifier(table), query);
	}

	private Statement buildSelect(String table, Map<String, String> query) {
		readFilters(query, true);
		List<SelectItem> items = parseSelect(query.getOrDefault("select", "*"));
		String alias = nextAlias();
		StringBuilder inner = new StringBuilder("SELECT ");
		inner.append(columns(table, alias, items, ""));
		inner.append(" FROM public.").append(quote(table)).append(' ').append(alias);
		List<String> conditions = conditions(table, alias, items, "");
		for (String logic : rootLogic) {
			conditions.add(logicCondition(alias, logic));
		}
		appendWhere(inner, conditions);
		String order = query.get("order");
		if (order != null && !order.isBlank()) {
			inner.append(" ORDER BY ").append(orderBy(alias, order));
		}
		appendNumber(inner, " LIMIT ", query.get("limit"));
		appendNumber(inner, " OFFSET ", query.get("offset"));
		String sql = "SELECT coalesce(json_agg(_r), '[]'::json)::text FROM (" + inner + ") _r";
		return new Statement(sql, List.copyOf(params));
	}

	private String columns(String table, String alias, List<SelectItem> items, String path) {
		List<String> columns = new ArrayList<>();
		for (SelectItem item : items) {
			if (item.isEmbedded()) {
				columns.add(embeddedColumn(table, alias, item, path));
			}
			else if ("*".equals(item.name())) {
				columns.add(alias + ".*");
			}
			else {
				String expr = alias + "." + quote(identifier(item.name()));
				if (item.cast() != null) {
					expr = "(" + expr + ")::" + typeName(item.cast());
				}
				columns.add(expr + " AS " + quote(identifier(item.outputName())));
			}
		}
		return String.join(", ", columns);
	}

	private String embeddedColumn(String parentTable, String parentAlias, SelectItem item, String path) {
		String table = identifier(item.name());
		PgCatalog.Relation relation = relations.relation(parentTable, table, item.hint());
		String alias = nextAlias();
		String childPath = childPath(path, item);
		StringBuilder sub = new StringBuilder("SELECT ");
		sub.append(columns(table, alias, item.children(), childPath));
		sub.append(" FROM public.").append(quote(table)).append(' ').append(alias);
		List<String> conditions = new ArrayList<>();
		conditions.add(join(relation, parentAlias, alias));
		conditions.addAll(conditions(table, alias, item.children(), childPath));
		appendWhere(sub, conditions);
		String rowAlias = nextAlias();
		String expr;
		if (relation.manyToOne()) {
			expr = "(SELECT row_to_json(" + rowAlias + ") FROM (" + sub + " LIMIT 1) " + rowAlias + ")";
		}
		else {
			expr = "coalesce((SELECT json_agg(" + rowAlias + ") FROM (" + sub + ") " + rowAlias + "), '[]'::json)";
		}
		return expr + " AS " + quote(identifier(item.outputName()));
	}

	/** Điều kiện lọc của một cấp (bảng gốc hoặc tài nguyên nhúng), gồm cả EXISTS cho tài nguyên {@code !inner}. */
	private List<String> conditions(String table, String alias, List<SelectItem> items, String path) {
		List<String> conditions = new ArrayList<>();
		for (Filter filter : filtersByPath.getOrDefault(path, List.of())) {
			conditions.add(condition(alias + "." + quote(identifier(filter.column())), filter.value()));
		}
		for (SelectItem item : items) {
			if (item.isEmbedded() && item.inner()) {
				String child = identifier(item.name());
				PgCatalog.Relation relation = relations.relation(table, child, item.hint());
				String childAlias = nextAlias();
				List<String> inner = new ArrayList<>();
				inner.add(join(relation, alias, childAlias));
				inner.addAll(conditions(child, childAlias, item.children(), childPath(path, item)));
				StringBuilder exists = new StringBuilder("EXISTS (SELECT 1 FROM public.").append(quote(child))
					.append(' ')
					.append(childAlias);
				appendWhere(exists, inner);
				conditions.add(exists.append(')').toString());
			}
		}
		return conditions;
	}

	private static String join(PgCatalog.Relation relation, String parentAlias, String childAlias) {
		List<String> parts = new ArrayList<>();
		for (int i = 0; i < relation.parentColumns().size(); i++) {
			parts.add(childAlias + "." + quote(relation.embeddedColumns().get(i)) + " = " + parentAlias + "."
					+ quote(relation.parentColumns().get(i)));
		}
		return String.join(" AND ", parts);
	}

	private static String childPath(String path, SelectItem item) {
		return path.isEmpty() ? item.outputName() : path + "." + item.outputName();
	}

	// ---------------------------------------------------------------- INSERT / UPDATE / DELETE

	/**
	 * INSERT nhiều dòng từ một mảng JSON. Cột không có trong {@code columns} lấy giá trị mặc định của bảng.
	 * {@code onConflict} khác null thì ghi đè dòng trùng (upsert).
	 */
	static Statement insert(String table, List<String> columns, String json, boolean returning, String onConflict) {
		String t = quote(identifier(table));
		String cols = quotedList(columns);
		StringBuilder sql = new StringBuilder("INSERT INTO public.").append(t);
		if (columns.isEmpty()) {
			sql.append(" DEFAULT VALUES");
		}
		else {
			sql.append(" (").append(cols).append(") SELECT ").append(cols)
				.append(" FROM json_populate_recordset(NULL::public.").append(t).append(", ?::json)");
		}
		if (onConflict != null) {
			List<String> conflict = splitIdentifiers(onConflict);
			List<String> updates = new ArrayList<>();
			for (String column : columns) {
				if (!conflict.contains(column)) {
					updates.add(quote(column) + " = EXCLUDED." + quote(column));
				}
			}
			sql.append(" ON CONFLICT (").append(quotedList(conflict)).append(')');
			sql.append(updates.isEmpty() ? " DO NOTHING" : " DO UPDATE SET " + String.join(", ", updates));
		}
		List<String> params = columns.isEmpty() ? List.of() : List.of(json);
		return new Statement(returning ? withReturning(sql) : sql.toString(), params);
	}

	static Statement update(Relations relations, String table, Map<String, String> filter, List<String> columns,
			String json, boolean returning) {
		if (columns.isEmpty()) {
			throw new SupabaseException(400, "PGRST100", "Không có cột nào để cập nhật");
		}
		PostgrestSql builder = new PostgrestSql(relations);
		String t = quote(identifier(table));
		String cols = quotedList(columns);
		StringBuilder sql = new StringBuilder("UPDATE public.").append(t).append(" t0 SET ");
		String source = " FROM json_populate_record(NULL::public." + t + ", ?::json))";
		if (columns.size() == 1) {
			sql.append(cols).append(" = (SELECT ").append(cols).append(source);
		}
		else {
			sql.append('(').append(cols).append(") = (SELECT ").append(cols).append(source);
		}
		builder.params.add(json);
		builder.appendWriteFilter(sql, filter);
		return new Statement(returning ? withReturning(sql) : sql.toString(), List.copyOf(builder.params));
	}

	static Statement delete(Relations relations, String table, Map<String, String> filter) {
		PostgrestSql builder = new PostgrestSql(relations);
		StringBuilder sql = new StringBuilder("DELETE FROM public.").append(quote(identifier(table))).append(" t0");
		builder.appendWriteFilter(sql, filter);
		return new Statement(sql.toString(), List.copyOf(builder.params));
	}

	private void appendWriteFilter(StringBuilder sql, Map<String, String> filter) {
		readFilters(filter, false);
		List<String> conditions = new ArrayList<>();
		for (Filter f : filtersByPath.getOrDefault("", List.of())) {
			conditions.add(condition("t0." + quote(identifier(f.column())), f.value()));
		}
		for (String logic : rootLogic) {
			conditions.add(logicCondition("t0", logic));
		}
		appendWhere(sql, conditions);
	}

	private static String withReturning(StringBuilder sql) {
		return "WITH _w AS (" + sql + " RETURNING *) SELECT coalesce(json_agg(_w), '[]'::json)::text FROM _w";
	}

	// ---------------------------------------------------------------- RPC

	/**
	 * Gọi hàm {@code public.<tên>} với tham số đặt tên lấy từ một object JSON (tham số duy nhất của câu lệnh).
	 * Kết quả trả về dạng JSON giống PostgREST: giá trị đơn, object (kiểu composite) hoặc mảng (SETOF).
	 */
	static Statement rpc(PgCatalog.Function function, Set<String> argumentNames, String json) {
		List<String> args = new ArrayList<>();
		for (PgCatalog.Argument argument : function.arguments()) {
			if (!argumentNames.contains(argument.name())) {
				continue;
			}
			String name = identifier(argument.name());
			String type = argument.type();
			String value;
			if (type.equals("json") || type.equals("jsonb")) {
				value = "(_a.j->'" + name + "')::" + type;
			}
			else if (type.endsWith("[]")) {
				value = "CASE WHEN jsonb_typeof(_a.j->'" + name + "') = 'array' THEN ARRAY(SELECT jsonb_array_elements_text(_a.j->'"
						+ name + "'))::" + type + " END";
			}
			else {
				value = "(_a.j->>'" + name + "')::" + type;
			}
			args.add(quote(name) + " => " + value);
		}
		String call = "public." + quote(identifier(function.name())) + "(" + String.join(", ", args) + ")";
		String prefix = "WITH _a AS (SELECT ?::jsonb AS j) SELECT ";
		String sql;
		if (function.returnsSet()) {
			sql = prefix + "coalesce(json_agg(_f), '[]'::json)::text FROM _a CROSS JOIN LATERAL " + call + " _f";
		}
		else if (function.returnsComposite()) {
			sql = prefix + "row_to_json(_f)::text FROM _a CROSS JOIN LATERAL " + call + " _f";
		}
		else if (function.returnsVoid()) {
			sql = prefix + "'null'::text FROM _a CROSS JOIN LATERAL (SELECT " + call + ") _f";
		}
		else {
			sql = prefix + "to_json(" + call + ")::text FROM _a";
		}
		return new Statement(sql, List.of(json));
	}

	// ---------------------------------------------------------------- Bộ lọc

	private void readFilters(Map<String, String> query, boolean allowEmbedded) {
		for (Map.Entry<String, String> entry : query.entrySet()) {
			String key = entry.getKey();
			if (RESERVED_KEYS.contains(key)) {
				continue;
			}
			if (key.equals("and") || key.equals("or")) {
				rootLogic.add(key + entry.getValue());
				continue;
			}
			int dot = key.lastIndexOf('.');
			String path = dot < 0 ? "" : key.substring(0, dot);
			if (!path.isEmpty() && !allowEmbedded) {
				throw new SupabaseException(400, "PGRST100", "Không hỗ trợ lọc theo bảng nhúng ở câu lệnh ghi: " + key);
			}
			filtersByPath.computeIfAbsent(path, p -> new ArrayList<>())
				.add(new Filter(key.substring(dot + 1), entry.getValue()));
		}
	}

	/** Một điều kiện dạng {@code [not.]toán_tử.giá_trị} áp lên biểu thức cột. */
	private String condition(String column, String value) {
		boolean negate = false;
		String rest = value;
		if (rest.startsWith("not.")) {
			negate = true;
			rest = rest.substring(4);
		}
		int dot = rest.indexOf('.');
		if (dot < 0) {
			throw new SupabaseException(400, "PGRST100", "Bộ lọc không hợp lệ: " + value);
		}
		String operator = rest.substring(0, dot);
		String operand = rest.substring(dot + 1);
		String sql = switch (operator) {
			case "eq" -> column + " = " + param(operand);
			case "neq" -> column + " <> " + param(operand);
			case "gt" -> column + " > " + param(operand);
			case "gte" -> column + " >= " + param(operand);
			case "lt" -> column + " < " + param(operand);
			case "lte" -> column + " <= " + param(operand);
			case "like" -> column + " LIKE " + param(operand.replace('*', '%'));
			case "ilike" -> column + " ILIKE " + param(operand.replace('*', '%'));
			case "in" -> inList(column, operand);
			case "is" -> column + " IS " + isValue(operand);
			default -> throw new SupabaseException(400, "PGRST100", "Toán tử lọc không hỗ trợ: " + operator);
		};
		return negate ? "NOT (" + sql + ")" : sql;
	}

	private String inList(String column, String operand) {
		if (!operand.startsWith("(") || !operand.endsWith(")")) {
			throw new SupabaseException(400, "PGRST100", "Danh sách in. phải nằm trong ngoặc: " + operand);
		}
		List<String> values = splitTopLevel(operand.substring(1, operand.length() - 1));
		if (values.isEmpty()) {
			return "FALSE";
		}
		List<String> placeholders = new ArrayList<>();
		for (String v : values) {
			placeholders.add(param(unquote(v)));
		}
		return column + " IN (" + String.join(", ", placeholders) + ")";
	}

	private static String isValue(String operand) {
		return switch (operand.toLowerCase()) {
			case "null" -> "NULL";
			case "true" -> "TRUE";
			case "false" -> "FALSE";
			case "unknown" -> "UNKNOWN";
			default -> throw new SupabaseException(400, "PGRST100", "Giá trị is. không hợp lệ: " + operand);
		};
	}

	/** Biểu thức {@code and(...)} / {@code or(...)} lồng nhau, mỗi phần tử dạng {@code cột.toán_tử.giá_trị}. */
	private String logicCondition(String alias, String expression) {
		boolean negate = expression.startsWith("not.");
		String expr = negate ? expression.substring(4) : expression;
		String joiner;
		String body;
		if (expr.startsWith("and(") && expr.endsWith(")")) {
			joiner = " AND ";
			body = expr.substring(4, expr.length() - 1);
		}
		else if (expr.startsWith("or(") && expr.endsWith(")")) {
			joiner = " OR ";
			body = expr.substring(3, expr.length() - 1);
		}
		else {
			throw new SupabaseException(400, "PGRST100", "Biểu thức logic không hợp lệ: " + expression);
		}
		List<String> parts = new ArrayList<>();
		for (String item : splitTopLevel(body)) {
			if (item.startsWith("and(") || item.startsWith("or(") || item.startsWith("not.and(")
					|| item.startsWith("not.or(")) {
				parts.add(logicCondition(alias, item));
			}
			else {
				int dot = item.indexOf('.');
				if (dot < 0) {
					throw new SupabaseException(400, "PGRST100", "Điều kiện không hợp lệ: " + item);
				}
				String column = alias + "." + quote(identifier(item.substring(0, dot)));
				parts.add(condition(column, unquoteOperand(item.substring(dot + 1))));
			}
		}
		String sql = "(" + String.join(joiner, parts) + ")";
		return negate ? "NOT " + sql : sql;
	}

	private String orderBy(String alias, String order) {
		List<String> terms = new ArrayList<>();
		for (String term : splitTopLevel(order)) {
			String[] parts = term.split("\\.");
			StringBuilder sql = new StringBuilder(alias + "." + quote(identifier(parts[0])));
			for (int i = 1; i < parts.length; i++) {
				switch (parts[i]) {
					case "asc" -> sql.append(" ASC");
					case "desc" -> sql.append(" DESC");
					case "nullsfirst" -> sql.append(" NULLS FIRST");
					case "nullslast" -> sql.append(" NULLS LAST");
					default -> throw new SupabaseException(400, "PGRST100", "Sắp xếp không hợp lệ: " + term);
				}
			}
			terms.add(sql.toString());
		}
		return String.join(", ", terms);
	}

	private String param(String value) {
		params.add(value);
		return "?";
	}

	// ---------------------------------------------------------------- Phân tích select

	record SelectItem(String alias, String name, String cast, String hint, boolean inner, List<SelectItem> children) {

		boolean isEmbedded() {
			return children != null;
		}

		String outputName() {
			return alias != null ? alias : name;
		}

	}

	static List<SelectItem> parseSelect(String select) {
		List<SelectItem> items = new ArrayList<>();
		for (String raw : splitTopLevel(select)) {
			String part = raw.trim();
			if (part.isEmpty()) {
				continue;
			}
			int paren = part.indexOf('(');
			if (paren >= 0) {
				if (!part.endsWith(")")) {
					throw new SupabaseException(400, "PGRST100", "select không hợp lệ: " + part);
				}
				String head = part.substring(0, paren);
				List<SelectItem> children = parseSelect(part.substring(paren + 1, part.length() - 1));
				String alias = null;
				int colon = head.indexOf(':');
				if (colon >= 0) {
					alias = head.substring(0, colon);
					head = head.substring(colon + 1);
				}
				String[] segments = head.split("!");
				String hint = null;
				boolean inner = false;
				for (int i = 1; i < segments.length; i++) {
					if (segments[i].equals("inner")) {
						inner = true;
					}
					else if (!segments[i].equals("left")) {
						hint = segments[i];
					}
				}
				items.add(new SelectItem(alias, segments[0], null, hint, inner, children.isEmpty()
						? List.of(new SelectItem(null, "*", null, null, false, null)) : children));
			}
			else {
				String cast = null;
				int castAt = part.indexOf("::");
				if (castAt >= 0) {
					cast = part.substring(castAt + 2);
					part = part.substring(0, castAt);
				}
				String alias = null;
				int colon = part.indexOf(':');
				if (colon >= 0) {
					alias = part.substring(0, colon);
					part = part.substring(colon + 1);
				}
				items.add(new SelectItem(alias, part, cast, null, false, null));
			}
		}
		return items;
	}

	// ---------------------------------------------------------------- Tiện ích

	/** Tách theo dấu phẩy ở cấp ngoài cùng, bỏ qua dấu phẩy nằm trong ngoặc hoặc trong "...". */
	static List<String> splitTopLevel(String text) {
		List<String> parts = new ArrayList<>();
		int depth = 0;
		boolean quoted = false;
		StringBuilder current = new StringBuilder();
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == '"') {
				quoted = !quoted;
			}
			else if (!quoted && c == '(') {
				depth++;
			}
			else if (!quoted && c == ')') {
				depth--;
			}
			if (c == ',' && depth == 0 && !quoted) {
				parts.add(current.toString());
				current.setLength(0);
			}
			else {
				current.append(c);
			}
		}
		if (!current.isEmpty()) {
			parts.add(current.toString());
		}
		return parts;
	}

	private static String unquote(String value) {
		String v = value.trim();
		if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
			return v.substring(1, v.length() - 1);
		}
		return v;
	}

	/** {@code op."giá trị"} → {@code op.giá trị} (giá trị trong ngoặc kép ở biểu thức and/or). */
	private static String unquoteOperand(String operand) {
		String prefix = operand.startsWith("not.") ? "not." : "";
		String rest = operand.substring(prefix.length());
		int dot = rest.indexOf('.');
		if (dot < 0) {
			return operand;
		}
		return prefix + rest.substring(0, dot + 1) + unquote(rest.substring(dot + 1));
	}

	private static void appendWhere(StringBuilder sql, List<String> conditions) {
		if (!conditions.isEmpty()) {
			sql.append(" WHERE ").append(String.join(" AND ", conditions));
		}
	}

	private static void appendNumber(StringBuilder sql, String keyword, String value) {
		if (value == null || value.isBlank()) {
			return;
		}
		try {
			sql.append(keyword).append(Math.max(0, Integer.parseInt(value.trim())));
		}
		catch (NumberFormatException ex) {
			throw new SupabaseException(400, "PGRST100", "Giá trị" + keyword + "không hợp lệ: " + value);
		}
	}

	private String nextAlias() {
		return "t" + aliasSeq++;
	}

	static String identifier(String name) {
		String trimmed = name == null ? "" : name.trim();
		if (!IDENTIFIER.matcher(trimmed).matches()) {
			throw new SupabaseException(400, "PGRST100", "Tên bảng/cột không hợp lệ: " + name);
		}
		return trimmed;
	}

	private static String typeName(String type) {
		String trimmed = type.trim();
		if (!TYPE_NAME.matcher(trimmed).matches()) {
			throw new SupabaseException(400, "PGRST100", "Kiểu ép không hợp lệ: " + type);
		}
		return trimmed;
	}

	static String quote(String identifier) {
		return "\"" + identifier + "\"";
	}

	private static String quotedList(List<String> columns) {
		return String.join(", ", columns.stream().map(c -> quote(identifier(c))).toList());
	}

	private static List<String> splitIdentifiers(String csv) {
		return splitTopLevel(csv).stream().map(PostgrestSql::identifier).toList();
	}

	private record Filter(String column, String value) {
	}

}
