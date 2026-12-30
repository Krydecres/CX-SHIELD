package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.entity.PrintDesign;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class PrintDesignRepository {
    private final Map<UUID, PrintDesign> store = new ConcurrentHashMap<>();

    private final Db db;
    private final boolean smokeMode;

    /** Chế độ bộ nhớ trong, chỉ dùng cho unit test. */
    public PrintDesignRepository() {
        this(null, false);
    }

    @Autowired
    public PrintDesignRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    PrintDesignRepository(Db db, boolean smokeMode) {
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
        // Mẫu thiết kế có sẵn cho Maison Coffee (Bàn 04)
        UUID defaultDesignId = UUID.fromString("e0eebc99-9c0b-4ef8-bb6d-6bb9bd380a55");
        UUID businessId = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");
        UUID qrCodeId = UUID.fromString("c0eebc99-9c0b-4ef8-bb6d-6bb9bd380a33");

        PrintDesign design = new PrintDesign(
                defaultDesignId,
                businessId,
                qrCodeId,
                "TABLE_TENT_A6",
                "Maison Coffee & Bistro",
                "Quét mã để đánh giá & nhận ngay quà tri ân",
                "#2C1810",
                "https://images.unsplash.com/photo-1554118811-1e0d58224f24?w=200&auto=format&fit=crop&q=80",
                "PDF",
                "A6",
                null
        );
        store.put(defaultDesignId, design);
    }

    public List<PrintDesign> findByBusinessId(UUID businessId) {
        if (!inMemory()) {
            return businessId == null ? List.of() : db.list(db.service(), PrintDesign.class,
                    "select * from print_designs where business_id = ? order by created_at desc", businessId);
        }
        if (businessId == null) {
            return new ArrayList<>(store.values());
        }
        return store.values().stream()
                .filter(d -> businessId.equals(d.getBusinessId()))
                .toList();
    }

    public Optional<PrintDesign> findById(UUID id) {
        if (id == null) return Optional.empty();
        if (!inMemory()) {
            return db.one(db.service(), PrintDesign.class, "select * from print_designs where id = ?", id);
        }
        return Optional.ofNullable(store.get(id));
    }

    public PrintDesign save(PrintDesign design) {
        if (design.getId() == null) {
            design.setId(UUID.randomUUID());
        }
        if (!inMemory()) {
            db.upsert(db.service(), "print_designs", "id", db.columns(design));
            return design;
        }
        store.put(design.getId(), design);
        return design;
    }

    public boolean deleteById(UUID id) {
        if (!inMemory()) {
            return db.update(db.service(), "delete from print_designs where id = ?", id) > 0;
        }
        return store.remove(id) != null;
    }
}