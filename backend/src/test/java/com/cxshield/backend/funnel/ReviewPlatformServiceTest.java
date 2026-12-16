package com.cxshield.backend.funnel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.funnel.ReviewPlatformRepository.ReviewPlatformRow;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.ReviewPlatformItemDto;
import com.cxshield.backend.funnel.dto.ReviewPlatformDtos.SaveReviewPlatformsRequest;

class ReviewPlatformServiceTest {

	private static final String TOKEN = "jwt-token";
	private static final UUID BRANCH_ID = UUID.randomUUID();
	private static final UUID BUSINESS_ID = UUID.randomUUID();

	private AccountRepository accountRepository;
	private ReviewPlatformRepository platformRepository;
	private ReviewPlatformService service;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		platformRepository = mock(ReviewPlatformRepository.class);
		service = new ReviewPlatformService(accountRepository, platformRepository);
		when(accountRepository.findBranch(TOKEN, BRANCH_ID))
				.thenReturn(Optional.of(new BranchRow(BRANCH_ID, BUSINESS_ID, "Chi nhánh 1", null, null, null, null, null)));
	}

	@Test
	void savePlatforms_validMultiPlatformWeightsSum100_succeeds() {
		when(platformRepository.findAllByBranchId(TOKEN, BRANCH_ID)).thenReturn(List.of());
		when(platformRepository.insert(eq(TOKEN), any())).thenAnswer(inv -> {
			@SuppressWarnings("unchecked")
			var map = (java.util.Map<String, Object>) inv.getArgument(1);
			return Optional.of(new ReviewPlatformRow(
					UUID.randomUUID(), BUSINESS_ID, BRANCH_ID,
					(String) map.get("platform_name"),
					(String) map.get("google_place_id"),
					(String) map.get("review_direct_url"),
					(String) map.get("place_name"),
					(String) map.get("place_address"),
					(String) map.get("connection_status"),
					(BigDecimal) map.get("routing_weight_percent"),
					(Boolean) map.get("is_active"),
					OffsetDateTime.now()));
		});

		var request = new SaveReviewPlatformsRequest(List.of(
				new ReviewPlatformItemDto(null, "Google Maps", null, "https://g.page/r/123", null, null, null,
						new BigDecimal("50.00"), true),
				new ReviewPlatformItemDto(null, "TripAdvisor", null, "https://tripadvisor.com/123", null, null, null,
						new BigDecimal("30.00"), true),
				new ReviewPlatformItemDto(null, "Fanpage", null, "https://facebook.com/page/reviews", null, null, null,
						new BigDecimal("20.00"), true),
				new ReviewPlatformItemDto(null, "Bing Maps", null, "", null, null, null,
						new BigDecimal("0.00"), false)));

		var response = service.savePlatforms(TOKEN, BRANCH_ID, request);
		assertThat(response.branchId()).isEqualTo(BRANCH_ID);
		assertThat(response.platforms()).hasSize(4);
		assertThat(response.platforms().get(1).platformName()).isEqualTo("TripAdvisor");
		assertThat(response.platforms().get(1).routingWeightPercent()).isEqualByComparingTo("30.00");
	}

	@Test
	void savePlatforms_unsupportedPlatform_throwsBadRequest() {
		var request = new SaveReviewPlatformsRequest(List.of(
				new ReviewPlatformItemDto(null, "UnknownPlatform", null, "https://example.com", null, null, null,
						new BigDecimal("100.00"), true)));

		assertThatThrownBy(() -> service.savePlatforms(TOKEN, BRANCH_ID, request))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void savePlatforms_duplicatePlatform_throwsBadRequest() {
		var request = new SaveReviewPlatformsRequest(List.of(
				new ReviewPlatformItemDto(null, "Apple Maps", null, "https://maps.apple.com/1", null, null, null,
						new BigDecimal("50.00"), true),
				new ReviewPlatformItemDto(null, "apple maps", null, "https://maps.apple.com/2", null, null, null,
						new BigDecimal("50.00"), true)));

		assertThatThrownBy(() -> service.savePlatforms(TOKEN, BRANCH_ID, request))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void savePlatforms_activeWeightsNot100_throwsBadRequest() {
		var request = new SaveReviewPlatformsRequest(List.of(
				new ReviewPlatformItemDto(null, "Google Maps", null, "https://g.page/r/123", null, null, null,
						new BigDecimal("60.00"), true),
				new ReviewPlatformItemDto(null, "Bing Maps", null, "https://bing.com/maps/123", null, null, null,
						new BigDecimal("30.00"), true)));

		assertThatThrownBy(() -> service.savePlatforms(TOKEN, BRANCH_ID, request))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void savePlatforms_activeWithoutValidUrl_throwsBadRequest() {
		var request = new SaveReviewPlatformsRequest(List.of(
				new ReviewPlatformItemDto(null, "TripAdvisor", null, "not-a-url", null, null, null,
						new BigDecimal("100.00"), true)));

		assertThatThrownBy(() -> service.savePlatforms(TOKEN, BRANCH_ID, request))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void savePlatforms_rlsBlocksInsert_throwsForbidden() {
		when(platformRepository.findAllByBranchId(TOKEN, BRANCH_ID)).thenReturn(List.of());
		when(platformRepository.insert(eq(TOKEN), any())).thenReturn(Optional.empty());

		var request = new SaveReviewPlatformsRequest(List.of(
				new ReviewPlatformItemDto(null, "Fanpage", null, "https://facebook.com/page", null, null, null,
						new BigDecimal("100.00"), true)));

		assertThatThrownBy(() -> service.savePlatforms(TOKEN, BRANCH_ID, request))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void savePlatforms_urlWithoutHost_throwsBadRequest() {
		var request = new SaveReviewPlatformsRequest(List.of(
				new ReviewPlatformItemDto(null, "TripAdvisor", null, "https://", null, null, null,
						new BigDecimal("100.00"), true)));

		assertThatThrownBy(() -> service.savePlatforms(TOKEN, BRANCH_ID, request))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	@SuppressWarnings("unchecked")
	void savePlatforms_preservesGooglePlatformNameAndDeactivatesOmittedRows() {
		UUID googleId = UUID.randomUUID();
		UUID tripId = UUID.randomUUID();
		UUID fanpageId = UUID.randomUUID();
		ReviewPlatformRow existingGoogle = new ReviewPlatformRow(
				googleId, BUSINESS_ID, BRANCH_ID, "GOOGLE", "ChIJ-real", "https://g.page/r/old",
				"CN01", null, "CONNECTED", new BigDecimal("100.00"), true, OffsetDateTime.now());
		when(platformRepository.findAllByBranchId(TOKEN, BRANCH_ID)).thenReturn(List.of(existingGoogle));
		when(platformRepository.update(eq(TOKEN), any(), any())).thenAnswer(inv -> {
			UUID id = inv.getArgument(1);
			var map = (java.util.Map<String, Object>) inv.getArgument(2);
			return Optional.of(new ReviewPlatformRow(
					id, BUSINESS_ID, BRANCH_ID,
					(String) map.getOrDefault("platform_name", "GOOGLE"),
					(String) map.get("google_place_id"),
					(String) map.get("review_direct_url"),
					(String) map.get("place_name"),
					(String) map.get("place_address"),
					(String) map.get("connection_status"),
					(BigDecimal) map.get("routing_weight_percent"),
					(Boolean) map.get("is_active"),
					OffsetDateTime.now()));
		});
		when(platformRepository.insert(eq(TOKEN), any())).thenAnswer(inv -> {
			var map = (java.util.Map<String, Object>) inv.getArgument(1);
			UUID id = "TripAdvisor".equals(map.get("platform_name")) ? tripId : fanpageId;
			return Optional.of(new ReviewPlatformRow(
					id, BUSINESS_ID, BRANCH_ID,
					(String) map.get("platform_name"), null, (String) map.get("review_direct_url"),
					(String) map.get("place_name"), null, (String) map.get("connection_status"),
					(BigDecimal) map.get("routing_weight_percent"), (Boolean) map.get("is_active"),
					OffsetDateTime.now()));
		});

		// SCRUM-623: gửi Google Maps kèm id cũ vẫn phải giữ platform_name = GOOGLE
		var updateGoogleReq = new SaveReviewPlatformsRequest(List.of(
				new ReviewPlatformItemDto(googleId, "Google Maps", "ChIJ-real", "https://g.page/r/new",
						null, null, null, new BigDecimal("100.00"), true)));
		var resGoogle = service.savePlatforms(TOKEN, BRANCH_ID, updateGoogleReq);
		assertThat(resGoogle.platforms().getFirst().platformName()).isEqualTo("GOOGLE");

		// SCRUM-628: gửi thiếu Google Maps phải tự động tắt bản ghi GOOGLE cũ trong DB
		var replaceReq = new SaveReviewPlatformsRequest(List.of(
				new ReviewPlatformItemDto(null, "TripAdvisor", null, "https://tripadvisor.com/1",
						null, null, null, new BigDecimal("60.00"), true),
				new ReviewPlatformItemDto(null, "Fanpage", null, "https://facebook.com/page",
						null, null, null, new BigDecimal("40.00"), true)));
		service.savePlatforms(TOKEN, BRANCH_ID, replaceReq);

		org.mockito.Mockito.verify(platformRepository).update(eq(TOKEN), eq(googleId),
				org.mockito.ArgumentMatchers.argThat(m ->
						Boolean.FALSE.equals(m.get("is_active"))
								&& BigDecimal.ZERO.compareTo((BigDecimal) m.get("routing_weight_percent")) == 0));
	}
}
