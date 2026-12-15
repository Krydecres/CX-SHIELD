package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.entity.ReviewPlatform;
import com.cxshield.backend.db.Db;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Truy vấn nền tảng đánh giá review_platforms của chi nhánh qua Supabase (E1.1).
 * Khi chạy profile smoke/CI hoặc khi khởi tạo không có Supabase (unit test), sử dụng liên kết Google Maps mẫu trên RAM.
 * Trong môi trường Production (supabase != null && !smokeMode), truy vấn Supabase thật.
 */
@Repository("surveyReviewPlatformRepository")
public class ReviewPlatformRepository {

    private final Db db;
    private final boolean smokeMode;
    private final Map<UUID, ReviewPlatform> store = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> branchIndex = new ConcurrentHashMap<>();

    public ReviewPlatformRepository() {
        this(null, false);
    }

    public ReviewPlatformRepository(Db db) {
        this(db, false);
    }

    @Autowired
    public ReviewPlatformRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    public ReviewPlatformRepository(Db db, boolean smokeMode) {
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
        UUID platformId = UUID.fromString("d0eebc99-9c0b-4ef8-bb6d-6bb9bd380a44");
        UUID branchId = UUID.fromString("b0eebc99-9c0b-4ef8-bb6d-6bb9bd380a22");

        // SCRUM-611: dữ liệu smoke chỉ dùng khi db == null/smokeMode (không chạy production);
        // dùng placeholder rõ ràng thay Place ID giả trông như thật.
        ReviewPlatform platform = new ReviewPlatform(
                platformId,
                branchId,
                "Google Maps",
                "SMOKE-PLACE-ID",
                "https://search.google.com/local/writereview?placeid=SMOKE-PLACE-ID",
                "Maison Coffee & Bistro - Đồng Khởi",
                "123 Đường Đồng Khởi, Bến Nghé, Quận 1, TP. Hồ Chí Minh"
        );
        putInMemory(platform);
    }

    private void putInMemory(ReviewPlatform platform) {
        store.put(platform.getId(), platform);
        if (platform.getBranchId() != null) {
            branchIndex.put(platform.getBranchId(), platform.getId());
        }
    }

    public Optional<ReviewPlatform> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        if (shouldUseStore()) {
            return Optional.ofNullable(store.get(id));
        }
        return db.one(db.service(), ReviewPlatform.class, "select * from review_platforms where id = ?", id);
    }

    public Optional<ReviewPlatform> findByBranchId(UUID branchId) {
        if (branchId == null) {
            return Optional.empty();
        }
        if (shouldUseStore()) {
            UUID platformId = branchIndex.get(branchId);
            if (platformId == null) return Optional.empty();
            return Optional.ofNullable(store.get(platformId));
        }
        return db.one(db.service(), ReviewPlatform.class,
                "select * from review_platforms where branch_id = ? and is_active = true limit 1", branchId);
    }

    public List<ReviewPlatform> findAllActiveByBranchId(UUID branchId) {
        if (branchId == null) {
            return List.of();
        }
        if (shouldUseStore()) {
            return store.values().stream()
                    .filter(p -> branchId.equals(p.getBranchId()) && p.isActive())
                    .toList();
        }
        return db.list(db.service(), ReviewPlatform.class,
                "select * from review_platforms where branch_id = ? and is_active = true", branchId);
    }

    public ReviewPlatform save(ReviewPlatform platform) {
        if (platform.getId() == null) {
            platform.setId(UUID.randomUUID());
        }
        if (shouldUseStore()) {
            putInMemory(platform);
            return platform;
        }
        db.upsert(db.service(), "review_platforms", "id", db.columns(platform));
        return platform;
    }
}
