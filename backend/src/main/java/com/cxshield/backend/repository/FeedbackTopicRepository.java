package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.entity.FeedbackTopic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class FeedbackTopicRepository {
    /** Trùng bộ mặc định của FeedbackTopicAiService. */
    private static final List<String> DEFAULT_TOPICS = List.of("Món ăn / đồ uống", "Phục vụ chậm",
            "Thái độ nhân viên", "Không gian ồn / chật", "Vệ sinh", "Giá cả / hoá đơn", "Khác");

    private final Map<UUID, FeedbackTopic> store = new ConcurrentHashMap<>();

    private final Db db;
    private final boolean smokeMode;

    /** Chế độ bộ nhớ trong, chỉ dùng cho unit test. */
    public FeedbackTopicRepository() {
        this(null, false);
    }

    @Autowired
    public FeedbackTopicRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    FeedbackTopicRepository(Db db, boolean smokeMode) {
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
        UUID businessId = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");

        save(new FeedbackTopic(UUID.fromString("e1eebc99-9c0b-4ef8-bb6d-6bb9bd380001"), businessId, "Món ăn / Đồ uống", true));
        save(new FeedbackTopic(UUID.fromString("e1eebc99-9c0b-4ef8-bb6d-6bb9bd380002"), businessId, "Thái độ phục vụ", true));
        save(new FeedbackTopic(UUID.fromString("e1eebc99-9c0b-4ef8-bb6d-6bb9bd380003"), businessId, "Thời gian chờ món", true));
        save(new FeedbackTopic(UUID.fromString("e1eebc99-9c0b-4ef8-bb6d-6bb9bd380004"), businessId, "Không gian & Vệ sinh", true));
        save(new FeedbackTopic(UUID.fromString("e1eebc99-9c0b-4ef8-bb6d-6bb9bd380005"), businessId, "Giá cả & Hóa đơn", true));
    }

    public FeedbackTopic save(FeedbackTopic topic) {
        if (!inMemory()) {
            db.upsert(db.service(), "feedback_topics", "id", db.columns(topic));
            return topic;
        }
        store.put(topic.getId(), topic);
        return topic;
    }

    /**
     * Chủ đề đang bật của đúng cơ sở mà khách đang khảo sát; cơ sở chưa có chủ đề nào thì tạo bộ mặc định
     * (dùng chung bảng với màn AI phân tích phản hồi).
     */
    public List<FeedbackTopic> findActiveBySession(UUID sessionId) {
        if (inMemory()) {
            return findAllActive();
        }
        if (sessionId == null) {
            return List.of();
        }
        List<FeedbackTopic> topics = queryActiveBySession(sessionId);
        if (!topics.isEmpty()) {
            return topics;
        }
        for (String name : DEFAULT_TOPICS) {
            db.update(db.service(), """
                    insert into feedback_topics (business_id, name, is_active)
                    select s.business_id, ?, true from survey_sessions s
                    where s.id = ? and s.business_id is not null
                      and not exists (select 1 from feedback_topics t
                                      where t.business_id = s.business_id and not t.is_active)
                    on conflict do nothing
                    """, name, sessionId);
        }
        return queryActiveBySession(sessionId);
    }

    private List<FeedbackTopic> queryActiveBySession(UUID sessionId) {
        return db.list(db.service(), FeedbackTopic.class, """
                select t.* from feedback_topics t
                join survey_sessions s on s.business_id = t.business_id
                where s.id = ? and t.is_active
                order by t.created_at, t.name
                """, sessionId);
    }

    public List<FeedbackTopic> findAllActive() {
        if (!inMemory()) {
            return List.of();
        }
        List<FeedbackTopic> list = new ArrayList<>();
        for (FeedbackTopic topic : store.values()) {
            if (topic.isActive()) {
                list.add(topic);
            }
        }
        return list;
    }

    public java.util.Optional<FeedbackTopic> findById(UUID id) {
        if (id == null) return java.util.Optional.empty();
        if (!inMemory()) {
            return db.one(db.service(), FeedbackTopic.class, "select * from feedback_topics where id = ?", id);
        }
        return java.util.Optional.ofNullable(store.get(id));
    }
}

