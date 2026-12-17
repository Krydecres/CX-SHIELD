package com.cxshield.backend.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.dto.ReferralResponseDto;
import com.cxshield.backend.entity.QrCode;
import com.cxshield.backend.entity.Referral;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.repository.QrCodeRepository;
import com.cxshield.backend.repository.ReferralRepository;
import com.cxshield.backend.repository.SurveySessionRepository;

/**
 * SCRUM-377: [E25.1] Kiểm thử mã nguồn link giới thiệu sau khảo sát (qa-wb).
 * Story cha: SCRUM-180 | Task code: SCRUM-281.
 */
class ReferralE251SourceTest {

	@Test
	@DisplayName("TC-01: Xử lý race-condition khi 2 request song song insert cùng sessionId")
	void handlesConcurrentInsertRaceConditionSafely() {
		UUID sessionId = UUID.randomUUID();
		UUID qrId = UUID.randomUUID();
		UUID customerId = UUID.randomUUID();
		SurveySessionRepository sessionRepo = mock(SurveySessionRepository.class);
		QrCodeRepository qrRepo = mock(QrCodeRepository.class);
		ReferralRepository referralRepo = mock(ReferralRepository.class);

		SurveySession session = new SurveySession();
		session.setId(sessionId);
		session.setBusinessId(UUID.randomUUID());
		session.setBranchId(UUID.randomUUID());
		session.setQrCodeId(qrId);
		session.setCustomerId(customerId);
		session.setStatus("COMPLETED");
		when(sessionRepo.findById(sessionId)).thenReturn(Optional.of(session));

		QrCode qr = new QrCode();
		qr.setId(qrId);
		qr.setCode("MC-B04");
		when(qrRepo.findById(qrId)).thenReturn(Optional.of(qr));

		Referral existing = new Referral();
		existing.setReferrerCustomerId(customerId);
		existing.setCode("REFCONC234");
		existing.setCreatedAt(Instant.parse("2026-12-09T06:00:00Z"));

		when(referralRepo.findByReferrerCustomerId(customerId))
			.thenReturn(Optional.empty())
			.thenReturn(Optional.of(existing));
		when(referralRepo.findByReferralCode(any())).thenReturn(Optional.empty());
		when(referralRepo.save(any())).thenThrow(new RuntimeException("duplicate key"));

		ReferralServiceImpl service = new ReferralServiceImpl(
				sessionRepo, qrRepo, referralRepo, "https://app.cxshield.vn///");
		ReferralResponseDto dto = service.getOrCreateReferral(sessionId);

		assertThat(dto.getReferralCode()).isEqualTo("REFCONC234");
		assertThat(dto.getReferralUrl()).isEqualTo("https://app.cxshield.vn/s/MC-B04?ref=REFCONC234");
	}

	@Test
	@DisplayName("TC-02: Chặn sessionId null và phiên khảo sát chưa COMPLETED")
	void rejectsNullSessionAndIncompleteSession() {
		SurveySessionRepository sessionRepo = mock(SurveySessionRepository.class);
		QrCodeRepository qrRepo = mock(QrCodeRepository.class);
		ReferralRepository referralRepo = mock(ReferralRepository.class);
		ReferralServiceImpl service = new ReferralServiceImpl(sessionRepo, qrRepo, referralRepo, "http://localhost:3000");

		assertThatThrownBy(() -> service.getOrCreateReferral(null))
			.isInstanceOf(IllegalArgumentException.class);

		UUID sessionId = UUID.randomUUID();
		SurveySession inProgress = new SurveySession();
		inProgress.setId(sessionId);
		inProgress.setStatus("IN_PROGRESS");
		when(sessionRepo.findById(sessionId)).thenReturn(Optional.of(inProgress));

		assertThatThrownBy(() -> service.getOrCreateReferral(sessionId))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("chưa hoàn thành");
	}

}
