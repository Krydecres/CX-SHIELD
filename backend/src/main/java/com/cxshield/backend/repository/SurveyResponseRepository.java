package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.entity.SurveyResponse;
import com.cxshield.backend.db.Db;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lưu trữ và truy vấn kết quả đánh giá survey_responses trên Supabase (E1.1).
 * Khi chạy profile smoke/CI hoặc khi khởi tạo không có Supabase (unit test), lưu trữ đánh giá trên RAM.
 * Trong môi trường Production (supabase != null && !smokeMode), lưu trữ trên Supabase thật.
 */
@Repository
public class SurveyResponseRepository {

    private final Db db;
    private final boolean smokeMode;
    private final Map<UUID, SurveyResponse> store = new ConcurrentHashMap<>();

    public SurveyResponseRepository() {
        this(null, false);
    }

    public SurveyResponseRepository(Db db) {
        this(db, false);
    }

    @Autowired
    public SurveyResponseRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    public SurveyResponseRepository(Db db, boolean smokeMode) {
        this.db = db;
        this.smokeMode = smokeMode;
    }

    private boolean shouldUseStore() {
        return db == null || smokeMode;
    }

    public Optional<SurveyResponse> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        if (shouldUseStore()) {
            return Optional.ofNullable(store.get(id));
        }
        return db.one(db.service(), SurveyResponse.class, "select * from survey_responses where id = ?", id);
    }

    public SurveyResponse save(SurveyResponse response) {
        if (response.getId() == null) {
            response.setId(UUID.randomUUID());
        }
        if (shouldUseStore()) {
            store.put(response.getId(), response);
            return response;
        }
        db.upsert(db.service(), "survey_responses", "id", db.columns(response));
        return response;
    }
}
