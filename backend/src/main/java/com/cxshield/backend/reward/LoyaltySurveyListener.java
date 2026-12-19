package com.cxshield.backend.reward;

import org.springframework.context.event.EventListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.event.ReviewSubmittedEvent;

/** Award configured loyalty points once a survey response has been persisted. */
@Component
public class LoyaltySurveyListener {
    private static final Logger log = LoggerFactory.getLogger(LoyaltySurveyListener.class);
    private final Db db;
    @Autowired(required = false)
    private SmokeTestMode smokeTestMode;
    public LoyaltySurveyListener(Db db) { this.db = db; }

    @EventListener
    public void onSurveyCompleted(ReviewSubmittedEvent event) {
        // Smoke/CI stores survey responses in memory and has no Supabase connection.
        if (smokeTestMode != null && smokeTestMode.isEnabled()) return;
        try {
            db.value(db.service(), Integer.class,
                    "select public.award_loyalty_points(?, null, 'SURVEY_COMPLETED', ?, 0)",
                    event.getBusinessId(), event.getResponseId());
        } catch (RuntimeException ex) {
            // The submitted review is already stored. A loyalty outage must not turn it into a 502.
            log.error("Failed to award loyalty points for survey response {}", event.getResponseId(), ex);
        }
    }
}
