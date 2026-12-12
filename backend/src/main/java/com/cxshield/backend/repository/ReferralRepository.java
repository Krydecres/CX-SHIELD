package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.entity.Referral;
import com.cxshield.backend.db.Db;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lưu trữ và truy vấn bảng public.referrals trên Supabase (E25.1).
 * Fallback in-memory khi chạy smoke/unit test (db == null || smokeMode).
 */
@Repository
public class ReferralRepository {

    private final Db db;
    private final boolean smokeMode;
    private final Map<UUID, Referral> storeByReferrer = new ConcurrentHashMap<>();
    private final Map<String, Referral> storeByCode = new ConcurrentHashMap<>();

    public ReferralRepository() {
        this(null, false);
    }

    public ReferralRepository(Db db) {
        this(db, false);
    }

    @Autowired
    public ReferralRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    public ReferralRepository(Db db, boolean smokeMode) {
        this.db = db;
        this.smokeMode = smokeMode;
    }

    public Optional<Referral> findByReferrerCustomerId(UUID referrerCustomerId) {
        if (referrerCustomerId == null) {
            return Optional.empty();
        }
        if (db != null && !smokeMode) {
            return db.one(db.service(), Referral.class,
                    "select * from referrals where referrer_customer_id = ? limit 1", referrerCustomerId);
        }
        return Optional.ofNullable(storeByReferrer.get(referrerCustomerId));
    }

    public Optional<Referral> findByReferralCode(String referralCode) {
        if (referralCode == null || referralCode.isBlank()) {
            return Optional.empty();
        }
        if (db != null && !smokeMode) {
            return db.one(db.service(), Referral.class, "select * from referrals where code = ? limit 1", referralCode);
        }
        return Optional.ofNullable(storeByCode.get(referralCode));
    }

    public Referral save(Referral referral) {
        if (db != null && !smokeMode) {
            db.upsert(db.service(), "referrals", "id", db.columns(referral));
            return referral;
        }
        if (referral.getReferrerCustomerId() != null) {
            Referral existing = storeByReferrer.putIfAbsent(referral.getReferrerCustomerId(), referral);
            if (existing != null) {
                throw new IllegalStateException("Duplicate referral for referrer_customer_id: " + referral.getReferrerCustomerId());
            }
        }
        if (referral.getCode() != null) {
            storeByCode.put(referral.getCode(), referral);
        }
        return referral;
    }
}