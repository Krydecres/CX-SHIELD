package com.cxshield.backend.reward;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonProperty;

@Service
public class CustomerPortalService {
    private final Db db;
    private final CustomerPortalTokenService tokens;

    public CustomerPortalService(Db db, CustomerPortalTokenService tokens) {
        this.db = db;
        this.tokens = tokens;
    }

    public PortalData load(String token) {
        var identity = tokens.verify(token);
        var vouchers = db.list(db.service(), PortalVoucher.class, """
                select v.id, v.code, r.name as reward_name, r.type as reward_type, r.value as reward_value,
                       v.status, v.issued_at, v.expires_at,
                       (select max(vr.redeemed_at) from voucher_redemptions vr where vr.voucher_id = v.id) as used_at,
                       case when v.status = 'ACTIVE' and v.expires_at is not null and v.expires_at <= now()
                            then true else false end as expired
                  from vouchers v join rewards r on r.id = v.reward_id
                 where v.customer_id = ? and r.business_id = ?
                 order by v.issued_at desc nulls last limit 100
                """, identity.customerId(), identity.businessId());
        var surveys = db.list(db.service(), SurveyHistory.class, """
                select sr.id, sr.star_rating as rating, sr.rated_at as submitted_at, b.brand_name
                  from survey_responses sr
                  join survey_sessions ss on ss.id = sr.session_id
                  join businesses b on b.id = ss.business_id
                 where ss.business_id = ? and (
                       ss.customer_id = ? or exists (
                         select 1 from pos_transactions pt
                          where pt.id = ss.pos_transaction_id
                            and pt.customer_phone = (select c.phone from customers c where c.id = ?)
                       ))
                 order by sr.rated_at desc limit 100
                """, identity.businessId(), identity.customerId(), identity.customerId());
        return new PortalData(vouchers.stream().filter(v -> !v.expired() && "ACTIVE".equals(v.status())).toList(),
                vouchers, surveys);
    }

    public record PortalData(List<PortalVoucher> activeVouchers, List<PortalVoucher> voucherHistory,
            List<SurveyHistory> surveyHistory) {}
    public record PortalVoucher(UUID id, String code, @JsonProperty("reward_name") String rewardName,
            @JsonProperty("reward_type") String rewardType, @JsonProperty("reward_value") Long rewardValue,
            String status, @JsonProperty("issued_at") OffsetDateTime issuedAt,
            @JsonProperty("expires_at") OffsetDateTime expiresAt, @JsonProperty("used_at") OffsetDateTime usedAt,
            boolean expired) {}
    public record SurveyHistory(UUID id, int rating, @JsonProperty("submitted_at") OffsetDateTime submittedAt,
            @JsonProperty("brand_name") String businessName) {}
}
