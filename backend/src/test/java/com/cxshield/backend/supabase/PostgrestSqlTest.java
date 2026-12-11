package com.cxshield.backend.supabase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

class PostgrestSqlTest {

	/** subscriptions → plans (nhiều-một), survey_responses → survey_sessions (nhiều-một), branches → metrics (một-nhiều). */
	private static final PostgrestSql.Relations RELATIONS = (parent, embedded, hint) -> switch (parent + ">" + embedded) {
		case "subscriptions>plans" -> new PgCatalog.Relation(true, List.of("plan_id"), List.of("id"));
		case "survey_responses>survey_sessions" -> new PgCatalog.Relation(true, List.of("session_id"), List.of("id"));
		case "metrics>branches" -> new PgCatalog.Relation(true, List.of("branch_id"), List.of("id"));
		case "branches>metrics" -> new PgCatalog.Relation(false, List.of("id"), List.of("branch_id"));
		default -> throw new SupabaseException(400, "PGRST200", "no relation");
	};

	@Test
	void selectBuildsColumnsFiltersOrderAndLimitWithParameters() {
		Map<String, String> query = new LinkedHashMap<>();
		query.put("select", "id,name");
		query.put("business_id", "eq.b-1");
		query.put("deleted_at", "is.null");
		query.put("order", "created_at.desc,name.asc.nullslast");
		query.put("limit", "10");
		query.put("offset", "20");

		PostgrestSql.Statement st = PostgrestSql.select(RELATIONS, "branches", query);

		assertThat(st.sql()).isEqualTo("SELECT coalesce(json_agg(_r), '[]'::json)::text FROM (SELECT t0.\"id\" AS \"id\", "
				+ "t0.\"name\" AS \"name\" FROM public.\"branches\" t0 WHERE t0.\"business_id\" = ? AND t0.\"deleted_at\" IS NULL "
				+ "ORDER BY t0.\"created_at\" DESC, t0.\"name\" ASC NULLS LAST LIMIT 10 OFFSET 20) _r");
		assertThat(st.params()).containsExactly("b-1");
	}

	@Test
	void selectDefaultsToAllColumns() {
		PostgrestSql.Statement st = PostgrestSql.select(RELATIONS, "plans", Map.of());

		assertThat(st.sql()).contains("SELECT t0.* FROM public.\"plans\" t0) _r");
		assertThat(st.params()).isEmpty();
	}

	@Test
	void supportsComparisonInLikeAndNegatedOperators() {
		Map<String, String> query = new LinkedHashMap<>();
		query.put("a", "neq.x");
		query.put("b", "gt.1");
		query.put("c", "lte.2");
		query.put("d", "in.(p,\"q,r\")");
		query.put("e", "ilike.*abc*");
		query.put("f", "not.is.null");
		query.put("g", "in.()");
		query.put("h", "lt.3");
		query.put("i", "gte.4");
		query.put("j", "like.a*");
		query.put("k", "is.true");

		PostgrestSql.Statement st = PostgrestSql.select(RELATIONS, "t", query);

		assertThat(st.sql()).contains("t0.\"a\" <> ?", "t0.\"b\" > ?", "t0.\"c\" <= ?", "t0.\"d\" IN (?, ?)",
				"t0.\"e\" ILIKE ?", "NOT (t0.\"f\" IS NULL)", "FALSE", "t0.\"h\" < ?", "t0.\"i\" >= ?",
				"t0.\"j\" LIKE ?", "t0.\"k\" IS TRUE");
		assertThat(st.params()).containsExactly("x", "1", "2", "p", "q,r", "%abc%", "3", "4", "a%");
	}

	@Test
	void manyToOneEmbedBecomesJsonObjectSubquery() {
		Map<String, String> query = new LinkedHashMap<>();
		query.put("select", "id,plans(name)");
		query.put("business_id", "eq.b-1");

		PostgrestSql.Statement st = PostgrestSql.select(RELATIONS, "subscriptions", query);

		assertThat(st.sql()).contains("(SELECT row_to_json(t2) FROM (SELECT t1.\"name\" AS \"name\" FROM public.\"plans\" t1 "
				+ "WHERE t1.\"id\" = t0.\"plan_id\" LIMIT 1) t2) AS \"plans\"");
		assertThat(st.params()).containsExactly("b-1");
	}

	@Test
	void oneToManyEmbedBecomesJsonArray() {
		PostgrestSql.Statement st = PostgrestSql.select(RELATIONS, "branches", Map.of("select", "id,metrics(*)"));

		assertThat(st.sql()).contains("coalesce((SELECT json_agg(t2) FROM (SELECT t1.* FROM public.\"metrics\" t1 "
				+ "WHERE t1.\"branch_id\" = t0.\"id\") t2), '[]'::json) AS \"metrics\"");
	}

	@Test
	void innerEmbedWithFilterAddsExistsAndKeepsParameterOrder() {
		Map<String, String> query = new LinkedHashMap<>();
		query.put("select", "star_rating,survey_sessions!inner(branch_id)");
		query.put("survey_sessions.branch_id", "eq.br-1");
		query.put("rated_at", "gte.2026-12-01T00:00:00Z");

		PostgrestSql.Statement st = PostgrestSql.select(RELATIONS, "survey_responses", query);

		assertThat(st.sql()).contains("WHERE t1.\"id\" = t0.\"session_id\" AND t1.\"branch_id\" = ? LIMIT 1",
				"t0.\"rated_at\" >= ? AND EXISTS (SELECT 1 FROM public.\"survey_sessions\" t3 WHERE t3.\"id\" = t0.\"session_id\" "
						+ "AND t3.\"branch_id\" = ?)");
		// Thứ tự tham số: filter trong cột nhúng, filter gốc, filter trong EXISTS.
		assertThat(st.params()).containsExactly("br-1", "2026-12-01T00:00:00Z", "br-1");
	}

	@Test
	void andOrGroupsAreTranslated() {
		Map<String, String> query = new LinkedHashMap<>();
		query.put("and", "(period_start.gte.2026-01-01,period_start.lte.2026-01-31)");
		query.put("or", "(object_id.ilike.*x*,reason.ilike.*x*,and(a.eq.1,b.not.eq.2))");

		PostgrestSql.Statement st = PostgrestSql.select(RELATIONS, "metrics", query);

		assertThat(st.sql()).contains("(t0.\"period_start\" >= ? AND t0.\"period_start\" <= ?)",
				"(t0.\"object_id\" ILIKE ? OR t0.\"reason\" ILIKE ? OR (t0.\"a\" = ? AND NOT (t0.\"b\" = ?)))");
		assertThat(st.params()).containsExactly("2026-01-01", "2026-01-31", "%x%", "%x%", "1", "2");
	}

	@Test
	void aliasAndCastInSelect() {
		PostgrestSql.Statement st = PostgrestSql.select(RELATIONS, "t", Map.of("select", "total:amount::text"));

		assertThat(st.sql()).contains("(t0.\"amount\")::text AS \"total\"");
	}

	@Test
	void rejectsInvalidIdentifiersAndOperators() {
		assertThatThrownBy(() -> PostgrestSql.select(RELATIONS, "t; drop table x", Map.of()))
			.isInstanceOf(SupabaseException.class)
			.hasMessageContaining("không hợp lệ");
		assertThatThrownBy(() -> PostgrestSql.select(RELATIONS, "t", Map.of("select", "id\"--")))
			.isInstanceOf(SupabaseException.class);
		assertThatThrownBy(() -> PostgrestSql.select(RELATIONS, "t", Map.of("id", "regex.x")))
			.isInstanceOf(SupabaseException.class)
			.hasMessageContaining("regex");
		assertThatThrownBy(() -> PostgrestSql.select(RELATIONS, "t", Map.of("limit", "abc")))
			.isInstanceOf(SupabaseException.class);
		assertThatThrownBy(() -> PostgrestSql.select(RELATIONS, "t", Map.of("order", "id.sideways")))
			.isInstanceOf(SupabaseException.class);
		assertThatThrownBy(() -> PostgrestSql.select(RELATIONS, "t", Map.of("id", "is.maybe")))
			.isInstanceOf(SupabaseException.class);
		assertThatThrownBy(() -> PostgrestSql.select(RELATIONS, "t", Map.of("id", "noop")))
			.isInstanceOf(SupabaseException.class);
	}

	@Test
	void insertUsesOnlyProvidedColumnsAndCanReturnRows() {
		PostgrestSql.Statement st = PostgrestSql.insert("branches", List.of("name", "business_id"), "[{}]", true, null);

		assertThat(st.sql()).isEqualTo("WITH _w AS (INSERT INTO public.\"branches\" (\"name\", \"business_id\") SELECT \"name\", "
				+ "\"business_id\" FROM json_populate_recordset(NULL::public.\"branches\", ?::json) RETURNING *) "
				+ "SELECT coalesce(json_agg(_w), '[]'::json)::text FROM _w");
		assertThat(st.params()).containsExactly("[{}]");
	}

	@Test
	void upsertUpdatesNonConflictColumns() {
		PostgrestSql.Statement st = PostgrestSql.insert("metrics", List.of("branch_id", "period_start", "value"), "[]",
				false, "branch_id,period_start");

		assertThat(st.sql()).endsWith("ON CONFLICT (\"branch_id\", \"period_start\") DO UPDATE SET \"value\" = EXCLUDED.\"value\"");
		assertThat(PostgrestSql.insert("m", List.of("id"), "[]", false, "id").sql()).endsWith("DO NOTHING");
		assertThat(PostgrestSql.insert("m", List.of(), "[]", false, null).sql()).endsWith("DEFAULT VALUES");
	}

	@Test
	void updateSetsColumnsFromJsonAndFilters() {
		PostgrestSql.Statement single = PostgrestSql.update(RELATIONS, "branches", Map.of("id", "eq.1"), List.of("name"),
				"{\"name\":\"A\"}", false);
		PostgrestSql.Statement many = PostgrestSql.update(RELATIONS, "branches", Map.of("id", "eq.1"),
				List.of("name", "phone"), "{}", true);

		assertThat(single.sql()).isEqualTo("UPDATE public.\"branches\" t0 SET \"name\" = (SELECT \"name\" FROM "
				+ "json_populate_record(NULL::public.\"branches\", ?::json)) WHERE t0.\"id\" = ?");
		assertThat(single.params()).containsExactly("{\"name\":\"A\"}", "1");
		assertThat(many.sql()).startsWith("WITH _w AS (UPDATE public.\"branches\" t0 SET (\"name\", \"phone\") = (SELECT");
		assertThatThrownBy(() -> PostgrestSql.update(RELATIONS, "b", Map.of(), List.of(), "{}", false))
			.isInstanceOf(SupabaseException.class);
		assertThatThrownBy(() -> PostgrestSql.update(RELATIONS, "b", Map.of("x.y", "eq.1"), List.of("a"), "{}", false))
			.isInstanceOf(SupabaseException.class);
	}

	@Test
	void deleteFilters() {
		PostgrestSql.Statement st = PostgrestSql.delete(RELATIONS, "push_devices", Map.of("token", "eq.abc"));

		assertThat(st.sql()).isEqualTo("DELETE FROM public.\"push_devices\" t0 WHERE t0.\"token\" = ?");
		assertThat(st.params()).containsExactly("abc");
	}

	@Test
	void rpcCastsNamedArgumentsFromJson() {
		PgCatalog.Function fn = new PgCatalog.Function("upsert_staff_membership",
				List.of(new PgCatalog.Argument("p_business_id", "uuid"), new PgCatalog.Argument("p_branch_ids", "uuid[]"),
						new PgCatalog.Argument("p_meta", "jsonb"), new PgCatalog.Argument("p_unused", "text")),
				false, "b", "uuid");

		PostgrestSql.Statement st = PostgrestSql.rpc(fn, Set.of("p_business_id", "p_branch_ids", "p_meta"), "{}");

		assertThat(st.sql()).isEqualTo("WITH _a AS (SELECT ?::jsonb AS j) SELECT to_json(public.\"upsert_staff_membership\"("
				+ "\"p_business_id\" => (_a.j->>'p_business_id')::uuid, \"p_branch_ids\" => CASE WHEN "
				+ "jsonb_typeof(_a.j->'p_branch_ids') = 'array' THEN ARRAY(SELECT jsonb_array_elements_text(_a.j->'p_branch_ids'))::uuid[] END, "
				+ "\"p_meta\" => (_a.j->'p_meta')::jsonb))::text FROM _a");
		assertThat(st.params()).containsExactly("{}");
	}

	@Test
	void rpcShapesSetCompositeAndVoidResults() {
		List<PgCatalog.Argument> none = List.of();
		assertThat(PostgrestSql.rpc(new PgCatalog.Function("f", none, true, "c", "x"), Set.of(), "{}").sql())
			.contains("coalesce(json_agg(_f), '[]'::json)::text FROM _a CROSS JOIN LATERAL public.\"f\"() _f");
		assertThat(PostgrestSql.rpc(new PgCatalog.Function("f", none, false, "c", "x"), Set.of(), "{}").sql())
			.contains("row_to_json(_f)::text");
		assertThat(PostgrestSql.rpc(new PgCatalog.Function("f", none, false, "p", "void"), Set.of(), "{}").sql())
			.contains("'null'::text");
	}

	@Test
	void splitTopLevelRespectsParenthesesAndQuotes() {
		assertThat(PostgrestSql.splitTopLevel("a,b(c,d),\"e,f\"")).containsExactly("a", "b(c,d)", "\"e,f\"");
	}

}
