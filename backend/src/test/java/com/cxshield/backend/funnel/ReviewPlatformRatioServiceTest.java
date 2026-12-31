package com.cxshield.backend.funnel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.funnel.ReviewPlatformRepository.PlatformDistributionRow;
import com.cxshield.backend.funnel.ReviewPlatformRepository.ReviewPlatformRow;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.PlatformDistributionResponse;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.PlatformWeightItem;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.ReviewPlatformsResponse;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.UpdatePlatformWeightsRequest;

/**
 * SCRUM-302 (E21.2): Unit test phân luồng chia tỷ lệ % đánh giá đa nền tảng và thống kê phân bổ thực tế.
 */
class ReviewPlatformRatioServiceTest {

	private static final String TOKEN = "owner-token";
	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID BRANCH_ID = UUID.randomUUID();
	private static final UUID ACTOR_ID = UUID.randomUUID();
	private static final UUID GOOGLE_ID = UUID.randomUUID();
	private static final UUID TRIPADVISOR_ID = UUID.randomUUID();

	private AccountRepository accountRepository;
	private ReviewPlatformRepository platformRepository;
	private AuditLogService auditLogService;
	private ReviewPlatformService service;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		platformRepository = mock(ReviewPlatformRepository.class);
		auditLogService = mock(AuditLogService.class);
		service = new ReviewPlatformService(accountRepository, platformRepository, auditLogService);
		when(accountRepository.findBranch(TOKEN, BRANCH_ID)).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "BR-01", "Chi nhánh Q1", null, null, "ACTIVE", null)));
	}

	@Test
	void updateWeightsSplits6040SuccessfullyAndRecordsAuditLog() {
		ReviewPlatformRow google = row(GOOGLE_ID, "GOOGLE", "https://g.page/r/1", "100.00", true);
		ReviewPlatformRow tripadvisor = row(TRIPADVISOR_ID, "TripAdvisor", "https://tripadvisor.com/1", "0.00", false);
		ReviewPlatformRow googleUpdated = row(GOOGLE_ID, "GOOGLE", "https://g.page/r/1", "60.00", true);
		ReviewPlatformRow tripUpdated = row(TRIPADVISOR_ID, "TripAdvisor", "https://tripadvisor.com/1", "40.00", true);

		when(platformRepository.findAllByBranchId(TOKEN, BRANCH_ID))
				.thenReturn(List.of(google, tripadvisor))
				.thenReturn(List.of(googleUpdated, tripUpdated));
		when(platformRepository.update(eq(TOKEN), eq(GOOGLE_ID), anyMap())).thenReturn(Optional.of(googleUpdated));
		when(platformRepository.update(eq(TOKEN), eq(TRIPADVISOR_ID), anyMap())).thenReturn(Optional.of(tripUpdated));

		ReviewPlatformsResponse response = service.updateWeights(TOKEN, ACTOR_ID, BRANCH_ID,
				new UpdatePlatformWeightsRequest(List.of(
						new PlatformWeightItem(GOOGLE_ID, "Google Maps", new BigDecimal("60.00"), true),
						new PlatformWeightItem(TRIPADVISOR_ID, "TripAdvisor", new BigDecimal("40.00"), true))));

		assertThat(response.platforms()).hasSize(2);
		assertThat(response.platforms().get(0).routingWeightPercent()).isEqualByComparingTo("60.00");
		assertThat(response.platforms().get(1).routingWeightPercent()).isEqualByComparingTo("40.00");
		verify(auditLogService).recordForUser(eq(TOKEN), eq(BUSINESS_ID), eq(ACTOR_ID), eq("UPDATE"),
				eq("REVIEW_PLATFORMS"), eq(BRANCH_ID.toString()), eq(BRANCH_ID), anyMap(), anyMap(), any());
	}

	@Test
	void updateWeightsRejectsActiveSumNotEqualTo100() {
		ReviewPlatformRow google = row(GOOGLE_ID, "GOOGLE", "https://g.page/r/1", "60.00", true);
		ReviewPlatformRow tripadvisor = row(TRIPADVISOR_ID, "TripAdvisor", "https://tripadvisor.com/1", "40.00", true);
		when(platformRepository.findAllByBranchId(TOKEN, BRANCH_ID)).thenReturn(List.of(google, tripadvisor));

		assertThatThrownBy(() -> service.updateWeights(TOKEN, ACTOR_ID, BRANCH_ID,
				new UpdatePlatformWeightsRequest(List.of(
						new PlatformWeightItem(GOOGLE_ID, "Google Maps", new BigDecimal("70.00"), true),
						new PlatformWeightItem(TRIPADVISOR_ID, "TripAdvisor", new BigDecimal("20.00"), true)))))
			.isInstanceOf(ResponseStatusException.class)
			.hasMessageContaining("100%");
	}

	@Test
	void updateWeightsRejectsActivatingPlatformWithoutValidUrl() {
		ReviewPlatformRow google = row(GOOGLE_ID, "GOOGLE", "https://g.page/r/1", "100.00", true);
		ReviewPlatformRow tripadvisorNoUrl = row(TRIPADVISOR_ID, "TripAdvisor", "", "0.00", false);
		when(platformRepository.findAllByBranchId(TOKEN, BRANCH_ID)).thenReturn(List.of(google, tripadvisorNoUrl));

		assertThatThrownBy(() -> service.updateWeights(TOKEN, ACTOR_ID, BRANCH_ID,
				new UpdatePlatformWeightsRequest(List.of(
						new PlatformWeightItem(GOOGLE_ID, "Google Maps", new BigDecimal("60.00"), true),
						new PlatformWeightItem(TRIPADVISOR_ID, "TripAdvisor", new BigDecimal("40.00"), true)))))
			.isInstanceOf(ResponseStatusException.class)
			.hasMessageContaining("đường dẫn đánh giá hợp lệ");
	}

	@Test
	void updateWeightsReturnsForbiddenWhenRlsDeniesUpdate() {
		ReviewPlatformRow google = row(GOOGLE_ID, "GOOGLE", "https://g.page/r/1", "100.00", true);
		when(platformRepository.findAllByBranchId(TOKEN, BRANCH_ID)).thenReturn(List.of(google));
		when(platformRepository.update(eq(TOKEN), eq(GOOGLE_ID), anyMap())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.updateWeights(TOKEN, ACTOR_ID, BRANCH_ID,
				new UpdatePlatformWeightsRequest(List.of(
						new PlatformWeightItem(GOOGLE_ID, "Google Maps", new BigDecimal("100.00"), true)))))
			.isInstanceOfSatisfying(ResponseStatusException.class,
					ex -> assertThat(ex.getStatusCode().value()).isEqualTo(403));
	}

	@Test
	void getDistributionCalculatesActualSharePercentageAccurately() {
		when(platformRepository.findDistributionByBranch(TOKEN, BRANCH_ID)).thenReturn(List.of(
				new PlatformDistributionRow(GOOGLE_ID, "GOOGLE", true, new BigDecimal("60.00"), 60, 48),
				new PlatformDistributionRow(TRIPADVISOR_ID, "TripAdvisor", true, new BigDecimal("40.00"), 40, 32)));

		PlatformDistributionResponse dist = service.getDistribution(TOKEN, BRANCH_ID);

		assertThat(dist.totalAssigned()).isEqualTo(100);
		assertThat(dist.totalRedirectClicks()).isEqualTo(80);
		assertThat(dist.items()).hasSize(2);
		assertThat(dist.items().get(0).platformName()).isEqualTo("Google Maps");
		assertThat(dist.items().get(0).actualSharePercent()).isEqualByComparingTo("60.00");
		assertThat(dist.items().get(1).platformName()).isEqualTo("TripAdvisor");
		assertThat(dist.items().get(1).actualSharePercent()).isEqualByComparingTo("40.00");
	}

	private static ReviewPlatformRow row(UUID id, String name, String url, String weight, boolean active) {
		return new ReviewPlatformRow(id, BUSINESS_ID, BRANCH_ID, name, null, url, "Chi nhánh Q1", "Q1",
				active ? "CONNECTED" : "DISCONNECTED", new BigDecimal(weight), active, OffsetDateTime.now());
	}
}
