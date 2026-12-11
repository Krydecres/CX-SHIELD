package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.entity.Referral;
import com.cxshield.backend.supabase.SupabaseAdminClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lưu trữ và truy vấn bảng public.referrals trên Supabase (E25.1).
 * Fallback in-memory khi chạy smoke/unit test (supabase == null || smokeMode).
 */
@Repository
public class ReferralRepository {

    private static final ParameterizedTypeReference<List<Referral>> REFERRAL_ROWS = new ParameterizedTypeReference<>() {};

    private final SupabaseAdminClient supabase;
    private final boolean smokeMode;
    private final Map<UUID, Referral> storeByReferrer = new ConcurrentHashMap<>();
    private final Map<String, Referral> storeByCode = new ConcurrentHashMap<>();

    public ReferralRepository() {
        this(null, false);
    }

    public ReferralRepository(SupabaseAdminClient supabase) {
        this(supabase, false);
    }

    @Autowired
    public ReferralRepository(SupabaseAdminClient supabase, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(supabase, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    public ReferralRepository(SupabaseAdminClient supabase, boolean smokeMode) {
        this.supabase = supabase;
        this.smokeMode = smokeMode;
    }

    public Optional<Referral> findByReferrerCustomerId(UUID referrerCustomerId) {
        if (referrerCustomerId == null) {
            return Optional.empty();
        }
        if (supabase != null && !smokeMode) {
            return supabase.select("referrals", Map.of("referrer_customer_id", "eq." + referrerCustomerId), REFERRAL_ROWS)
                    .stream()
                    .findFirst();
        }
        return Optional.ofNullable(storeByReferrer.get(referrerCustomerId));
    }

    public Optional<Referral> findByReferralCode(String referralCode) {
        if (referralCode == null || referralCode.isBlank()) {
            return Optional.empty();
        }
        if (supabase != null && !smokeMode) {
            return supabase.select("referrals", Map.of("code", "eq." + referralCode), REFERRAL_ROWS)
                    .stream()
                    .findFirst();
        }
        return Optional.ofNullable(storeByCode.get(referralCode));
    }

    public Referral save(Referral referral) {
        if (supabase != null && !smokeMode) {
            supabase.upsert("referrals", "id", referral);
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