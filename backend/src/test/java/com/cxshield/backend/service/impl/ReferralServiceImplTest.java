package com.cxshield.backend.service.impl;

import com.cxshield.backend.dto.ReferralResponseDto;
import com.cxshield.backend.entity.QrCode;
import com.cxshield.backend.entity.Referral;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.repository.QrCodeRepository;
import com.cxshield.backend.repository.ReferralRepository;
import com.cxshield.backend.repository.SurveySessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ReferralServiceImplTest {

    private SurveySessionRepository surveySessionRepository;
    private QrCodeRepository qrCodeRepository;
    private ReferralRepository referralRepository;
    private ReferralServiceImpl referralService;

    private UUID sessionId;
    private UUID businessId;
    private UUID branchId;
    private UUID qrCodeId;
    private UUID customerId;

    @BeforeEach
    void setUp() {
        surveySessionRepository = new SurveySessionRepository();
        qrCodeRepository = mock(QrCodeRepository.class);
        referralRepository = new ReferralRepository();
        referralService = new ReferralServiceImpl(
                surveySessionRepository,
                qrCodeRepository,
                referralRepository,
                "https://cxshield.app"
        );

        sessionId = UUID.randomUUID();
        businessId = UUID.randomUUID();
        branchId = UUID.randomUUID();
        qrCodeId = UUID.randomUUID();
        customerId = UUID.randomUUID();

        QrCode qrCode = new QrCode();
        qrCode.setId(qrCodeId);
        qrCode.setBranchId(branchId);
        qrCode.setCode("MC-B04");
        when(qrCodeRepository.findById(qrCodeId)).thenReturn(Optional.of(qrCode));
    }

    private SurveySession createSession(UUID id, String status, UUID customerId) {
        SurveySession session = new SurveySession();
        session.setId(id);
        session.setBusinessId(businessId);
        session.setBranchId(branchId);
        session.setQrCodeId(qrCodeId);
        session.setStatus(status);
        session.setCustomerId(customerId);
        surveySessionRepository.save(session);
        return session;
    }

    @Test
    void getOrCreateReferral_sessionNotFound_throwsException() {
        UUID missingId = UUID.randomUUID();
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> referralService.getOrCreateReferral(missingId)
        );
        assertTrue(ex.getMessage().contains("Không tìm thấy phiên khảo sát"));
    }

    @Test
    void getOrCreateReferral_sessionNotCompleted_throwsException() {
        createSession(sessionId, "STARTED", customerId);
        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> referralService.getOrCreateReferral(sessionId)
        );
        assertTrue(ex.getMessage().contains("chưa hoàn thành"));
    }

    @Test
    void getOrCreateReferral_sessionWithoutCustomer_throwsException() {
        createSession(sessionId, "COMPLETED", null);
        IllegalStateException ex = assertThrows(
                IllegalStateException.class,
                () -> referralService.getOrCreateReferral(sessionId)
        );
        assertTrue(ex.getMessage().contains("không có thông tin khách hàng"));
    }

    @Test
    void getOrCreateReferral_completedSession_createsReferralSuccessfully() {
        createSession(sessionId, "COMPLETED", customerId);

        ReferralResponseDto result = referralService.getOrCreateReferral(sessionId);

        assertNotNull(result);
        assertNotNull(result.getReferralCode());
        assertEquals(10, result.getReferralCode().length());
        assertEquals("https://cxshield.app/s/MC-B04?ref=" + result.getReferralCode(), result.getReferralUrl());
        assertFalse(result.getReferralUrl().contains(sessionId.toString()));
        assertFalse(result.getReferralUrl().contains(businessId.toString()));
        assertFalse(result.getReferralUrl().contains(branchId.toString()));
        assertNotNull(result.getCreatedAt());
    }

    @Test
    void getOrCreateReferral_calledTwice_returnsSameReferral() {
        createSession(sessionId, "COMPLETED", customerId);

        ReferralResponseDto first = referralService.getOrCreateReferral(sessionId);
        ReferralResponseDto second = referralService.getOrCreateReferral(sessionId);

        assertEquals(first.getReferralCode(), second.getReferralCode());
        assertEquals(first.getReferralUrl(), second.getReferralUrl());
    }

    @Test
    void getOrCreateReferral_differentSessions_generateUniqueCodes() {
        UUID session2 = UUID.randomUUID();
        UUID customerId2 = UUID.randomUUID();
        createSession(sessionId, "COMPLETED", customerId);
        createSession(session2, "COMPLETED", customerId2);

        ReferralResponseDto first = referralService.getOrCreateReferral(sessionId);
        ReferralResponseDto second = referralService.getOrCreateReferral(session2);

        assertNotEquals(first.getReferralCode(), second.getReferralCode());
    }

    @Test
    void getOrCreateReferral_raceCondition_returnsExistingReferral() {
        createSession(sessionId, "COMPLETED", customerId);

        ReferralRepository spiedRepo = mock(ReferralRepository.class);
        Referral existing = new Referral();
        existing.setReferrerCustomerId(customerId);
        existing.setCode("RACE123456");

        when(spiedRepo.findByReferrerCustomerId(customerId))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(existing));
        when(spiedRepo.findByReferralCode(any())).thenReturn(Optional.empty());
        when(spiedRepo.save(any())).thenThrow(new IllegalStateException("Duplicate referral"));

        ReferralServiceImpl serviceWithRace = new ReferralServiceImpl(
                surveySessionRepository,
                qrCodeRepository,
                spiedRepo,
                "https://cxshield.app"
        );

        ReferralResponseDto result = serviceWithRace.getOrCreateReferral(sessionId);
        assertEquals("RACE123456", result.getReferralCode());
        assertEquals("https://cxshield.app/s/MC-B04?ref=RACE123456", result.getReferralUrl());
    }
}