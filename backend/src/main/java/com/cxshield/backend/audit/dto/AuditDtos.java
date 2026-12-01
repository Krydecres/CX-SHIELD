package com.cxshield.backend.audit.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * DTO cho API Nhật ký thao tác hệ thống (E24.1 · D5-14).
 */
public final class AuditDtos {

	private AuditDtos() {
	}

	public record AuditLogResponse(UUID id, UUID businessId, UUID actorUserId, String actorEmail, String actorFullName,
			String actorRole, String action, String objectType, String objectId, Map<String, Object> beforeData,
			Map<String, Object> afterData, UUID branchId, String branchName, String reason,
			OffsetDateTime createdAt) {
	}

	public record AuditLogPageResponse(List<AuditLogResponse> items, int page, int size, boolean hasMore) {
	}

	public record AuditLogFilter(String action, String objectType, UUID branchId, UUID actorUserId,
			OffsetDateTime from, OffsetDateTime to, String q, int page, int size) {
	}

}
