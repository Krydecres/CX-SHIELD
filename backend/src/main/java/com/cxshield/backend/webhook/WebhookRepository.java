package com.cxshield.backend.webhook;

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
public class WebhookRepository {

	private static final String WEBHOOK_COLUMNS = "id,business_id,branch_id,name,target_type,endpoint_url,auth_header_name,secret_ciphertext,events,is_active,created_by,created_at,updated_at";
	private static final String DELIVERY_COLUMNS = "id,webhook_id,business_id,branch_id,event_type,event_id,payload,status,http_status,attempt_count,error_message,created_at,delivered_at";

	private static final ParameterizedTypeReference<List<WebhookRow>> WEBHOOK_LIST = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<WebhookDeliveryRow>> DELIVERY_LIST = new ParameterizedTypeReference<>() {
	};

	private final SupabaseAdminClient supabase;

	public WebhookRepository(SupabaseAdminClient supabase) {
		this.supabase = supabase;
	}

	public List<WebhookRow> findByBranch(UUID businessId, UUID branchId) {
		return supabase.select("webhooks", Map.of(
				"select", WEBHOOK_COLUMNS,
				"business_id", "eq." + businessId,
				"branch_id", "eq." + branchId,
				"order", "created_at.desc"), WEBHOOK_LIST);
	}

	public List<WebhookRow> findActiveByBranch(UUID branchId) {
		return supabase.select("webhooks", Map.of(
				"select", WEBHOOK_COLUMNS,
				"branch_id", "eq." + branchId,
				"is_active", "eq.true"), WEBHOOK_LIST);
	}

	public Optional<WebhookRow> findById(UUID businessId, UUID branchId, UUID webhookId) {
		List<WebhookRow> rows = supabase.select("webhooks", Map.of(
				"select", WEBHOOK_COLUMNS,
				"id", "eq." + webhookId,
				"business_id", "eq." + businessId,
				"branch_id", "eq." + branchId,
				"limit", "1"), WEBHOOK_LIST);
		return rows.stream().findFirst();
	}

	public WebhookRow insertWebhook(UUID businessId, UUID branchId, String name, WebhookTargetType targetType,
			String endpointUrl, String authHeaderName, String secretCiphertext, List<String> events,
			boolean isActive, UUID createdBy, Instant now) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("business_id", businessId);
		body.put("branch_id", branchId);
		body.put("name", name);
		body.put("target_type", targetType.name());
		body.put("endpoint_url", endpointUrl);
		body.put("auth_header_name", authHeaderName);
		body.put("secret_ciphertext", secretCiphertext);
		body.put("events", events);
		body.put("is_active", isActive);
		body.put("created_by", createdBy);
		body.put("created_at", now.toString());
		body.put("updated_at", now.toString());
		return supabase.insert("webhooks", body, WEBHOOK_LIST).getFirst();
	}

	public WebhookRow updateWebhook(UUID webhookId, String name, WebhookTargetType targetType, String endpointUrl,
			String authHeaderName, String secretCiphertext, List<String> events, boolean isActive, Instant now) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("name", name);
		body.put("target_type", targetType.name());
		body.put("endpoint_url", endpointUrl);
		body.put("auth_header_name", authHeaderName);
		if (secretCiphertext != null) {
			body.put("secret_ciphertext", secretCiphertext);
		}
		body.put("events", events);
		body.put("is_active", isActive);
		body.put("updated_at", now.toString());
		supabase.update("webhooks", Map.of("id", "eq." + webhookId), body);
		return supabase.select("webhooks", Map.of("select", WEBHOOK_COLUMNS, "id", "eq." + webhookId, "limit", "1"),
				WEBHOOK_LIST).getFirst();
	}

	public WebhookRow updateActive(UUID webhookId, boolean isActive, Instant now) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("is_active", isActive);
		body.put("updated_at", now.toString());
		supabase.update("webhooks", Map.of("id", "eq." + webhookId), body);
		return supabase.select("webhooks", Map.of("select", WEBHOOK_COLUMNS, "id", "eq." + webhookId, "limit", "1"),
				WEBHOOK_LIST).getFirst();
	}

	public void deleteWebhook(UUID businessId, UUID branchId, UUID webhookId) {
		supabase.update("webhooks", Map.of(
				"id", "eq." + webhookId,
				"business_id", "eq." + businessId,
				"branch_id", "eq." + branchId),
				Map.of("is_active", false, "updated_at", Instant.now().toString()));
	}

	public List<WebhookDeliveryRow> findDeliveriesByBranch(UUID businessId, UUID branchId, int limit) {
		return supabase.select("webhook_deliveries", Map.of(
				"select", DELIVERY_COLUMNS,
				"business_id", "eq." + businessId,
				"branch_id", "eq." + branchId,
				"order", "created_at.desc",
				"limit", String.valueOf(limit)), DELIVERY_LIST);
	}

	public boolean existsDelivery(UUID webhookId, String eventType, String eventId) {
		List<WebhookDeliveryRow> rows = supabase.select("webhook_deliveries", Map.of(
				"select", "id",
				"webhook_id", "eq." + webhookId,
				"event_type", "eq." + eventType,
				"event_id", "eq." + eventId,
				"limit", "1"), DELIVERY_LIST);
		return !rows.isEmpty();
	}

	public WebhookDeliveryRow insertDelivery(UUID webhookId, UUID businessId, UUID branchId, String eventType,
			String eventId, Map<String, Object> payload, String status, Integer httpStatus, int attemptCount,
			String errorMessage, Instant createdAt, Instant deliveredAt) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("webhook_id", webhookId);
		body.put("business_id", businessId);
		body.put("branch_id", branchId);
		body.put("event_type", eventType);
		body.put("event_id", eventId);
		body.put("payload", payload);
		body.put("status", status);
		body.put("http_status", httpStatus);
		body.put("attempt_count", attemptCount);
		body.put("error_message", errorMessage);
		body.put("created_at", createdAt.toString());
		body.put("delivered_at", deliveredAt != null ? deliveredAt.toString() : null);
		return supabase.insert("webhook_deliveries", body, DELIVERY_LIST).getFirst();
	}

	public record WebhookRow(
			UUID id,
			@JsonProperty("business_id") UUID businessId,
			@JsonProperty("branch_id") UUID branchId,
			String name,
			@JsonProperty("target_type") String targetType,
			@JsonProperty("endpoint_url") String endpointUrl,
			@JsonProperty("auth_header_name") String authHeaderName,
			@JsonProperty("secret_ciphertext") String secretCiphertext,
			List<String> events,
			@JsonProperty("is_active") boolean isActive,
			@JsonProperty("created_by") UUID createdBy,
			@JsonProperty("created_at") Instant createdAt,
			@JsonProperty("updated_at") Instant updatedAt) {
	}

	public record WebhookDeliveryRow(
			UUID id,
			@JsonProperty("webhook_id") UUID webhookId,
			@JsonProperty("business_id") UUID businessId,
			@JsonProperty("branch_id") UUID branchId,
			@JsonProperty("event_type") String eventType,
			@JsonProperty("event_id") String eventId,
			Map<String, Object> payload,
			String status,
			@JsonProperty("http_status") Integer httpStatus,
			@JsonProperty("attempt_count") int attemptCount,
			@JsonProperty("error_message") String errorMessage,
			@JsonProperty("created_at") Instant createdAt,
			@JsonProperty("delivered_at") Instant deliveredAt) {
	}

}
