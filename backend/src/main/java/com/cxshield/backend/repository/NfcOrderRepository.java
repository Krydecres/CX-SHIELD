package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.entity.NfcOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class NfcOrderRepository {
    private final Map<UUID, NfcOrder> store = new ConcurrentHashMap<>();

    private final Db db;
    private final boolean smokeMode;

    /** Chế độ bộ nhớ trong, chỉ dùng cho unit test. */
    public NfcOrderRepository() {
        this(null, false);
    }

    @Autowired
    public NfcOrderRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    NfcOrderRepository(Db db, boolean smokeMode) {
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
        // Đơn mẫu cho Maison Coffee
        UUID defaultOrderId = UUID.fromString("f0eebc99-9c0b-4ef8-bb6d-6bb9bd380a66");
        UUID businessId = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");
        UUID designId = UUID.fromString("e0eebc99-9c0b-4ef8-bb6d-6bb9bd380a55");

        NfcOrder order = new NfcOrder(
                defaultOrderId,
                businessId,
                designId,
                "WOOD",
                10,
                "Nguyễn Văn Chủ Quán",
                "0901234567",
                "123 Đồng Khởi, Bến Nghé, Quận 1, TP. Hồ Chí Minh",
                "PENDING"
        );
        store.put(defaultOrderId, order);
    }

    public List<NfcOrder> findByBusinessId(UUID businessId) {
        if (!inMemory()) {
            return businessId == null ? List.of() : db.list(db.service(), NfcOrder.class,
                    "select * from nfc_orders where business_id = ? order by created_at desc", businessId);
        }
        if (businessId == null) {
            return new ArrayList<>(store.values());
        }
        return store.values().stream()
                .filter(o -> businessId.equals(o.getBusinessId()))
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .toList();
    }

    public Optional<NfcOrder> findById(UUID id) {
        if (id == null) return Optional.empty();
        if (!inMemory()) {
            return db.one(db.service(), NfcOrder.class, "select * from nfc_orders where id = ?", id);
        }
        return Optional.ofNullable(store.get(id));
    }

    public NfcOrder save(NfcOrder order) {
        if (order.getId() == null) {
            order.setId(UUID.randomUUID());
        }
        if (!inMemory()) {
            db.upsert(db.service(), "nfc_orders", "id", db.columns(order));
            return order;
        }
        store.put(order.getId(), order);
        return order;
    }
}