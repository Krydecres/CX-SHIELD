package com.cxshield.backend.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.complaint.CompensationService.Request;
import com.cxshield.backend.complaint.CompensationService.Reward;
import com.cxshield.backend.db.Db;

class CompensationServiceTest {
    @Test
    void recordsVoucherForApprovalWithoutIssuingOrSendingBeforeApproval() {
        Db db = mock(Db.class);
        when(db.service()).thenReturn(Db.Session.SERVICE);
        UUID feedbackId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        UUID businessId = UUID.randomUUID();
        UUID rewardId = UUID.randomUUID();
        when(db.one(eq(Db.Session.SERVICE), eq(Reward.class), anyString(), eq(rewardId), eq(businessId)))
                .thenReturn(Optional.of(new Reward(rewardId, businessId, "Xin lỗi", 20, null)));
        when(db.one(eq(Db.Session.SERVICE), eq(Request.class), anyString(), eq(feedbackId)))
                .thenReturn(Optional.empty());
        when(db.insert(eq(Db.Session.SERVICE), eq("compensation_requests"), anyMap())).thenReturn(1);
        when(db.upsert(eq(Db.Session.SERVICE), eq("compensation_settings"), eq("business_id"), anyMap()))
                .thenReturn(1);
        when(db.insert(eq(Db.Session.SERVICE), eq("complaint_activities"), anyMap())).thenReturn(1);

        UUID result = new CompensationService(db).request(feedbackId, ticketId, businessId, rewardId,
                UUID.randomUUID(), false);

        assertThat(result).isNull();
        verify(db).insert(eq(Db.Session.SERVICE), eq("compensation_requests"), anyMap());
        verify(db, never()).insertReturning(any(), any(), eq("vouchers"), anyMap());
        verify(db, never()).insertReturning(any(), any(), eq("outbound_messages"), anyMap());
    }
}
