package com.cxshield.backend.reward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.db.Db;

class LoyaltyServiceTest {
    private Db db;
    private LoyaltyService service;
    private final UUID businessId = UUID.randomUUID();

    @BeforeEach void setUp() { db = mock(Db.class); service = new LoyaltyService(db); }

    @Test void savesOnlySupportedAccrualTriggersAndNormalizesRule() {
        when(db.one(any(), eq(LoyaltyService.Rule.class), anyString(), any(), any()))
                .thenReturn(Optional.of(new LoyaltyService.Rule(UUID.randomUUID(), businessId,
                        "SURVEY_COMPLETED", 15, 0L, true, OffsetDateTime.now(), OffsetDateTime.now())));
        var result = service.saveRule("jwt", businessId, "survey_completed",
                new LoyaltyService.SaveRuleRequest(15, null, null));
        assertThat(result.points()).isEqualTo(15);
        verify(db).upsert(any(), eq("loyalty_rules"), eq("business_id, trigger_type"), anyMap());
    }

    @Test void rejectsUnknownTrigger() {
        assertThatThrownBy(() -> service.saveRule("jwt", businessId, "FIVE_STAR",
                new LoyaltyService.SaveRuleRequest(10, 0L, true)))
                .isInstanceOf(ApiException.class);
    }

    @Test void rejectsNegativeTierThreshold() {
        assertThatThrownBy(() -> service.saveTier("jwt", businessId, null,
                new LoyaltyService.SaveTierRequest("Gold", -1, "Ưu đãi", "ACTIVE")))
                .isInstanceOf(ApiException.class);
    }
}
