package com.cxshield.backend.review.widget;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;

class ReviewWidgetServiceTest {
	private static final String TOKEN = "test-jwt";
	private final UUID businessId = UUID.randomUUID();
	private final UUID userId = UUID.randomUUID();
	private final UUID branchId = UUID.randomUUID();
	private AccountRepository accounts;
	private ReviewWidgetRepository repository;
	private ReviewWidgetService service;

	@BeforeEach
	void setUp() {
		accounts = mock(AccountRepository.class);
		repository = mock(ReviewWidgetRepository.class);
		service = new ReviewWidgetService(accounts, repository);
	}

	@Test
	void createGeneratesTokenAndStoresScopedSettings() {
		allowOwner();
		when(accounts.findBranch(TOKEN, branchId)).thenReturn(Optional.of(
				new BranchRow(branchId, businessId, "QNU", "Cơ sở 1", null, null, "ACTIVE", null)));
		when(repository.insert(any())).thenAnswer(invocation -> invocation.getArgument(0));

		var result = service.create(TOKEN, userId, businessId,
				new ReviewWidgetService.WidgetRequest(branchId, "grid", 5));

		assertThat(result.branchId()).isEqualTo(branchId);
		assertThat(result.layout()).isEqualTo("GRID");
		assertThat(result.minRating()).isEqualTo(5);
		assertThat(result.embedToken()).hasSize(43);
	}

	@Test
	void createRejectsInvalidMinimumRating() {
		allowOwner();

		assertThatThrownBy(() -> service.create(TOKEN, userId, businessId,
				new ReviewWidgetService.WidgetRequest(null, "CAROUSEL", 6)))
				.isInstanceOf(ApiException.class)
				.hasMessageContaining("từ 1 đến 5");
		verify(repository, never()).insert(any());
	}

	@Test
	void nonMemberCannotListBusinessWidgets() {
		when(accounts.findActiveMemberships(TOKEN, userId)).thenReturn(List.of());

		assertThatThrownBy(() -> service.list(TOKEN, userId, businessId))
				.isInstanceOf(ApiException.class);
		verify(repository, never()).findByBusiness(businessId);
	}

	@Test
	void publicEmbedLoadsOnlyByOpaqueToken() {
		var widget = new ReviewWidgetRepository.WidgetRow(UUID.randomUUID(), businessId, null,
				"BADGE", 4, "A".repeat(43), null, null);
		var review = new ReviewWidgetRepository.ReviewRow("Khách", "Khách", 5, "Rất tốt",
				OffsetDateTime.parse("2026-12-10T10:00:00Z"));
		when(repository.findByToken(widget.embedToken())).thenReturn(Optional.of(widget));
		when(repository.businessName(businessId)).thenReturn(Optional.of("Nhà hàng CX"));
		when(repository.findPublicReviews(widget)).thenReturn(List.of(review));

		var result = service.loadEmbed(widget.embedToken());

		assertThat(result.businessName()).isEqualTo("Nhà hàng CX");
		assertThat(result.reviews()).containsExactly(review);
	}

	private void allowOwner() {
		var membership = new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef("OWNER"), null);
		when(accounts.findActiveMemberships(TOKEN, userId)).thenReturn(List.of(membership));
	}
}
