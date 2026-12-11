package com.cxshield.backend.supabase;

import java.sql.Array;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Đọc khoá ngoại và chữ ký hàm của schema public từ catalog PostgreSQL, lưu đệm sau lần đọc đầu.
 * Dùng để dựng câu JOIN cho tài nguyên nhúng (vd. {@code plans(name)}) và lời gọi hàm (rpc).
 */
class PgCatalog implements PostgrestSql.Relations {

	private static final String FOREIGN_KEYS_SQL = """
			select c.conname, cl.relname as src_table, rcl.relname as tgt_table,
			       array_agg(a.attname::text order by k.ord) as src_cols,
			       array_agg(ra.attname::text order by k.ord) as tgt_cols
			from pg_constraint c
			join pg_class cl on cl.oid = c.conrelid
			join pg_namespace n on n.oid = cl.relnamespace
			join pg_class rcl on rcl.oid = c.confrelid
			join pg_namespace rn on rn.oid = rcl.relnamespace
			cross join lateral unnest(c.conkey, c.confkey) with ordinality as k(src_att, tgt_att, ord)
			join pg_attribute a on a.attrelid = c.conrelid and a.attnum = k.src_att
			join pg_attribute ra on ra.attrelid = c.confrelid and ra.attnum = k.tgt_att
			where c.contype = 'f' and n.nspname = 'public' and rn.nspname = 'public'
			group by c.conname, cl.relname, rcl.relname
			""";

	private static final String FUNCTIONS_SQL = """
			select coalesce(p.proargmodes::text[], array_fill('i'::text, array[p.pronargs::int])) as modes,
			       coalesce(p.proargnames, array[]::text[]) as names,
			       array(select format_type(u.t, null) from unnest(coalesce(p.proallargtypes, p.proargtypes::oid[]))
			             with ordinality as u(t, o) order by u.o) as types,
			       p.proretset, t.typtype, format_type(p.prorettype, null) as ret
			from pg_proc p
			join pg_namespace n on n.oid = p.pronamespace
			join pg_type t on t.oid = p.prorettype
			where n.nspname = 'public' and p.proname = ?
			""";

	private final JdbcTemplate jdbc;
	private volatile List<ForeignKey> foreignKeys;
	private final Map<String, List<Function>> functions = new ConcurrentHashMap<>();

	PgCatalog(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Tìm quan hệ giữa bảng cha và tài nguyên nhúng. {@code hint} là tên ràng buộc hoặc tên cột khoá ngoại
	 * khi hai bảng có nhiều khoá ngoại với nhau.
	 */
	@Override
	public Relation relation(String parent, String embedded, String hint) {
		List<Relation> candidates = new ArrayList<>();
		for (ForeignKey fk : foreignKeys()) {
			if (hint != null && !fk.name().equals(hint) && !fk.sourceColumns().contains(hint)) {
				continue;
			}
			if (fk.sourceTable().equals(parent) && fk.targetTable().equals(embedded)) {
				candidates.add(new Relation(true, fk.sourceColumns(), fk.targetColumns()));
			}
			else if (fk.sourceTable().equals(embedded) && fk.targetTable().equals(parent)) {
				candidates.add(new Relation(false, fk.targetColumns(), fk.sourceColumns()));
			}
		}
		if (candidates.isEmpty()) {
			throw new SupabaseException(400, "PGRST200",
					"Không tìm thấy quan hệ giữa '" + parent + "' và '" + embedded + "'");
		}
		if (candidates.size() > 1) {
			throw new SupabaseException(400, "PGRST201",
					"Có nhiều quan hệ giữa '" + parent + "' và '" + embedded + "', cần chỉ rõ bằng !<tên khoá ngoại>");
		}
		return candidates.get(0);
	}

	List<Function> functions(String name) {
		return functions.computeIfAbsent(name, this::loadFunctions);
	}

	private List<ForeignKey> foreignKeys() {
		List<ForeignKey> cached = foreignKeys;
		if (cached == null) {
			cached = jdbc.query(FOREIGN_KEYS_SQL, (rs, i) -> new ForeignKey(rs.getString("conname"),
					rs.getString("src_table"), rs.getString("tgt_table"), strings(rs.getArray("src_cols")),
					strings(rs.getArray("tgt_cols"))));
			foreignKeys = cached;
		}
		return cached;
	}

	private List<Function> loadFunctions(String name) {
		return jdbc.query(FUNCTIONS_SQL, (rs, i) -> {
			List<String> modes = strings(rs.getArray("modes"));
			List<String> names = strings(rs.getArray("names"));
			List<String> types = strings(rs.getArray("types"));
			List<Argument> args = new ArrayList<>();
			for (int k = 0; k < types.size(); k++) {
				String mode = k < modes.size() ? modes.get(k) : "i";
				if (("i".equals(mode) || "b".equals(mode) || "v".equals(mode)) && k < names.size()) {
					args.add(new Argument(names.get(k), types.get(k)));
				}
			}
			return new Function(name, args, rs.getBoolean("proretset"), rs.getString("typtype"), rs.getString("ret"));
		}, name);
	}

	private static List<String> strings(Array array) throws SQLException {
		if (array == null) {
			return List.of();
		}
		Object[] values = (Object[]) array.getArray();
		return Arrays.stream(values).map(String::valueOf).toList();
	}

	record ForeignKey(String name, String sourceTable, String targetTable, List<String> sourceColumns,
			List<String> targetColumns) {
	}

	/**
	 * {@code manyToOne}: bảng cha giữ khoá ngoại tới bảng nhúng (trả về một object). Ngược lại trả về mảng.
	 * {@code parentColumns} và {@code embeddedColumns} là các cặp cột dùng để nối.
	 */
	record Relation(boolean manyToOne, List<String> parentColumns, List<String> embeddedColumns) {
	}

	record Argument(String name, String type) {
	}

	record Function(String name, List<Argument> arguments, boolean returnsSet, String returnTypeKind,
			String returnType) {

		boolean returnsComposite() {
			return "c".equals(returnTypeKind);
		}

		boolean returnsVoid() {
			return "void".equals(returnType);
		}

	}

}
