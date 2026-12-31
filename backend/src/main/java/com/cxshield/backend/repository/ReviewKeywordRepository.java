package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.entity.ReviewKeyword;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Repository
public class ReviewKeywordRepository {
    private final Map<UUID, ReviewKeyword> store = new ConcurrentHashMap<>();

    private final Db db;
    private final boolean smokeMode;

    /** Chế độ bộ nhớ trong, chỉ dùng cho unit test. */
    public ReviewKeywordRepository() {
        this(null, false);
    }

    @Autowired
    public ReviewKeywordRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    ReviewKeywordRepository(Db db, boolean smokeMode) {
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
        // Khởi tạo các từ khóa mặc định cho cơ sở mẫu "Maison Coffee & Bistro"
        UUID maisonId = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");
        List<String> defaultKeywords = List.of(
                "Cà phê đậm đà ngon",
                "Không gian ấm cúng, view đẹp",
                "Nhân viên nhiệt tình, chu đáo",
                "Phục vụ nhanh chóng",
                "Đồ uống đa dạng, decor xinh",
                "Nhạc nhẹ nhàng, thư giãn"
        );
        for (String kw : defaultKeywords) {
            ReviewKeyword keyword = new ReviewKeyword(null, maisonId, "F&B", kw, true);
            store.put(keyword.getId(), keyword);
        }
    }

    public ReviewKeyword save(ReviewKeyword keyword) {
        if (keyword.getId() == null) {
            keyword.setId(UUID.randomUUID());
        }
        if (!inMemory()) {
            db.upsert(db.service(), "review_keywords", "id", db.columns(keyword));
            return keyword;
        }
        store.put(keyword.getId(), keyword);
        return keyword;
    }

    public List<ReviewKeyword> saveAll(List<ReviewKeyword> keywords) {
        keywords.forEach(this::save);
        return keywords;
    }

    public Optional<ReviewKeyword> findById(UUID id) {
        if (!inMemory()) {
            return db.one(db.service(), ReviewKeyword.class, "select * from review_keywords where id = ?", id);
        }
        return Optional.ofNullable(store.get(id));
    }

    public List<ReviewKeyword> findByBusinessId(UUID businessId) {
        if (!inMemory()) {
            return db.list(db.service(), ReviewKeyword.class,
                    "select * from review_keywords where business_id = ? order by created_at", businessId);
        }
        return store.values().stream()
                .filter(k -> Objects.equals(k.getBusinessId(), businessId))
                .sorted(Comparator.comparing(ReviewKeyword::getCreatedAt))
                .collect(Collectors.toList());
    }

    public List<ReviewKeyword> findByBusinessIdAndActiveTrue(UUID businessId) {
        if (!inMemory()) {
            return db.list(db.service(), ReviewKeyword.class,
                    "select * from review_keywords where business_id = ? and active order by created_at", businessId);
        }
        return store.values().stream()
                .filter(k -> Objects.equals(k.getBusinessId(), businessId) && k.isActive())
                .sorted(Comparator.comparing(ReviewKeyword::getCreatedAt))
                .collect(Collectors.toList());
    }

    public List<ReviewKeyword> findByBusinessIdAndIndustry(UUID businessId, String industry) {
        if (!inMemory()) {
            return findByBusinessId(businessId).stream()
                    .filter(k -> industry == null || industry.equalsIgnoreCase(k.getIndustry()))
                    .toList();
        }
        return store.values().stream()
                .filter(k -> Objects.equals(k.getBusinessId(), businessId)
                        && (industry == null || industry.equalsIgnoreCase(k.getIndustry())))
                .sorted(Comparator.comparing(ReviewKeyword::getCreatedAt))
                .collect(Collectors.toList());
    }

    public boolean deleteById(UUID id) {
        if (!inMemory()) {
            return db.update(db.service(), "delete from review_keywords where id = ?", id) > 0;
        }
        return store.remove(id) != null;
    }

    public void deleteByBusinessId(UUID businessId) {
        if (!inMemory()) {
            db.update(db.service(), "delete from review_keywords where business_id = ?", businessId);
            return;
        }
        store.entrySet().removeIf(entry -> Objects.equals(entry.getValue().getBusinessId(), businessId));
    }

    public long countByBusinessId(UUID businessId) {
        if (!inMemory()) {
            return findByBusinessId(businessId).size();
        }
        return store.values().stream()
                .filter(k -> Objects.equals(k.getBusinessId(), businessId))
                .count();
    }
}

