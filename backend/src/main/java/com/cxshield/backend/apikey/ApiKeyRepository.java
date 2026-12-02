package com.cxshield.backend.apikey;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.fasterxml.jackson.annotation.JsonProperty;

@Repository
public class ApiKeyRepository {

	private static final ParameterizedTypeReference<List<ApiKeyRow>> API_KEY_LIST = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<ApiRequestLogRow>> LOG_LIST = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<FeedbackExportRow>> FEEDBACK_LIST = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<CustomerExportRow>> CUSTOMER_LIST = new ParameterizedTypeReference<>() {
	};

	private final SupabaseAdminClient supabase;

	public ApiKeyRepository(SupabaseAdminClient supabase) {
		this.supabase = supabase;
	}

	public List<ApiKeyRow> findByBranch(UUID businessId, UUID branchId) {
		return supabase.select("api_keys", Map.of(
				"select", "id,business_id,branch_id,name,key_prefix,key_hash,status,last_used_at,created_by,created_at,revoked_at",
				"business_id", "eq." + businessId,
				"branch_id", "eq." + branchId,
				"order", "created_at.desc"), API_KEY_LIST);
	}

	public Optional<ApiKeyRow> findById(UUID businessId, UUID branchId, UUID keyId) {
		List<ApiKeyRow> rows = supabase.select("api_keys", Map.of(
				"select", "id,business_id,branch_id,name,key_prefix,key_hash,status,last_used_at,created_by,created_at,revoked_at",
				"id", "eq." + keyId,
				"business_id", "eq." + businessId,
				"branch_id", "eq." + branchId,
				"limit", "1"), API_KEY_LIST);
		return rows.stream().findFirst();
	}

	public Optional<ApiKeyRow> findByHash(String keyHash) {
		List<ApiKeyRow> rows = supabase.select("api_keys", Map.of(
				"select", "id,business_id,branch_id,name,key_prefix,key_hash,status,last_used_at,created_by,created_at,revoked_at",
				"key_hash", "eq." + keyHash,
				"limit", "1"), API_KEY_LIST);
		return rows.stream().findFirst();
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
		List<ApiKeyRow> inserted = supabase.insert("api_keys", body, API_KEY_LIST);
		return inserted.getFirst();
	}

	public void revokeApiKey(UUID keyId, Instant revokedAt) {
		supabase.update("api_keys", Map.of("id", "eq." + keyId), Map.of(
				"status", "REVOKED",
				"revoked_at", revokedAt.toString()));
	}

	public void touchLastUsed(UUID keyId, Instant lastUsedAt) {
		supabase.update("api_keys", Map.of("id", "eq." + keyId), Map.of(
				"last_used_at", lastUsedAt.toString()));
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
		supabase.insertWithoutReturn("api_request_logs", body);
	}

	public List<ApiRequestLogRow> findRequestLogs(UUID businessId, UUID branchId, int limit) {
		return supabase.select("api_request_logs", Map.of(
				"select", "id,api_key_id,business_id,branch_id,http_method,endpoint,http_status,is_success,ip_address,error_message,created_at",
				"business_id", "eq." + businessId,
				"branch_id", "eq." + branchId,
				"order", "created_at.desc",
				"limit", String.valueOf(limit)), LOG_LIST);
	}

	public List<FeedbackExportRow> findReviewsByBranch(UUID businessId, UUID branchId, int limit, int offset) {
		return supabase.select("feedbacks", Map.of(
				"select", "id,business_id,branch_id,response_id,comment_text,contact_purpose,is_urgent_callback,urgency_level,status,submitted_at",
				"business_id", "eq." + businessId,
				"branch_id", "eq." + branchId,
				"order", "submitted_at.desc",
				"limit", String.valueOf(limit),
				"offset", String.valueOf(offset)), FEEDBACK_LIST);
	}

	public List<CustomerExportRow> findCustomersByBranch(UUID businessId, UUID branchId, int limit, int offset) {
		return supabase.select("customer_segments", Map.of(
				"select", "id,business_id,branch_id,customer_id,customer_name,customer_phone,segment,last_rating,complaint_count,last_interaction_at",
				"business_id", "eq." + businessId,
				"branch_id", "eq." + branchId,
				"order", "last_interaction_at.desc",
				"limit", String.valueOf(limit),
				"offset", String.valueOf(offset)), CUSTOMER_LIST);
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
