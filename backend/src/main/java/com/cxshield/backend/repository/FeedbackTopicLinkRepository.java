package com.cxshield.backend.repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.entity.FeedbackTopicLink;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class FeedbackTopicLinkRepository {
    private final Map<UUID, FeedbackTopicLink> store = new ConcurrentHashMap<>();

    private final Db db;
    private final boolean smokeMode;

    /** Chế độ bộ nhớ trong, chỉ dùng cho unit test. */
    public FeedbackTopicLinkRepository() {
        this(null, false);
    }

    @Autowired
    public FeedbackTopicLinkRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
        this(db, smokeTestMode != null && smokeTestMode.isEnabled());
    }

    FeedbackTopicLinkRepository(Db db, boolean smokeMode) {
        this.db = db;
        this.smokeMode = smokeMode;
    }

    private boolean inMemory() {
        return db == null || smokeMode;
    }

    public FeedbackTopicLink save(FeedbackTopicLink link) {
        if (!inMemory()) {
            // Chỉ gắn chủ đề thuộc đúng cơ sở của góp ý. Khách tự chọn được ghi là MANUAL (enum topic_source).
            db.update(db.service(), """
                    insert into feedback_topic_links (id, feedback_id, topic_id, source, confidence, edited_manually)
                    select ?, f.id, t.id, 'MANUAL', ?, ?
                    from feedbacks f join feedback_topics t on t.business_id = f.business_id
                    where f.id = ? and t.id = ?
                    on conflict do nothing
                    """, link.getId(), link.getConfidence(), link.isEditedManually(), link.getFeedbackId(),
                    link.getTopicId());
            return link;
        }
        store.put(link.getId(), link);
        return link;
    }

    public List<FeedbackTopicLink> findByFeedbackId(UUID feedbackId) {
        List<FeedbackTopicLink> result = new ArrayList<>();
        if (feedbackId == null) return result;
        if (!inMemory()) {
            return db.list(db.service(), FeedbackTopicLink.class,
                    "select * from feedback_topic_links where feedback_id = ?", feedbackId);
        }
        for (FeedbackTopicLink link : store.values()) {
            if (feedbackId.equals(link.getFeedbackId())) {
                result.add(link);
            }
        }
        return result;
    }

    public void deleteByFeedbackId(UUID feedbackId) {
        if (feedbackId == null) return;
        if (!inMemory()) {
            db.update(db.service(), "delete from feedback_topic_links where feedback_id = ?", feedbackId);
            return;
        }
        store.values().removeIf(link -> feedbackId.equals(link.getFeedbackId()));
    }

    public long count() {
        return store.size();
    }
}

