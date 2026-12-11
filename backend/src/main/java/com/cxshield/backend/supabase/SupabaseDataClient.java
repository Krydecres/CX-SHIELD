package com.cxshield.backend.supabase;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * Đọc/ghi CSDL Supabase Postgres qua JDBC thay cho người đang đăng nhập.
 * Access token (JWT do Supabase Auth cấp) được Spring Security xác minh chữ ký rồi đưa vào giao dịch
 * dưới dạng {@code request.jwt.claims} với vai trò {@code authenticated}, nên các RLS policy trên CSDL
 * vẫn áp dụng đúng như khi còn gọi Supabase Data API.
 */
@Component
public class SupabaseDataClient {

	private final JdbcPostgrest db;
	private final JsonMapper jsonMapper;
	private final JwtDecoder jwtDecoder;

	public SupabaseDataClient(JdbcPostgrest db, JsonMapper jsonMapper, JwtDecoder jwtDecoder) {
		this.db = db;
		this.jsonMapper = jsonMapper;
		this.jwtDecoder = jwtDecoder;
	}

	public <T> List<T> select(String accessToken, String table, Map<String, String> query,
			ParameterizedTypeReference<List<T>> type) {
		return readList(db.select(context(accessToken), table, query), type.getType());
	}

	public <T> List<T> insert(String accessToken, String table, Object body, ParameterizedTypeReference<List<T>> type) {
		return readList(db.insert(context(accessToken), table, body, true, null), type.getType());
	}

	/**
	 * Insert không đọc lại dòng mới. Dùng khi SELECT policy của bảng chưa thấy dòng vừa tạo
	 * trong cùng câu lệnh (ví dụ branches: policy kiểm tra quyền dựa trên chính bảng branches).
	 */
	public void insertWithoutReturn(String accessToken, String table, Object body) {
		db.insert(context(accessToken), table, body, false, null);
	}

	public <T> List<T> update(String accessToken, String table, Map<String, String> filter, Object body,
			ParameterizedTypeReference<List<T>> type) {
		return readList(db.update(context(accessToken), table, filter, body, true), type.getType());
	}

	public void delete(String accessToken, String table, Map<String, String> filter) {
		db.delete(context(accessToken), table, filter);
	}

	public <T> T rpc(String accessToken, String function, Object args, Class<T> type) {
		String json = db.rpc(context(accessToken), function, args);
		return json == null ? null : jsonMapper.readValue(json, type);
	}

	private <T> List<T> readList(String json, Type type) {
		if (json == null) {
			return List.of();
		}
		List<T> rows = jsonMapper.readValue(json, jsonMapper.getTypeFactory().constructType(type));
		return rows == null ? List.of() : rows;
	}

	/**
	 * Xác minh access token rồi dựng vai trò cho giao dịch. Token rỗng hoặc không phải JWT được coi là khách
	 * ({@code anon}), giống khi gọi Data API chỉ bằng publishable key.
	 */
	JdbcPostgrest.RoleContext context(String accessToken) {
		if (accessToken == null || accessToken.isBlank() || accessToken.chars().filter(c -> c == '.').count() != 2) {
			return JdbcPostgrest.RoleContext.ANON;
		}
		Jwt jwt;
		try {
			jwt = jwtDecoder.decode(accessToken);
		}
		catch (JwtException ex) {
			throw new SupabaseException(401, "PGRST301", "JWT không hợp lệ: " + ex.getMessage());
		}
		String role = jwt.getClaimAsString("role");
		if (!"authenticated".equals(role) && !"anon".equals(role)) {
			throw new SupabaseException(401, "PGRST301", "Vai trò trong JWT không được phép: " + role);
		}
		String payload = accessToken.split("\\.")[1];
		String claims = new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8);
		return new JdbcPostgrest.RoleContext(role, claims);
	}

}
