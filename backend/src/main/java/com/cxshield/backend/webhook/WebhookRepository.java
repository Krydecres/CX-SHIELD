package com.cxshield.backend.webhook;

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
public class WebhookRepository {

	private static final String WEBHOOK_SELECT = "select id, business_id, branch_id, name, target_type, endpoint_url, "
			+ "auth_header_name, secret_ciphertext, events, is_active, created_by, created_at, updated_at from webhooks";
	private static final String DELIVERY_SELECT = "select id, webhook_id, business_id, branch_id, event_type, event_id, "
			+ "payload, status, http_status, attempt_count, error_message, created_at, delivered_at from webhook_deliveries";

	private final Db db;

	public WebhookRepository(Db db) {
		this.db = db;
	}

	public List<WebhookRow> findByBranch(UUID businessId, UUID branchId) {
		return db.list(db.service(), WebhookRow.class,
				WEBHOOK_SELECT + " where business_id = ? and branch_id = ? order by created_at desc", businessId, branchId);
	}

	public List<WebhookRow> findActiveByBranch(UUID branchId) {
		return db.list(db.service(), WebhookRow.class, WEBHOOK_SELECT + " where branch_id = ? and is_active = true",
				branchId);
	}

	public Optional<WebhookRow> findById(UUID businessId, UUID branchId, UUID webhookId) {
		return db.one(db.service(), WebhookRow.class,
				WEBHOOK_SELECT + " where id = ? and business_id = ? and branch_id = ?", webhookId, businessId, branchId);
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
		return db.insertReturning(db.service(), WebhookRow.class, "webhooks", body).orElseThrow();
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
		return db.updateColumnsReturning(db.service(), WebhookRow.class, "webhooks", body, "id = ?", webhookId).getFirst();
	}

	public WebhookRow updateActive(UUID webhookId, boolean isActive, Instant now) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("is_active", isActive);
		body.put("updated_at", now.toString());
		return db.updateColumnsReturning(db.service(), WebhookRow.class, "webhooks", body, "id = ?", webhookId).getFirst();
	}

	public void deleteWebhook(UUID businessId, UUID branchId, UUID webhookId) {
		db.update(db.service(), """
				delete from webhook_deliveries
				where webhook_id = ?
				  and exists (
				      select 1 from webhooks
				      where id = ? and business_id = ? and branch_id = ?
				  )
				""", webhookId, webhookId, businessId, branchId);
		db.update(db.service(), """
				delete from webhooks
				where id = ? and business_id = ? and branch_id = ?
				""", webhookId, businessId, branchId);
	}

	public List<WebhookDeliveryRow> findDeliveriesByBranch(UUID businessId, UUID branchId, int limit) {
		return db.list(db.service(), WebhookDeliveryRow.class,
				DELIVERY_SELECT + " where business_id = ? and branch_id = ? order by created_at desc limit ?", businessId,
				branchId, limit);
	}

	public boolean existsDelivery(UUID webhookId, String eventType, String eventId) {
		return db.one(db.service(), Map.class, """
				select id from webhook_deliveries where webhook_id = ? and event_type = ? and event_id = ? limit 1
				""", webhookId, eventType, eventId).isPresent();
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
		return db.insertReturning(db.service(), WebhookDeliveryRow.class, "webhook_deliveries", body).orElseThrow();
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
