package com.cxshield.backend.audit;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.audit.dto.AuditDtos.AuditLogFilter;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Truy cập bảng audit_logs: đọc qua JWT (tuân thủ RLS) và ghi chỉ qua service_role.
 */
@Repository
public class AuditLogRepository {

	private static final Logger log = LoggerFactory.getLogger(AuditLogRepository.class);

	private static final String AUDIT_LOG_SELECT = """
			select a.id, a.business_id, a.actor_user_id, a.actor_role, a.action, a.object_type, a.object_id,
			       a.before_data, a.after_data, a.branch_id, a.reason, a.created_at,
			       (select json_build_object('email', u.email, 'full_name', u.full_name)
			          from users u where u.id = a.actor_user_id) as users,
			       (select json_build_object('name', b.name) from branches b where b.id = a.branch_id) as branches
			from audit_logs a
			""";

	private final Db db;

	public AuditLogRepository(Db db) {
		this.db = db;
	}

	public List<AuditLogRow> findLogs(String token, UUID businessId, AuditLogFilter filter, Set<UUID> allowedBranchIds,
			boolean ownerAccess, int limit, int offset) {
		if (!ownerAccess && (allowedBranchIds == null || allowedBranchIds.isEmpty())) {
			return List.of();
		}

		StringBuilder sql = new StringBuilder(AUDIT_LOG_SELECT).append(" where a.business_id = ?");
		List<Object> args = new ArrayList<>();
		args.add(businessId);

		if (!ownerAccess) {
			sql.append(" and a.branch_id = any(?::uuid[])");
			args.add(allowedBranchIds);
		}
		if (filter.branchId() != null) {
			sql.append(" and a.branch_id = ?");
			args.add(filter.branchId());
		}
		if (filter.action() != null && !filter.action().isBlank()) {
			sql.append(" and a.action = ?");
			args.add(filter.action().trim().toUpperCase());
		}
		if (filter.objectType() != null && !filter.objectType().isBlank()) {
			sql.append(" and a.object_type = ?");
			args.add(filter.objectType().trim().toUpperCase());
		}
		if (filter.actorUserId() != null) {
			sql.append(" and a.actor_user_id = ?");
			args.add(filter.actorUserId());
		}
		if (filter.from() != null) {
			sql.append(" and a.created_at >= ?::timestamptz");
			args.add(filter.from());
		}
		if (filter.to() != null) {
			sql.append(" and a.created_at <= ?::timestamptz");
			args.add(filter.to());
		}
		if (filter.q() != null && !filter.q().isBlank()) {
			String pattern = "%" + escapeLike(filter.q().trim()) + "%";
			sql.append(" and (a.object_id ilike ? or a.reason ilike ? or a.object_type ilike ?)");
			args.add(pattern);
			args.add(pattern);
			args.add(pattern);
		}
		sql.append(" order by a.created_at desc limit ? offset ?");
		args.add(limit);
		args.add(offset);
		return db.list(db.user(token), AuditLogRow.class, sql.toString(), args.toArray());
	}

	public void insertLog(Map<String, Object> body) {
		if (!db.isEnabled()) {
			log.warn("Bỏ qua ghi audit_logs vì DB_PASSWORD (kết nối JDBC) chưa được cấu hình.");
			return;
		}
		db.insert(db.service(), "audit_logs", body);
	}

	/** Thoát ký tự đặc biệt của LIKE để chuỗi tìm kiếm được so khớp nguyên văn. */
	private static String escapeLike(String raw) {
		return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record AuditLogRow(UUID id, @JsonProperty("business_id") UUID businessId,
			@JsonProperty("actor_user_id") UUID actorUserId, @JsonProperty("actor_role") String actorRole, String action,
			@JsonProperty("object_type") String objectType, @JsonProperty("object_id") String objectId,
			@JsonProperty("before_data") Map<String, Object> beforeData,
			@JsonProperty("after_data") Map<String, Object> afterData, @JsonProperty("branch_id") UUID branchId,
			String reason, @JsonProperty("created_at") OffsetDateTime createdAt, ActorUserRef users,
			BranchNameRef branches) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ActorUserRef(String email, @JsonProperty("full_name") String fullName) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BranchNameRef(String name) {
	}

}
