package com.cxshield.backend.complaint;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonProperty;

@Service
public class ComplaintTrackingService {
    private final Db db;
    private final ComplaintTrackingTokenService tokens;

    public ComplaintTrackingService(Db db, ComplaintTrackingTokenService tokens) {
        this.db = db;
        this.tokens = tokens;
    }

    public TrackingResponse load(String token) {
        var identity = tokens.verify(token);
        var row = db.one(db.service(), ComplaintRow.class, """
                select f.id as feedback_id, b.brand_name, f.comment_text as summary, f.submitted_at,
                       coalesce(t.status, 'open') as ticket_status,
                       coalesce(t.updated_at, f.updated_at) as updated_at
                  from feedbacks f join businesses b on b.id = f.business_id
                  left join lateral (select status, updated_at from incident_tickets
                                      where feedback_id = f.id order by updated_at desc limit 1) t on true
                 where f.id = ? and f.business_id = ?
                """, identity.feedbackId(), identity.businessId())
                .orElseThrow(() -> new com.cxshield.backend.common.ApiException(
                        org.springframework.http.HttpStatus.NOT_FOUND, "COMPLAINT_NOT_FOUND",
                        "Không tìm thấy thông tin khiếu nại."));
        List<CustomerMessage> messages = db.list(db.service(), CustomerMessage.class, """
                select id, message_type, body, created_at
                  from complaint_messages where feedback_id = ? order by created_at asc limit 100
                """, identity.feedbackId());
        String key = statusKey(row.ticketStatus());
        return new TrackingResponse(row.feedbackId(), row.brandName(), row.summary(), row.submittedAt(),
                row.updatedAt(), key, statusLabel(key), steps(key), messages);
    }

    private static String statusKey(String value) {
        if (value == null) return "NEW";
        return switch (value.toUpperCase(java.util.Locale.ROOT)) {
            case "IN_PROGRESS", "PENDING_APPROVAL" -> "IN_PROGRESS";
            case "RESOLVED", "CLOSED", "CLOSED_WITH_NOTE" -> "RESOLVED";
            default -> "NEW";
        };
    }

    private static String statusLabel(String key) {
        return switch (key) {
            case "IN_PROGRESS" -> "Đang xử lý";
            case "RESOLVED" -> "Đã xử lý";
            default -> "Đang xác minh";
        };
    }

    private static List<ProgressStep> steps(String current) {
        int active = switch (current) { case "IN_PROGRESS" -> 1; case "RESOLVED" -> 2; default -> 0; };
        return List.of(new ProgressStep("RECEIVED", "Đã tiếp nhận", true),
                new ProgressStep("IN_PROGRESS", "Đang xử lý", active >= 1),
                new ProgressStep("RESOLVED", "Đã xử lý / xin lỗi / đền bù", active >= 2));
    }

    public record TrackingResponse(UUID complaintId, @JsonProperty("business_name") String businessName,
            String summary, @JsonProperty("submitted_at") Instant submittedAt,
            @JsonProperty("updated_at") Instant updatedAt, String status, @JsonProperty("status_label") String statusLabel,
            List<ProgressStep> steps, List<CustomerMessage> messages) {}
    public record ProgressStep(String key, String label, boolean complete) {}
    public record CustomerMessage(UUID id, @JsonProperty("message_type") String messageType,
            String body, @JsonProperty("created_at") Instant createdAt) {}
    public record ComplaintRow(@JsonProperty("feedback_id") UUID feedbackId,
            @JsonProperty("brand_name") String brandName, String summary,
            @JsonProperty("submitted_at") Instant submittedAt, @JsonProperty("ticket_status") String ticketStatus,
            @JsonProperty("updated_at") Instant updatedAt) {}
}
