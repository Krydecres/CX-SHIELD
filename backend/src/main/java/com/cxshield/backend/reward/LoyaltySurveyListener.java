package com.cxshield.backend.reward;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.cxshield.backend.db.Db;
import com.cxshield.backend.event.ReviewSubmittedEvent;

/** Award configured loyalty points once a survey response has been persisted. */
@Component
public class LoyaltySurveyListener {
    private final Db db;
    public LoyaltySurveyListener(Db db) { this.db = db; }

    @EventListener
    public void onSurveyCompleted(ReviewSubmittedEvent event) {
        db.value(db.service(), Integer.class,
                "select public.award_loyalty_points(?, null, 'SURVEY_COMPLETED', ?, 0)",
                event.getBusinessId(), event.getResponseId());
    }
}
