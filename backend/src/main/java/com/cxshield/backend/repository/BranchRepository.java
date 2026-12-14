package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.entity.Branch;
import com.cxshield.backend.db.Db;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Quản lý dữ liệu chi nhánh qua Supabase (E1.1).
 * Khi chạy profile smoke/CI hoặc khi khởi tạo không có Supabase (unit test), sử dụng chi nhánh mẫu Quận 1 trên RAM.
 * Trong môi trường Production (supabase != null && !smokeMode), truy vấn Supabase thật.
 */
@Repository
public class BranchRepository {

    private final Db db;
    private final boolean smokeMode;
    private final Map<UUID, Branch> store = new ConcurrentHashMap<>();

    public BranchRepository() {
        this(null, false);
    }

    public BranchRepository(Db db) {
        this(db, false);
    }

    @Autowired
    public BranchRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    public BranchRepository(Db db, boolean smokeMode) {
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
        UUID branchId = UUID.fromString("b0eebc99-9c0b-4ef8-bb6d-6bb9bd380a22");
        UUID businessId = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");
        Branch defaultBranch = new Branch(
                branchId,
                businessId,
                "CN-Q1",
                "Chi nhánh Quận 1 - Đồng Khởi",
                "123 Đường Đồng Khởi, Bến Nghé, Quận 1, TP. Hồ Chí Minh",
                "02838221122",
                "ACTIVE"
        );
        store.put(branchId, defaultBranch);
    }

    public Optional<Branch> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        if (shouldUseStore()) {
            return Optional.ofNullable(store.get(id));
        }
        return db.one(db.service(), Branch.class, "select * from branches where id = ?", id);
    }

    public Branch save(Branch branch) {
        if (branch.getId() == null) {
            branch.setId(UUID.randomUUID());
        }
        if (shouldUseStore()) {
            store.put(branch.getId(), branch);
            return branch;
        }
        db.upsert(db.service(), "branches", "id", db.columns(branch));
        return branch;
    }
}
