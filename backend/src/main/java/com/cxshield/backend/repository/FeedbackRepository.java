package com.cxshield.backend.repository;

import com.cxshield.backend.entity.Feedback;
import com.cxshield.backend.db.Db;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * Lưu trữ và truy vấn góp ý nội bộ feedbacks trên Supabase (E1.1 / E1.3).
 * Bắt buộc ghi nhận business_id để đồng bộ dữ liệu và bảo vệ phân quyền.
 */
@Repository
public class FeedbackRepository {

    private final Db db;

    public FeedbackRepository(Db db) {
        this.db = db;
    }

    public Optional<Feedback> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        return db.one(db.service(), Feedback.class, "select * from feedbacks where id = ?", id);
    }

    public Optional<Feedback> findByResponseId(UUID responseId) {
        if (responseId == null) {
            return Optional.empty();
        }
        return db.one(db.service(), Feedback.class, "select * from feedbacks where response_id = ? limit 1", responseId);
    }

    public Feedback save(Feedback feedback) {
        if (feedback.getId() == null) {
            feedback.setId(UUID.randomUUID());
        }
        db.upsert(db.service(), "feedbacks", "id", db.columns(feedback));
        return feedback;
    }
}
