package com.cxshield.backend.apikey;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonProperty;

@Repository
public class ApiKeyRepository {

	private static final String KEY_SELECT = "select id, business_id, branch_id, name, key_prefix, key_hash, status, last_used_at, created_by, created_at, "
			+ "revoked_at from api_keys";

	private final Db db;

	public ApiKeyRepository(Db db) {
		this.db = db;
	}

	public List<ApiKeyRow> findByBranch(UUID businessId, UUID branchId) {
		return db.list(db.service(), ApiKeyRow.class,
				KEY_SELECT + " where business_id = ? and branch_id = ? order by created_at desc", businessId, branchId);
	}

	public Optional<ApiKeyRow> findById(UUID businessId, UUID branchId, UUID keyId) {
		return db.one(db.service(), ApiKeyRow.class, KEY_SELECT + " where id = ? and business_id = ? and branch_id = ?",
				keyId, businessId, branchId);
	}

	public Optional<ApiKeyRow> findByHash(String keyHash) {
		return db.one(db.service(), ApiKeyRow.class, KEY_SELECT + " where key_hash = ? limit 1", keyHash);
	}

	public ApiKeyRow insertApiKey(UUID businessId, UUID branchId, String name, String keyPrefix, String keyHash,
			UUID createdBy, Instant createdAt) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("business_id", businessId);
		body.put("branch_id", branchId);
		body.put("name", name);
		body.put("key_prefix", keyPrefix);
		body.put("key_hash", keyHash);
		body.put("status", "ACTIVE");
		if (createdBy != null) {
			body.put("created_by", createdBy);
		}
		body.put("created_at", createdAt.toString());
		return db.insertReturning(db.service(), ApiKeyRow.class, "api_keys", body).orElseThrow();
	}

	public void revokeApiKey(UUID keyId, Instant revokedAt) {
		db.update(db.service(), "update api_keys set status = 'REVOKED', revoked_at = ? where id = ?", revokedAt, keyId);
	}

	public void touchLastUsed(UUID keyId, Instant lastUsedAt) {
		db.update(db.service(), "update api_keys set last_used_at = ? where id = ?", lastUsedAt, keyId);
	}

	public void insertRequestLog(UUID apiKeyId, UUID businessId, UUID branchId, String httpMethod, String endpoint,
			int httpStatus, boolean isSuccess, String ipAddress, String errorMessage, Instant createdAt) {
		Map<String, Object> body = new LinkedHashMap<>();
		if (apiKeyId != null) {
			body.put("api_key_id", apiKeyId);
		}
		if (businessId != null) {
			body.put("business_id", businessId);
		}
		if (branchId != null) {
			body.put("branch_id", branchId);
		}
		body.put("http_method", httpMethod);
		body.put("endpoint", endpoint);
		body.put("http_status", httpStatus);
		body.put("is_success", isSuccess);
		if (ipAddress != null && !ipAddress.isBlank()) {
			body.put("ip_address", ipAddress);
		}
		if (errorMessage != null && !errorMessage.isBlank()) {
			body.put("error_message", errorMessage);
		}
		body.put("created_at", createdAt.toString());
		db.insert(db.service(), "api_request_logs", body);
	}

	public List<ApiRequestLogRow> findRequestLogs(UUID businessId, UUID branchId, int limit) {
		return db.list(db.service(), ApiRequestLogRow.class, """
				select id, api_key_id, business_id, branch_id, http_method, endpoint, http_status, is_success, ip_address,
				       error_message, created_at
				from api_request_logs
				where business_id = ? and branch_id = ?
				order by created_at desc
				limit ?
				""", businessId, branchId, limit);
	}

	public List<FeedbackExportRow> findReviewsByBranch(UUID businessId, UUID branchId, int limit, int offset) {
		return db.list(db.service(), FeedbackExportRow.class, """
				select id, business_id, branch_id, response_id, comment_text, contact_purpose, is_urgent_callback,
				       urgency_level, status, submitted_at
				from feedbacks
				where business_id = ? and branch_id = ?
				order by submitted_at desc
				limit ? offset ?
				""", businessId, branchId, limit, offset);
	}

	public List<CustomerExportRow> findCustomersByBranch(UUID businessId, UUID branchId, int limit, int offset) {
		return db.list(db.service(), CustomerExportRow.class, com.cxshield.backend.segment.CustomerSegmentRepository.SEGMENTS + """
				select id, business_id, branch_id, customer_id, customer_name, customer_phone, segment, last_rating,
				       complaint_count, last_interaction_at
				from segments
				where business_id = ? and branch_id = ?
				order by last_interaction_at desc
				limit ? offset ?
				""", businessId, branchId, limit, offset);
	}

	public record ApiKeyRow(
			UUID id,
			@JsonProperty("business_id") UUID businessId,
			@JsonProperty("branch_id") UUID branchId,
			String name,
			@JsonProperty("key_prefix") String keyPrefix,
			@JsonProperty("key_hash") String keyHash,
			String status,
			@JsonProperty("last_used_at") Instant lastUsedAt,
			@JsonProperty("created_by") UUID createdBy,
			@JsonProperty("created_at") Instant createdAt,
			@JsonProperty("revoked_at") Instant revokedAt) {
	}

	public record ApiRequestLogRow(
			UUID id,
			@JsonProperty("api_key_id") UUID apiKeyId,
			@JsonProperty("business_id") UUID businessId,
			@JsonProperty("branch_id") UUID branchId,
			@JsonProperty("http_method") String httpMethod,
			String endpoint,
			@JsonProperty("http_status") int httpStatus,
			@JsonProperty("is_success") boolean isSuccess,
			@JsonProperty("ip_address") String ipAddress,
			@JsonProperty("error_message") String errorMessage,
			@JsonProperty("created_at") Instant createdAt) {
	}

	public record FeedbackExportRow(
			UUID id,
			@JsonProperty("business_id") UUID businessId,
			@JsonProperty("branch_id") UUID branchId,
			@JsonProperty("response_id") UUID responseId,
			@JsonProperty("comment_text") String commentText,
			@JsonProperty("contact_purpose") String contactPurpose,
			@JsonProperty("is_urgent_callback") Boolean isUrgentCallback,
			@JsonProperty("urgency_level") Integer urgencyLevel,
			String status,
			@JsonProperty("submitted_at") Instant submittedAt) {
	}

	public record CustomerExportRow(
			UUID id,
			@JsonProperty("business_id") UUID businessId,
			@JsonProperty("branch_id") UUID branchId,
			@JsonProperty("customer_id") UUID customerId,
			@JsonProperty("customer_name") String customerName,
			@JsonProperty("customer_phone") String customerPhone,
			String segment,
			@JsonProperty("last_rating") Integer lastRating,
			@JsonProperty("complaint_count") Integer complaintCount,
			@JsonProperty("last_interaction_at") Instant lastInteractionAt) {
	}

}
