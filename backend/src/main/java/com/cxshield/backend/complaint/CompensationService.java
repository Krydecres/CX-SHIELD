package com.cxshield.backend.complaint;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Issues an approved complaint voucher once, then queues delivery through outbound_messages. */
@Service
public class CompensationService {
    private static final char[] CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private final Db db;
    private final SecureRandom random = new SecureRandom();

    public CompensationService(Db db) { this.db = db; }

    public UUID request(UUID feedbackId, UUID ticketId, UUID businessId, UUID rewardId, UUID actorId,
            boolean approved) {
        var reward = db.one(db.service(), Reward.class, """
                select id, business_id, name, quantity_limit, expires_at
                  from rewards where id = ? and business_id = ?
                """, rewardId, businessId).orElseThrow(() -> new IllegalArgumentException(
                        "Gói voucher không thuộc cơ sở này hoặc đã bị xóa."));
        var existing = db.one(db.service(), Request.class,
                "select id, ticket_id, voucher_id, outbound_message_id, status from compensation_requests where feedback_id = ?",
                feedbackId).orElse(null);
        if (approved && existing != null && existing.outboundMessageId() != null
                && !"FAILED".equals(existing.status())) return existing.voucherId();
        if (approved && existing != null && existing.outboundMessageId() != null
                && "FAILED".equals(existing.status())) {
            db.update(db.service(), "update compensation_requests set outbound_message_id = null, status = 'QUEUED', error_message = null where id = ?",
                    existing.id());
            existing = new Request(existing.id(), existing.ticketId(), existing.voucherId(), null, "QUEUED");
        }
        UUID requestId = existing == null ? UUID.randomUUID() : existing.id();
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("feedback_id", feedbackId);
        request.put("ticket_id", ticketId);
        request.put("business_id", businessId);
        request.put("reward_id", rewardId);
        request.put("requested_by", actorId);
        request.put("approved_by", approved ? actorId : null);
        request.put("status", approved ? "QUEUED" : "PENDING_APPROVAL");
        request.put("updated_at", OffsetDateTime.now());
        if (existing == null) {
            request.put("id", requestId);
            request.put("created_at", OffsetDateTime.now());
            db.insert(db.service(), "compensation_requests", request);
        } else {
            request.remove("feedback_id");
            request.remove("business_id");
            request.remove("requested_by");
            db.updateColumns(db.service(), "compensation_requests", request, "id = ?", requestId);
        }
        Map<String, Object> settingsDefaults = new LinkedHashMap<>();
        settingsDefaults.put("business_id", businessId);
        settingsDefaults.put("default_reward_id", rewardId);
        settingsDefaults.put("updated_by", actorId);
        settingsDefaults.put("updated_at", OffsetDateTime.now());
        db.upsert(db.service(), "compensation_settings", "business_id", settingsDefaults);
        activity(feedbackId, ticketId, requestId, actorId, approved ? "COMPENSATION_APPROVED" : "COMPENSATION_REQUESTED",
                approved ? "Voucher đền bù được duyệt và đang chuẩn bị gửi." : "Đã yêu cầu voucher đền bù; chờ quản lý duyệt.");

        if (!approved) return existing == null ? null : existing.voucherId();

        var contact = db.one(db.service(), Contact.class, """
                select f.customer_id, f.customer_phone, f.consent_at as feedback_consent_at,
                       c.phone as saved_phone, c.zalo_id, c.consent_at as customer_consent_at
                  from feedbacks f left join customers c on c.id = f.customer_id
                 where f.id = ? and f.business_id = ?
                """, feedbackId, businessId).orElse(null);
        if (contact == null || (contact.feedbackConsentAt() == null && contact.customerConsentAt() == null)) {
            markBlocked(requestId, feedbackId, ticketId, "BLOCKED_CONSENT",
                    "Không gửi voucher vì khách chưa đồng ý nhận tin.");
            return null;
        }
        UUID customerId = contact.customerId();
        String phone = first(contact.savedPhone(), contact.customerPhone());
        if (customerId == null && phone != null) {
            ContactCustomer found = db.one(db.service(), ContactCustomer.class,
                    "select id, phone, zalo_id from customers where business_id = ? and phone = ? limit 1",
                    businessId, phone).orElse(null);
            if (found != null) {
                customerId = found.id();
                contact = new Contact(customerId, contact.customerPhone(), contact.feedbackConsentAt(), found.phone(),
                        found.zaloId(), contact.customerConsentAt());
            } else {
                Map<String, Object> customer = new LinkedHashMap<>();
                customer.put("business_id", businessId);
                customer.put("phone", phone);
                customer.put("source", "COMPLAINT_COMPENSATION");
                customer.put("consent_at", contact.feedbackConsentAt());
                customerId = db.insertReturning(db.service(), ContactCustomer.class, "customers", customer)
                        .orElseThrow().id();
            }
        }
        if (customerId == null || phone == null || phone.isBlank()) {
            markBlocked(requestId, feedbackId, ticketId, "BLOCKED_CONTACT",
                    "Không thể gửi voucher vì chưa có hồ sơ khách hàng và số điện thoại hợp lệ.");
            return null;
        }
        var settings = db.one(db.service(), Settings.class,
                "select enabled, preferred_channel, fallback_to_sms from compensation_settings where business_id = ?",
                businessId).orElse(new Settings(true,
                        contact.zaloId() == null || contact.zaloId().isBlank() ? "SMS" : "ZALO", true));
        if (!settings.enabled()) {
            markBlocked(requestId, feedbackId, ticketId, "FAILED", "Tính năng gửi voucher đền bù đang tắt.");
            return existing == null ? null : existing.voucherId();
        }
        if (existing == null || existing.voucherId() == null) {
            long issued = db.one(db.service(), Count.class,
                    "select count(*)::bigint as count from vouchers where reward_id = ?",
                    reward.id()).map(Count::count).orElse(0L);
            if (reward.quantityLimit() != null && issued >= reward.quantityLimit()) {
                markBlocked(requestId, feedbackId, ticketId, "FAILED", "Gói voucher đã hết số lượng.");
                return null;
            }
        }

        String code;
        UUID voucherId;
        if (existing != null && existing.voucherId() != null) {
            var savedVoucher = db.one(db.service(), Voucher.class,
                    "select id, code from vouchers where id = ?", existing.voucherId()).orElseThrow();
            voucherId = savedVoucher.id();
            code = savedVoucher.code();
        } else {
            code = newCode();
            Map<String, Object> voucher = new LinkedHashMap<>();
            voucher.put("code", code);
            voucher.put("reward_id", reward.id());
            voucher.put("customer_id", customerId);
            voucher.put("source", "COMPLAINT_COMPENSATION");
            voucher.put("complaint_id", feedbackId);
            voucher.put("status", "ACTIVE");
            if (reward.expiresAt() != null) voucher.put("expires_at", reward.expiresAt());
            voucherId = db.insertReturning(db.service(), Voucher.class, "vouchers", voucher)
                    .orElseThrow().id();
        }
        Map<String, Object> voucherLinked = new LinkedHashMap<>();
        voucherLinked.put("voucher_id", voucherId);
        voucherLinked.put("customer_id", customerId);
        db.updateColumns(db.service(), "compensation_requests", voucherLinked, "id = ?", requestId);
        String channel = settings.preferredChannel() == null ? "SMS" : settings.preferredChannel();
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("customer_id", customerId);
        message.put("channel", channel);
        message.put("template", "COMPLAINT_COMPENSATION");
        message.put("content", "Cơ sở xin lỗi vì trải nghiệm chưa tốt. Voucher đền bù của bạn: " + code
                + " (" + reward.name() + "). Vui lòng xuất trình mã khi thanh toán.");
        message.put("status", "PENDING");
        message.put("scheduled_at", OffsetDateTime.now());
        message.put("fallback_to_sms", settings.fallbackToSms());
        UUID messageId = db.insertReturning(db.service(), Message.class, "outbound_messages", message)
                .orElseThrow().id();
        Map<String, Object> linked = new LinkedHashMap<>();
        linked.put("voucher_id", voucherId);
        linked.put("customer_id", customerId);
        linked.put("outbound_message_id", messageId);
        linked.put("channel", channel);
        linked.put("status", "QUEUED");
        linked.put("error_message", null);
        db.updateColumns(db.service(), "compensation_requests", linked, "id = ?", requestId);
        activity(feedbackId, ticketId, requestId, actorId, "COMPENSATION_QUEUED",
                "Voucher đền bù " + code + " đã được tạo và đưa vào hàng đợi " + channel + ".");
        return voucherId;
    }

    public void cancelPending(UUID feedbackId, UUID actorId) {
        var existing = db.one(db.service(), Request.class,
                "select id, ticket_id, voucher_id, outbound_message_id, status from compensation_requests where feedback_id = ?",
                feedbackId).orElse(null);
        if (existing == null || existing.voucherId() != null || "CANCELLED".equals(existing.status())) return;
        db.update(db.service(), "update compensation_requests set status = 'CANCELLED', updated_at = now() where id = ?",
                existing.id());
        activity(feedbackId, existing.ticketId(), existing.id(), actorId, "COMPENSATION_CANCELLED",
                "Yêu cầu voucher đền bù đã được gỡ trước khi phát hành.");
    }

    private void markBlocked(UUID requestId, UUID feedbackId, UUID ticketId, String status, String reason) {
        db.update(db.service(), "update compensation_requests set status = ?, error_message = ?, updated_at = now() where id = ?",
                status, reason, requestId);
        activity(feedbackId, ticketId, requestId, null, "COMPENSATION_BLOCKED", reason);
    }

    private void activity(UUID feedbackId, UUID ticketId, UUID requestId, UUID actorId, String type, String message) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("feedback_id", feedbackId);
        values.put("ticket_id", ticketId);
        values.put("compensation_request_id", requestId);
        values.put("actor_user_id", actorId);
        values.put("activity_type", type);
        values.put("message", message);
        db.insert(db.service(), "complaint_activities", values);
    }

    private String newCode() {
        StringBuilder code = new StringBuilder("CX-");
        for (int i = 0; i < 10; i++) code.append(CODE_CHARS[random.nextInt(CODE_CHARS.length)]);
        return code.toString();
    }

    private static String first(String a, String b) { return a == null || a.isBlank() ? b : a; }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Reward(UUID id, @JsonProperty("business_id") UUID businessId, String name,
            @JsonProperty("quantity_limit") Integer quantityLimit, @JsonProperty("expires_at") OffsetDateTime expiresAt) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Request(UUID id, @JsonProperty("ticket_id") UUID ticketId,
            @JsonProperty("voucher_id") UUID voucherId,
            @JsonProperty("outbound_message_id") UUID outboundMessageId, String status) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Contact(@JsonProperty("customer_id") UUID customerId, @JsonProperty("customer_phone") String customerPhone,
            @JsonProperty("feedback_consent_at") OffsetDateTime feedbackConsentAt,
            @JsonProperty("saved_phone") String savedPhone, @JsonProperty("zalo_id") String zaloId,
            @JsonProperty("customer_consent_at") OffsetDateTime customerConsentAt) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ContactCustomer(UUID id, String phone, @JsonProperty("zalo_id") String zaloId) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Count(long count) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Voucher(UUID id, String code) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Message(UUID id) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Settings(boolean enabled, @JsonProperty("preferred_channel") String preferredChannel,
            @JsonProperty("fallback_to_sms") boolean fallbackToSms) {}
}
