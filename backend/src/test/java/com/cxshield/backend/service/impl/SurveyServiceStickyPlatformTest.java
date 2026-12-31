package com.cxshield.backend.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.dto.GoogleRedirectRequestDto;
import com.cxshield.backend.dto.GoogleRedirectResponseDto;
import com.cxshield.backend.dto.RateRequestDto;
import com.cxshield.backend.dto.RateResultDto;
import com.cxshield.backend.entity.Branch;
import com.cxshield.backend.entity.ReviewPlatform;
import com.cxshield.backend.entity.RoutingRule;
import com.cxshield.backend.entity.SurveyResponse;
import com.cxshield.backend.entity.SurveySession;
import com.cxshield.backend.repository.BranchRepository;
import com.cxshield.backend.repository.BusinessRepository;
import com.cxshield.backend.repository.QrCodeRepository;
import com.cxshield.backend.repository.ReviewKeywordRepository;
import com.cxshield.backend.repository.ReviewPlatformRepository;
import com.cxshield.backend.repository.RoutingRuleRepository;
import com.cxshield.backend.repository.SurveyResponseRepository;
import com.cxshield.backend.repository.SurveySessionRepository;

/**
 * SCRUM-302 (E21.2): Kiểm tra nhất quán kênh đánh giá đã phân luồng theo tỷ lệ %
 * từ bước submitRating sang bước recordGoogleRedirect.
 */
class SurveyServiceStickyPlatformTest {

	@Test
	void submitRatingPersistsChosenPlatformAndRedirectReusesExactSamePlatform() {
		UUID businessId = UUID.randomUUID();
		UUID branchId = UUID.randomUUID();
		UUID sessionId = UUID.randomUUID();

		ReviewPlatform google = new ReviewPlatform(UUID.randomUUID(), branchId, "Google Maps", null,
				"https://g.page/r/1", "Maison", "Q1");
		google.setRoutingWeightPercent(new BigDecimal("60.00"));
		ReviewPlatform tripadvisor = new ReviewPlatform(UUID.randomUUID(), branchId, "TripAdvisor", null,
				"https://tripadvisor.com/1", "Maison", "Q1");
		tripadvisor.setRoutingWeightPercent(new BigDecimal("40.00"));

		SurveySession session = new SurveySession();
		session.setId(sessionId);
		session.setBusinessId(businessId);
		session.setBranchId(branchId);

		SurveySessionRepository sessionRepo = mock(SurveySessionRepository.class);
		SurveyResponseRepository responseRepo = mock(SurveyResponseRepository.class);
		ReviewPlatformRepository platformRepo = mock(ReviewPlatformRepository.class);
		BranchRepository branchRepo = mock(BranchRepository.class);
		RoutingRuleRepository routingRepo = mock(RoutingRuleRepository.class);

		final SurveyResponse[] savedHolder = new SurveyResponse[1];
		when(sessionRepo.findById(sessionId)).thenReturn(Optional.of(session));
		when(branchRepo.findById(branchId)).thenReturn(Optional.of(new Branch()));
		when(routingRepo.findByBusinessId(businessId)).thenReturn(Optional.of(new RoutingRule(businessId, 4, 5, true)));
		when(platformRepo.findAllActiveByBranchId(branchId)).thenReturn(List.of(google, tripadvisor));
		when(responseRepo.save(any(SurveyResponse.class))).thenAnswer(inv -> {
			savedHolder[0] = inv.getArgument(0);
			return savedHolder[0];
		});
		when(responseRepo.findById(any())).thenAnswer(inv -> Optional.ofNullable(savedHolder[0]));

		SurveyServiceImpl service = new SurveyServiceImpl(
				mock(QrCodeRepository.class),
				branchRepo,
				mock(BusinessRepository.class),
				sessionRepo,
				responseRepo,
				platformRepo,
				routingRepo,
				mock(ReviewKeywordRepository.class));

		RateRequestDto rateReq = new RateRequestDto();
		rateReq.setSessionId(sessionId);
		rateReq.setStarRating(5);
		RateResultDto rateResult = service.submitRating(rateReq);

		assertThat(rateResult.getReviewPlatformId()).isNotNull();
		assertThat(savedHolder[0].getReviewPlatformId()).isEqualTo(rateResult.getReviewPlatformId());

		// Khi khách bấm nút chuyển hướng, phải giữ nguyên đúng platformId đã phân luồng ở bước submitRating.
		GoogleRedirectResponseDto redirectResult = service.recordGoogleRedirect(
				new GoogleRedirectRequestDto(rateResult.getResponseId()));
		assertThat(redirectResult.reviewPlatformId()).isEqualTo(rateResult.getReviewPlatformId());
		assertThat(redirectResult.reviewDirectUrl()).isEqualTo(rateResult.getReviewDirectUrl());
	}

	@Test
	void weightedSplit6040MatchesStatisticalDistributionAcross1000Samples() {
		UUID branchId = UUID.randomUUID();
		ReviewPlatform google = new ReviewPlatform(UUID.randomUUID(), branchId, "Google Maps", null,
				"https://g.page/r/1", "A", "Addr");
		google.setRoutingWeightPercent(new BigDecimal("60.00"));
		ReviewPlatform tripadvisor = new ReviewPlatform(UUID.randomUUID(), branchId, "TripAdvisor", null,
				"https://tripadvisor.com/1", "A", "Addr");
		tripadvisor.setRoutingWeightPercent(new BigDecimal("40.00"));
		List<ReviewPlatform> platforms = List.of(google, tripadvisor);

		int googleHits = 0;
		int tripHits = 0;
		for (int i = 0; i < 1000; i++) {
			double u = i / 1000.0;
			ReviewPlatform picked = SurveyServiceImpl.selectWeightedPlatform(platforms, u).orElseThrow();
			if (picked.getId().equals(google.getId())) {
				googleHits++;
			} else if (picked.getId().equals(tripadvisor.getId())) {
				tripHits++;
			}
		}

		assertThat(googleHits).isEqualTo(600);
		assertThat(tripHits).isEqualTo(400);
	}
}
