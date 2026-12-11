package com.cxshield.backend.audit;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.audit.dto.AuditDtos.AuditLogFilter;
import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.cxshield.backend.supabase.SupabaseDataClient;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Truy cập bảng audit_logs: đọc qua JWT (tuân thủ RLS) và ghi chỉ qua service_role.
 */
@Repository
public class AuditLogRepository {

	private static final Logger log = LoggerFactory.getLogger(AuditLogRepository.class);

	private static final ParameterizedTypeReference<List<AuditLogRow>> AUDIT_LOG_ROWS = new ParameterizedTypeReference<>() {
	};

	private static final String AUDIT_LOG_COLUMNS = "id,business_id,actor_user_id,actor_role,action,object_type,"
			+ "object_id,before_data,after_data,branch_id,reason,created_at,users(email,full_name),branches(name)";

	private final SupabaseDataClient supabase;
	private final SupabaseAdminClient supabaseAdmin;

	public AuditLogRepository(SupabaseDataClient supabase, SupabaseAdminClient supabaseAdmin) {
		this.supabase = supabase;
		this.supabaseAdmin = supabaseAdmin;
	}

	public List<AuditLogRow> findLogs(String token, UUID businessId, AuditLogFilter filter, Set<UUID> allowedBranchIds,
			boolean ownerAccess, int limit, int offset) {
		if (!ownerAccess && (allowedBranchIds == null || allowedBranchIds.isEmpty())) {
			return List.of();
		}

		Map<String, String> query = new LinkedHashMap<>();
		query.put("select", AUDIT_LOG_COLUMNS);
		query.put("business_id", "eq." + businessId);
		query.put("order", "created_at.desc");
		query.put("limit", String.valueOf(limit));
		query.put("offset", String.valueOf(offset));

		if (!ownerAccess) {
			String joinedIds = allowedBranchIds.stream().map(UUID::toString).collect(Collectors.joining(","));
			query.put("branch_id", "in.(" + joinedIds + ")");
		}
		else if (filter.branchId() != null) {
			query.put("branch_id", "eq." + filter.branchId());
		}

		if (filter.branchId() != null && !ownerAccess) {
			query.put("branch_id", "eq." + filter.branchId());
		}
		if (filter.action() != null && !filter.action().isBlank()) {
			query.put("action", "eq." + filter.action().trim().toUpperCase());
		}
		if (filter.objectType() != null && !filter.objectType().isBlank()) {
			query.put("object_type", "eq." + filter.objectType().trim().toUpperCase());
		}
		if (filter.actorUserId() != null) {
			query.put("actor_user_id", "eq." + filter.actorUserId());
		}
		if (filter.from() != null && filter.to() != null) {
			query.put("and", "(created_at.gte." + filter.from() + ",created_at.lte." + filter.to() + ")");
		}
		else if (filter.from() != null) {
			query.put("created_at", "gte." + filter.from());
		}
		else if (filter.to() != null) {
			query.put("created_at", "lte." + filter.to());
		}

		if (filter.q() != null && !filter.q().isBlank()) {
			String sanitized = sanitizePostgrestSearch(filter.q());
			if (!sanitized.isEmpty()) {
				query.put("or", "(object_id.ilike.*" + sanitized + "*,reason.ilike.*" + sanitized
						+ "*,object_type.ilike.*" + sanitized + "*)");
			}
		}

		return supabase.select(token, "audit_logs", query, AUDIT_LOG_ROWS);
	}

	public void insertLog(Map<String, Object> body) {
		if (!supabaseAdmin.isEnabled()) {
			log.warn("Bỏ qua ghi audit_logs vì DB_PASSWORD (kết nối JDBC) chưa được cấu hình.");
			return;
		}
		supabaseAdmin.insertWithoutReturn("audit_logs", body);
	}

	private static String sanitizePostgrestSearch(String raw) {
		return raw.trim().replaceAll("[*,()]", "");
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
