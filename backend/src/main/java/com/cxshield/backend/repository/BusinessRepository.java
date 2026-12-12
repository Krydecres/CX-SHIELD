package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.entity.Business;
import com.cxshield.backend.db.Db;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Quản lý dữ liệu cơ sở kinh doanh qua Supabase (E1.1).
 * Khi chạy profile smoke/CI hoặc khi khởi tạo không có Supabase (unit test), sử dụng cơ sở mẫu Maison Coffee & Bistro trên RAM.
 * Trong môi trường Production (supabase != null && !smokeMode), truy vấn Supabase thật.
 */
@Repository
public class BusinessRepository {

    private final Db db;
    private final boolean smokeMode;
    private final Map<UUID, Business> store = new ConcurrentHashMap<>();

    /** Chế độ bộ nhớ trong, chỉ dùng cho unit test. */
    public BusinessRepository() {
        this(null, false);
    }

    /**
     * Chế độ chạy thật qua Supabase.
     */
    public BusinessRepository(Db db) {
        this(db, false);
    }

    @Autowired
    public BusinessRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    public BusinessRepository(Db db, boolean smokeMode) {
        this.db = db;
        this.smokeMode = smokeMode;
        if (shouldUseStore()) {
            initSmokeData();
        }
    }

    private boolean shouldUseStore() {
        return db == null || smokeMode;
    }

    private void initSmokeData() {
        UUID businessId = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");
        Business maison = new Business(
                businessId,
                "Maison Coffee & Bistro",
                "Maison Coffee & Bistro",
                "F&B",
                "0901234567",
                "https://example.com/logo.png",
                "#2C1810",
                "0312345678",
                "maison-coffee",
                "ACTIVE"
        );
        store.put(businessId, maison);
    }

    public Optional<Business> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        if (shouldUseStore()) {
            return Optional.ofNullable(store.get(id));
        }
        return db.one(db.service(), Business.class, "select * from businesses where id = ?", id);
    }

    public Business save(Business business) {
        if (business.getId() == null) {
            business.setId(UUID.randomUUID());
        }
        if (shouldUseStore()) {
            store.put(business.getId(), business);
            return business;
        }
        db.upsert(db.service(), "businesses", "id", db.columns(business));
        return business;
    }
}
