package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.entity.RoutingRule;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class RoutingRuleRepository {
    private final Map<UUID, RoutingRule> store = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> businessIndex = new ConcurrentHashMap<>();

    private final Db db;
    private final boolean smokeMode;

    /** Chế độ bộ nhớ trong, chỉ dùng cho unit test. */
    public RoutingRuleRepository() {
        this(null, false);
    }

    @Autowired
    public RoutingRuleRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    RoutingRuleRepository(Db db, boolean smokeMode) {
        this.db = db;
        this.smokeMode = smokeMode;
        if (inMemory()) {
            initSampleData();
        }
    }

    private boolean inMemory() {
        return db == null || smokeMode;
    }

    private void initSampleData() {
        // Cấu hình phân luồng mặc định cho cơ sở mẫu "Maison Coffee & Bistro"
        // 4-5 sao -> Google Maps, 1-3 sao -> góp ý nội bộ
        UUID maisonId = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");
        RoutingRule defaultRule = new RoutingRule(maisonId, 4, 5, true);
        save(defaultRule);
    }

    public RoutingRule save(RoutingRule rule) {
        if (rule.getId() == null) {
            rule.setId(UUID.randomUUID());
        }
        if (!inMemory()) {
            db.upsert(db.service(), "routing_rules", "business_id", db.columns(rule));
            return rule;
        }
        store.put(rule.getId(), rule);
        if (rule.getBusinessId() != null) {
            businessIndex.put(rule.getBusinessId(), rule.getId());
        }
        return rule;
    }

    public Optional<RoutingRule> findById(UUID id) {
        if (!inMemory()) {
            return db.one(db.service(), RoutingRule.class, "select * from routing_rules where id = ?", id);
        }
        return Optional.ofNullable(store.get(id));
    }

    public Optional<RoutingRule> findByBusinessId(UUID businessId) {
        if (businessId == null) return Optional.empty();
        if (!inMemory()) {
            // Chưa có rule riêng thì trả mặc định 4–5 sao, không ghi CSDL khi chỉ đọc.
            return Optional.of(db.one(db.service(), RoutingRule.class,
                    "select * from routing_rules where business_id = ? limit 1", businessId)
                    .orElseGet(() -> new RoutingRule(businessId, 4, 5, true)));
        }
        UUID ruleId = businessIndex.get(businessId);
        if (ruleId == null) {
            // Nếu cơ sở chưa có rule riêng, fallback trả về rule mặc định chuẩn (4-5 sao)
            RoutingRule fallback = new RoutingRule(businessId, 4, 5, true);
            save(fallback);
            return Optional.of(fallback);
        }
        return Optional.ofNullable(store.get(ruleId));
    }

    public boolean deleteById(UUID id) {
        if (!inMemory()) {
            return db.update(db.service(), "delete from routing_rules where id = ?", id) > 0;
        }
        RoutingRule rule = store.remove(id);
        if (rule != null && rule.getBusinessId() != null) {
            businessIndex.remove(rule.getBusinessId());
            return true;
        }
        return false;
    }
}

