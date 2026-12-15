package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.entity.Feedback;
import com.cxshield.backend.db.Db;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lưu trữ và truy vấn góp ý nội bộ feedbacks trên Supabase (E1.1 / E1.3).
 * Bắt buộc ghi nhận business_id để đồng bộ dữ liệu và bảo vệ phân quyền.
 * Khi chạy profile smoke hoặc khởi tạo không có Supabase (unit test), dùng bộ nhớ trong
 * — cùng mẫu với SurveySession/SurveyResponseRepository; trước đây repo này bỏ qua
 * smoke mode nên luồng feedback luôn lỗi 502 trong kiểm thử smoke.
 */
@Repository
public class FeedbackRepository {

    private final Db db;
    private final boolean smokeMode;
    private final Map<UUID, Feedback> store = new ConcurrentHashMap<>();

    public FeedbackRepository(Db db) {
        this(db, false);
    }

    @Autowired
    public FeedbackRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    public FeedbackRepository(Db db, boolean smokeMode) {
        this.db = db;
        this.smokeMode = smokeMode;
    }

    private boolean shouldUseStore() {
        return db == null || smokeMode;
    }

    public Optional<Feedback> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        if (shouldUseStore()) {
            return Optional.ofNullable(store.get(id));
        }
        return db.one(db.service(), Feedback.class, "select * from feedbacks where id = ?", id);
    }

    public Optional<Feedback> findByResponseId(UUID responseId) {
        if (responseId == null) {
            return Optional.empty();
        }
        if (shouldUseStore()) {
            return store.values().stream()
                    .filter(f -> responseId.equals(f.getResponseId()))
                    .findFirst();
        }
        return db.one(db.service(), Feedback.class, "select * from feedbacks where response_id = ? limit 1", responseId);
    }

    public Feedback save(Feedback feedback) {
        if (feedback.getId() == null) {
            feedback.setId(UUID.randomUUID());
        }
        if (shouldUseStore()) {
            store.put(feedback.getId(), feedback);
            return feedback;
        }
        db.upsert(db.service(), "feedbacks", "id", db.columns(feedback));
        return feedback;
    }
}
