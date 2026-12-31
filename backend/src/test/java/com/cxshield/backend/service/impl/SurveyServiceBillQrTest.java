package com.cxshield.backend.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.cxshield.backend.dto.SurveyInitResponseDto;
import com.cxshield.backend.entity.Branch;
import com.cxshield.backend.entity.Business;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.pos.PosSurveyService;
import com.cxshield.backend.pos.PosSurveyService.BillSession;
import com.cxshield.backend.repository.BranchRepository;
import com.cxshield.backend.repository.BusinessRepository;
import com.cxshield.backend.repository.QrCodeRepository;
import com.cxshield.backend.repository.ReviewKeywordRepository;
import com.cxshield.backend.repository.ReviewPlatformRepository;
import com.cxshield.backend.repository.RoutingRuleRepository;
import com.cxshield.backend.repository.SurveyResponseRepository;
import com.cxshield.backend.repository.SurveySessionRepository;

/** SCRUM-285: khách quét QR in trên bill POS mở được khảo sát gắn với hoá đơn. */
class SurveyServiceBillQrTest {

	private final UUID businessId = UUID.randomUUID();
	private final UUID branchId = UUID.randomUUID();
	private final UUID qrId = UUID.randomUUID();
	private final UUID txId = UUID.randomUUID();

	private QrCodeRepository qrCodes;
	private SurveySessionRepository sessions;
	private PosSurveyService posSurvey;
	private SurveyServiceImpl service;

	@BeforeEach
	void setUp() {
		qrCodes = mock(QrCodeRepository.class);
		BranchRepository branches = mock(BranchRepository.class);
		BusinessRepository businesses = mock(BusinessRepository.class);
		sessions = mock(SurveySessionRepository.class);
		posSurvey = mock(PosSurveyService.class);
		service = new SurveyServiceImpl(qrCodes, branches, businesses, sessions, mock(SurveyResponseRepository.class),
				mock(ReviewPlatformRepository.class), mock(RoutingRuleRepository.class),
				mock(ReviewKeywordRepository.class));
		ReflectionTestUtils.setField(service, "posSurveyService", posSurvey);

		Branch branch = new Branch();
		branch.setId(branchId);
		branch.setBusinessId(businessId);
		branch.setName("Quận 1");
		Business business = new Business();
		business.setId(businessId);
		business.setDisplayName("Phở Demo");
		when(branches.findById(branchId)).thenReturn(Optional.of(branch));
		when(businesses.findById(businessId)).thenReturn(Optional.of(business));
		when(sessions.save(any())).thenAnswer(inv -> {
			SurveySession s = inv.getArgument(0);
			s.setId(UUID.randomUUID());
			return s;
		});
	}

	@Test
	void billCodeCreatesSessionLinkedToInvoice() {
		when(qrCodes.findByCode("abcd2345.HD01")).thenReturn(Optional.empty());
		when(posSurvey.resolveBillCode("abcd2345.HD01"))
			.thenReturn(Optional.of(new BillSession(businessId, branchId, qrId, "bill-abcd2345", txId, "B05")));

		SurveyInitResponseDto dto = service.getOrInitSession("abcd2345.HD01", "1.1.1.1", "UA");

		ArgumentCaptor<SurveySession> captor = ArgumentCaptor.forClass(SurveySession.class);
		verify(sessions).save(captor.capture());
		assertThat(captor.getValue().getPosTransactionId()).isEqualTo(txId);
		assertThat(captor.getValue().getQrCodeId()).isEqualTo(qrId);
		assertThat(captor.getValue().getBranchId()).isEqualTo(branchId);
		assertThat(dto.getTableOrAreaCode()).isEqualTo("B05");
		assertThat(dto.getBranchName()).isEqualTo("Quận 1");
	}

	@Test
	void unknownCodeStillRejected() {
		when(qrCodes.findByCode("nope")).thenReturn(Optional.empty());
		when(posSurvey.resolveBillCode("nope")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getOrInitSession("nope", null, null))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("không tồn tại");
	}

}
