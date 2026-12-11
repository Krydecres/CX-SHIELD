package com.cxshield.backend.supabase;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * Đọc/ghi CSDL qua JDBC với vai trò {@code service_role} (bỏ qua RLS). Chỉ dùng cho việc không có người đăng
 * nhập: gửi cảnh báo khi khách góp ý, xác nhận thanh toán từ cổng, cập nhật số liệu định kỳ.
 * Luồng có người đăng nhập phải dùng {@link SupabaseDataClient} để RLS vẫn áp dụng.
 */
@Component
public class SupabaseAdminClient {

	private final JdbcPostgrest db;
	private final JsonMapper jsonMapper;
	private final boolean enabled;

	public SupabaseAdminClient(JdbcPostgrest db, JsonMapper jsonMapper,
			@Value("${spring.datasource.password:}") String databasePassword) {
		this.db = db;
		this.jsonMapper = jsonMapper;
		this.enabled = databasePassword != null && !databasePassword.isBlank();
	}

	/** Có cấu hình kết nối JDBC (DB_PASSWORD) hay chưa. */
	public boolean isEnabled() {
		return enabled;
	}

	public <T> List<T> select(String table, Map<String, String> query, ParameterizedTypeReference<List<T>> type) {
		return readList(db.select(JdbcPostgrest.RoleContext.SERVICE_ROLE, table, query), type);
	}

	public <T> List<T> insert(String table, Object body, ParameterizedTypeReference<List<T>> type) {
		return readList(db.insert(JdbcPostgrest.RoleContext.SERVICE_ROLE, table, body, true, null), type);
	}

	public void insertWithoutReturn(String table, Object body) {
		db.insert(JdbcPostgrest.RoleContext.SERVICE_ROLE, table, body, false, null);
	}

	public void update(String table, Map<String, String> filter, Object body) {
		db.update(JdbcPostgrest.RoleContext.SERVICE_ROLE, table, filter, body, false);
	}

	/**
	 * Ghi đè dòng trùng theo ràng buộc UNIQUE {@code onConflict}.
	 */
	public void upsert(String table, String onConflict, Object body) {
		db.insert(JdbcPostgrest.RoleContext.SERVICE_ROLE, table, body, false, onConflict);
	}

	/**
	 * Xoá dòng theo bộ lọc bằng quyền service role (bỏ qua RLS).
	 */
	public void delete(String table, Map<String, String> filter) {
		db.delete(JdbcPostgrest.RoleContext.SERVICE_ROLE, table, filter);
	}

	public <T> T rpc(String function, Object args, Class<T> type) {
		String json = db.rpc(JdbcPostgrest.RoleContext.SERVICE_ROLE, function, args);
		return json == null ? null : jsonMapper.readValue(json, type);
	}

	private <T> List<T> readList(String json, ParameterizedTypeReference<List<T>> type) {
		if (json == null) {
			return List.of();
		}
		List<T> rows = jsonMapper.readValue(json, jsonMapper.getTypeFactory().constructType(type.getType()));
		return rows == null ? List.of() : rows;
	}

}
