package com.cxshield.backend.service.impl;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.entity.ReviewPlatform;

class SurveyServiceMultiPlatformTest {

	@Test
	void selectWeightedPlatform_routesAccordingToWeights() {
		UUID branchId = UUID.randomUUID();
		ReviewPlatform google = new ReviewPlatform(UUID.randomUUID(), branchId, "Google Maps", null, "https://g.page/1", "A", "Addr");
		google.setRoutingWeightPercent(new BigDecimal("50.00"));

		ReviewPlatform tripadvisor = new ReviewPlatform(UUID.randomUUID(), branchId, "TripAdvisor", null, "https://tripadvisor.com/1", "A", "Addr");
		tripadvisor.setRoutingWeightPercent(new BigDecimal("30.00"));

		ReviewPlatform appleMaps = new ReviewPlatform(UUID.randomUUID(), branchId, "Apple Maps", null, "https://maps.apple.com/1", "A", "Addr");
		appleMaps.setRoutingWeightPercent(new BigDecimal("20.00"));

		List<ReviewPlatform> platforms = List.of(google, tripadvisor, appleMaps);

		assertThat(SurveyServiceImpl.selectWeightedPlatform(platforms, 0.10)).contains(google);
		assertThat(SurveyServiceImpl.selectWeightedPlatform(platforms, 0.60)).contains(tripadvisor);
		assertThat(SurveyServiceImpl.selectWeightedPlatform(platforms, 0.85)).contains(appleMaps);
	}

	@Test
	void selectWeightedPlatform_emptyList_returnsEmpty() {
		assertThat(SurveyServiceImpl.selectWeightedPlatform(List.of(), 0.5)).isEmpty();
	}

	@Test
	void selectWeightedPlatform_zeroWeights_fallsBackToFirst() {
		UUID branchId = UUID.randomUUID();
		ReviewPlatform bing = new ReviewPlatform(UUID.randomUUID(), branchId, "Bing Maps", null, "https://bing.com/1", "A", "Addr");
		bing.setRoutingWeightPercent(BigDecimal.ZERO);

		assertThat(SurveyServiceImpl.selectWeightedPlatform(List.of(bing), 0.5)).contains(bing);
	}
}
