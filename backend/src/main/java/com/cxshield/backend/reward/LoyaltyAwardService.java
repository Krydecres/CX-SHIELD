package com.cxshield.backend.reward;

import java.util.UUID;

import org.springframework.stereotype.Service;
import com.cxshield.backend.db.Db;

@Service
public class LoyaltyAwardService {
    private final Db db;
    public LoyaltyAwardService(Db db) { this.db = db; }

    public int awardPayment(UUID businessId, UUID transactionId, long amount) {
        Integer points = db.value(db.service(), Integer.class,
                "select public.award_loyalty_points(?, null, 'PAYMENT_SUCCESS', ?, ?)",
                businessId, transactionId, amount);
        return points == null ? 0 : points;
    }
}
