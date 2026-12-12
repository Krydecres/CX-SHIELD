package com.cxshield.backend.webhook;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

/**
 * Chuẩn hóa payload gửi ra ngoài theo từng nền tảng (Slack, Lark, Discord, CALL_CENTER).
 * Không đưa thông tin nhạy cảm (SĐT, nội dung góp ý chi tiết, secret) vào payload.
 */
@Component
public class WebhookPayloadFormatter {

	public Map<String, Object> format(WebhookTargetType targetType, String eventType, String eventId, UUID businessId,
			UUID branchId, Instant occurredAt, Map<String, Object> data) {
		String summary = buildSummary(eventType, branchId, data);
		return switch (targetType) {
			case SLACK -> formatSlack(summary, eventType, eventId, branchId, occurredAt, data);
			case LARK -> formatLark(summary, eventType, eventId, branchId, occurredAt);
			case DISCORD -> formatDiscord(summary, eventType, eventId, branchId, occurredAt, data);
			case CALL_CENTER -> formatCallCenter(eventType, eventId, businessId, branchId, occurredAt, data);
		};
	}

	private static Map<String, Object> formatSlack(String summary, String eventType, String eventId, UUID branchId,
			Instant occurredAt, Map<String, Object> data) {
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("text", summary);
		payload.put("blocks", List.of(
				Map.of("type", "section", "text", Map.of("type", "mrkdwn", "text", summary)),
				Map.of("type", "context", "elements", List.of(
						Map.of("type", "mrkdwn", "text",
								String.format("Event: `%s` | ID: `%s` | Branch: `%s` | At: %s", eventType, eventId,
										branchId, occurredAt))))));
		return payload;
	}

	private static Map<String, Object> formatLark(String summary, String eventType, String eventId, UUID branchId,
			Instant occurredAt) {
		String text = String.format("%s\nEvent: %s | ID: %s | Branch: %s | At: %s", summary, eventType, eventId,
				branchId, occurredAt);
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("msg_type", "text");
		payload.put("content", Map.of("text", text));
		return payload;
	}

	private static Map<String, Object> formatDiscord(String summary, String eventType, String eventId, UUID branchId,
			Instant occurredAt, Map<String, Object> data) {
		Map<String, Object> embed = new LinkedHashMap<>();
		embed.put("title", "CX-SHIELD: " + eventType);
		embed.put("description", summary);
		embed.put("footer", Map.of("text", "Event ID: " + eventId + " | Branch: " + branchId));
		embed.put("timestamp", occurredAt.toString());

		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("content", summary);
		payload.put("embeds", List.of(embed));
		return payload;
	}

	private static Map<String, Object> formatCallCenter(String eventType, String eventId, UUID businessId,
			UUID branchId, Instant occurredAt, Map<String, Object> data) {
		Map<String, Object> payload = new LinkedHashMap<>();
		payload.put("event_id", eventId);
		payload.put("event_type", eventType);
		payload.put("business_id", businessId != null ? businessId.toString() : null);
		payload.put("branch_id", branchId != null ? branchId.toString() : null);
		payload.put("occurred_at", occurredAt.toString());
		payload.put("data", data != null ? data : Map.of());
		return payload;
	}

	private static String buildSummary(String eventType, UUID branchId, Map<String, Object> data) {
		return switch (eventType) {
			case "new_review" -> String.format("[CX-SHIELD] Đánh giá mới (%s sao) tại chi nhánh %s",
					data != null ? data.getOrDefault("star_rating", "?") : "?", branchId);
			case "one_star_alert" -> String.format("[CX-SHIELD] CẢNH BÁO 1 SAO tại chi nhánh %s (Feedback ID: %s)",
					branchId, data != null ? data.getOrDefault("feedback_id", "-") : "-");
			case "voucher_used" -> String.format("[CX-SHIELD] Voucher %s đã được sử dụng tại chi nhánh %s",
					data != null ? data.getOrDefault("voucher_code", "-") : "-", branchId);
			default -> String.format("[CX-SHIELD] Sự kiện %s tại chi nhánh %s", eventType, branchId);
		};
	}

}
