package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;

@Service
public class LoyaltyService {
    private final Db db;
    public LoyaltyService(Db db) { this.db = db; }

    public record SaveRuleRequest(@NotNull @Min(0) Integer points, @Min(0) Long amountPerPoint,
            Boolean enabled) {}
    public record Rule(UUID id, @JsonProperty("business_id") UUID businessId,
            @JsonProperty("trigger_type") String triggerType, Integer points,
            @JsonProperty("amount_per_point") Long amountPerPoint, Boolean enabled,
            @JsonProperty("created_at") OffsetDateTime createdAt,
            @JsonProperty("updated_at") OffsetDateTime updatedAt) {}
    public record Transaction(UUID id, @JsonProperty("source_type") String sourceType,
            @JsonProperty("source_id") UUID sourceId, Integer points, String description,
            @JsonProperty("created_at") OffsetDateTime createdAt) {}
    public record CustomerLedger(UUID customerId, int balance, List<Transaction> transactions) {}
    public record SaveTierRequest(@NotBlank String name, @Min(0) Integer minPoints,
            String privileges, String status) {}
    public record Tier(UUID id, @JsonProperty("business_id") UUID businessId, String name,
            @JsonProperty("min_points") Integer minPoints, String privileges, String status,
            @JsonProperty("created_at") OffsetDateTime createdAt,
            @JsonProperty("updated_at") OffsetDateTime updatedAt) {}

    public List<Tier> tiers(String token, UUID businessId) {
        return db.list(db.user(token), Tier.class,
                "select id, business_id, name, min_points, privileges, status, created_at, updated_at " +
                "from loyalty_tiers where business_id = ? order by min_points", businessId);
    }

    public Tier saveTier(String token, UUID businessId, UUID tierId, SaveTierRequest request) {
        String status = request.status() == null ? "ACTIVE" : request.status().toUpperCase(java.util.Locale.ROOT);
        if (!List.of("ACTIVE", "INACTIVE").contains(status) || request.minPoints() == null || request.minPoints() < 0) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Thông tin hạng thành viên không hợp lệ.");
        }
        Map<String,Object> values = new LinkedHashMap<>();
        values.put("name", request.name().trim()); values.put("min_points", request.minPoints());
        values.put("privileges", request.privileges()); values.put("status", status);
        values.put("updated_at", OffsetDateTime.now());
        if (tierId == null) {
            values.put("business_id", businessId);
            return db.insertReturning(db.user(token), Tier.class, "loyalty_tiers", values)
                    .orElseThrow(() -> ApiException.forbidden("Bạn không có quyền quản lý hạng thành viên."));
        }
        var saved = db.updateColumnsReturning(db.user(token), Tier.class, "loyalty_tiers", values,
                "id = ? and business_id = ?", tierId, businessId);
        return saved.stream().findFirst().orElseThrow(() -> ApiException.forbidden(
                "Không tìm thấy hạng thành viên hoặc bạn không có quyền cập nhật."));
    }

    public void deleteTier(String token, UUID businessId, UUID tierId) {
        int deleted = db.update(db.user(token), "delete from loyalty_tiers where id = ? and business_id = ?", tierId, businessId);
        if (deleted == 0) throw ApiException.notFound("TIER_NOT_FOUND", "Không tìm thấy hạng thành viên.");
    }

    public List<Rule> rules(String token, UUID businessId) {
        return db.list(db.user(token), Rule.class,
                "select id, business_id, trigger_type, points_per_time as points, amount_per_point, enabled, created_at, updated_at " +
                "from loyalty_rules where business_id = ? order by trigger_type", businessId);
    }

    public Rule saveRule(String token, UUID businessId, String triggerType, SaveRuleRequest request) {
        String trigger = triggerType.toUpperCase(java.util.Locale.ROOT);
        if (!List.of("SURVEY_COMPLETED", "PAYMENT_SUCCESS").contains(trigger)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Loại tích điểm không hợp lệ.");
        }
        Map<String,Object> row = new LinkedHashMap<>();
        row.put("business_id", businessId); row.put("trigger_type", trigger);
        row.put("points_per_time", request.points()); row.put("amount_per_point", request.amountPerPoint() == null ? 0L : request.amountPerPoint());
        row.put("enabled", request.enabled() == null || request.enabled()); row.put("updated_at", OffsetDateTime.now());
        db.upsert(db.user(token), "loyalty_rules", "business_id, trigger_type", row);
        return db.one(db.user(token), Rule.class,
                "select id, business_id, trigger_type, points_per_time as points, amount_per_point, enabled, created_at, updated_at " +
                "from loyalty_rules where business_id = ? and trigger_type = ?", businessId, trigger)
                .orElseThrow(() -> ApiException.forbidden("Bạn không có quyền cấu hình tích điểm cho cơ sở này."));
    }

    public CustomerLedger ledger(String token, UUID businessId, UUID customerId) {
        var session = db.user(token);
        Integer currentBalance = db.value(session, Integer.class,
                "select coalesce(sum(points), 0)::integer from loyalty_transactions " +
                "where business_id = ? and customer_id = ?", businessId, customerId);
        List<Transaction> rows = db.list(session, Transaction.class,
                "select id, source_type, source_id, points, coalesce(description, reason) as description, created_at " +
                "from loyalty_transactions where business_id = ? and customer_id = ? " +
                "order by created_at desc limit 100", businessId, customerId);
        int balance = currentBalance == null ? rows.stream().mapToInt(Transaction::points).sum() : currentBalance;
        return new CustomerLedger(customerId, balance, rows);
    }
}
