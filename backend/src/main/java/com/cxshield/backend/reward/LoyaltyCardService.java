package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonProperty;

@Service
public class LoyaltyCardService {
    private final Db db;
    private final LoyaltyCardTokenService tokens;
    @Value("${cxshield.frontend.url:http://localhost:3000}")
    private String frontendUrl = "http://localhost:3000";
    public LoyaltyCardService(Db db, LoyaltyCardTokenService tokens) { this.db = db; this.tokens = tokens; }

    public String link(UUID customerId, UUID businessId) {
        String base = frontendUrl == null ? "http://localhost:3000" : frontendUrl.trim().replaceAll("/+$", "");
        return base + "/#/member-card?token=" + java.net.URLEncoder.encode(tokens.issue(customerId, businessId), java.nio.charset.StandardCharsets.UTF_8);
    }

    public CardData load(String token) {
        var identity = tokens.verify(token);
        var customer = db.one(db.service(), Customer.class,
                "select id, business_id, name from customers where id = ? and business_id = ?",
                identity.customerId(), identity.businessId()).orElseThrow(() -> ApiException.notFound("CUSTOMER_NOT_FOUND", "Không tìm thấy thẻ thành viên."));
        var account = db.one(db.service(), Account.class,
                "select points from loyalty_accounts where customer_id = ?", customer.id()).orElse(new Account(0));
        List<LoyaltyService.Transaction> transactions = db.list(db.service(), LoyaltyService.Transaction.class, """
                select id, source_type, source_id, points, coalesce(description, reason) as description, created_at
                  from loyalty_transactions where business_id = ? and customer_id = ?
                 order by created_at desc limit 100
                """, identity.businessId(), customer.id());
        var tier = db.one(db.service(), Tier.class, """
                select name, min_points, privileges from loyalty_tiers
                 where business_id = ? and status = 'ACTIVE' and min_points <= ?
                 order by min_points desc limit 1
                """, identity.businessId(), account.points()).orElse(null);
        List<Gift> gifts = db.list(db.service(), Gift.class, """
                select id, name, type, value, points_cost, conditions, expires_at
                  from rewards where business_id = ? and points_cost > 0
                 order by points_cost, name
                """, identity.businessId());
        return new CardData(customer.name(), account.points(), tier, transactions, gifts);
    }

    public RedeemResult redeem(String token, UUID rewardId) {
        var identity = tokens.verify(token);
        String code = "LC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(java.util.Locale.ROOT);
        RedeemRow result = db.one(db.service(), RedeemRow.class,
                "select public.redeem_loyalty_reward(?, ?, ?, ?) as result",
                identity.customerId(), identity.businessId(), rewardId, code)
                .orElseThrow(() -> ApiException.conflict("REDEMPTION_FAILED", "Không thể đổi quà lúc này."));
        if (result.result() == null || !Boolean.TRUE.equals(result.result().ok())) {
            String message = result.result() == null ? "Không thể đổi quà lúc này." : result.result().message();
            throw ApiException.conflict("REDEMPTION_FAILED", message);
        }
        return new RedeemResult(result.result().voucherCode(), result.result().pointsSpent(), result.result().balance());
    }

    public record CardData(String customerName, int points, Tier tier, List<LoyaltyService.Transaction> transactions,
            List<Gift> gifts) {}
    public record Tier(String name, @JsonProperty("min_points") int minPoints, String privileges) {}
    public record Gift(UUID id, String name, String type, long value, @JsonProperty("points_cost") int pointsCost,
            String conditions, @JsonProperty("expires_at") OffsetDateTime expiresAt) {}
    public record RedeemResult(String voucherCode, int pointsSpent, int balance) {}
    private record Customer(UUID id, @JsonProperty("business_id") UUID businessId, String name) {}
    private record Account(int points) {}
    private record RedeemRow(RedeemPayload result) {}
    public record RedeemPayload(Boolean ok, String message, @JsonProperty("voucher_code") String voucherCode,
            @JsonProperty("points_spent") Integer pointsSpent, Integer balance) {}
}
