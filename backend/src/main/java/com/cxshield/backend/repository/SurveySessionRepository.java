package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.db.Db;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lưu trữ và truy vấn phiên khảo sát survey_sessions trên Supabase (E1.1).
 * Khi chạy profile smoke/CI hoặc khi khởi tạo không có Supabase (unit test), lưu trữ phiên trên RAM.
 * Trong môi trường Production (supabase != null && !smokeMode), lưu trữ trên Supabase thật.
 */
@Repository
public class SurveySessionRepository {

    private final Db db;
    private final boolean smokeMode;
    private final Map<UUID, SurveySession> store = new ConcurrentHashMap<>();

    public SurveySessionRepository() {
        this(null, false);
    }

    public SurveySessionRepository(Db db) {
        this(db, false);
    }

    @Autowired
    public SurveySessionRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    public SurveySessionRepository(Db db, boolean smokeMode) {
        this.db = db;
        this.smokeMode = smokeMode;
    }

    private boolean shouldUseStore() {
        return db == null || smokeMode;
    }

    public Optional<SurveySession> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        if (shouldUseStore()) {
            return Optional.ofNullable(store.get(id));
        }
        return db.one(db.service(), SurveySession.class, "select * from survey_sessions where id = ?", id);
    }

    public SurveySession save(SurveySession session) {
        if (session.getId() == null) {
            session.setId(UUID.randomUUID());
        }
        if (shouldUseStore()) {
            store.put(session.getId(), session);
            return session;
        }
        db.upsert(db.service(), "survey_sessions", "id", db.columns(session));
        return session;
    }
}
