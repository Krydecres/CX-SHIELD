package com.cxshield.backend.webhook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class WebhookPayloadFormatterTest {

	private final WebhookPayloadFormatter formatter = new WebhookPayloadFormatter();
	private final UUID businessId = UUID.randomUUID();
	private final UUID branchId = UUID.randomUUID();
	private final Instant now = Instant.parse("2026-12-02T05:00:00Z");

	@Test
	void formatsSlackPayload() {
		Map<String, Object> payload = formatter.format(WebhookTargetType.SLACK, "new_review", "ev-1", businessId,
				branchId, now, Map.of("star_rating", 5));
		assertTrue(payload.containsKey("text"));
		assertTrue(payload.containsKey("blocks"));
	}

	@Test
	void formatsLarkPayload() {
		Map<String, Object> payload = formatter.format(WebhookTargetType.LARK, "one_star_alert", "ev-2", businessId,
				branchId, now, Map.of("feedback_id", "fb-1"));
		assertEquals("text", payload.get("msg_type"));
		assertTrue(payload.containsKey("content"));
	}

	@Test
	void formatsDiscordPayload() {
		Map<String, Object> payload = formatter.format(WebhookTargetType.DISCORD, "voucher_used", "ev-3", businessId,
				branchId, now, Map.of("voucher_code", "CX-123"));
		assertTrue(payload.containsKey("content"));
		assertTrue(payload.containsKey("embeds"));
	}

	@Test
	void formatsCallCenterPayload() {
		Map<String, Object> payload = formatter.format(WebhookTargetType.CALL_CENTER, "one_star_alert", "ev-4",
				businessId, branchId, now, Map.of("star_rating", 1));
		assertEquals("ev-4", payload.get("event_id"));
		assertEquals("one_star_alert", payload.get("event_type"));
		assertEquals(businessId.toString(), payload.get("business_id"));
		assertEquals(branchId.toString(), payload.get("branch_id"));
	}

}
