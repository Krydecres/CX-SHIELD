package com.cxshield.backend.mobile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.mobile.ReviewInboxRepository.ReviewRow;
import com.cxshield.backend.platform.FeatureFlagService;

@ExtendWith(MockitoExtension.class)
class ReviewInboxServiceTest {

	@Mock
	private AccountRepository accountRepository;

	private ReviewInboxRepository repository;
	private ReviewInboxService service;
	private final UUID branchId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final UUID userId = UUID.randomUUID();
	private final String token = "jwt";

	@BeforeEach
	void setUp() {
		Clock clock = Clock.fixed(Instant.parse("2026-12-08T10:00:00Z"), ZoneOffset.UTC);
		repository = new ReviewInboxRepository(null, true);
		service = new ReviewInboxService(accountRepository, repository, clock);
	}

	private void mockBranch() {
		when(accountRepository.findBranch(token, branchId))
			.thenReturn(Optional.of(new BranchRow(branchId, businessId, "Q1", "Chi nhánh 1", null, null, "ACTIVE", null)));
	}

	@Test
	void disabledFlagBlocksReviewApi() {
		mockBranch();
		FeatureFlagService flags = mock(FeatureFlagService.class);
		when(flags.isEnabled(businessId, ReviewInboxService.FLAG_GOOGLE_REVIEW_INBOX)).thenReturn(false);
		ReviewInboxService gated = new ReviewInboxService(accountRepository, repository, flags,
				Clock.fixed(Instant.parse("2026-12-08T10:00:00Z"), ZoneOffset.UTC));

		assertThatThrownBy(() -> gated.list(token, branchId, null, null)).isInstanceOf(ApiException.class)
			.hasMessageContaining("đang tắt cho cơ sở này");
	}

	@Test
	void enabledFlagKeepsReviewApiWorking() {
		mockBranch();
		FeatureFlagService flags = mock(FeatureFlagService.class);
		when(flags.isEnabled(businessId, ReviewInboxService.FLAG_GOOGLE_REVIEW_INBOX)).thenReturn(true);
		ReviewInboxService gated = new ReviewInboxService(accountRepository, repository, flags,
				Clock.fixed(Instant.parse("2026-12-08T10:00:00Z"), ZoneOffset.UTC));
		seed("Lan", 5, "PENDING");

		assertThat(gated.list(token, branchId, null, null).items()).hasSize(1);
	}

	private ReviewRow seed(String author, int rating, String replyStatus) {
		ReviewRow row = new ReviewRow(UUID.randomUUID(), branchId, author, rating, "Nội dung đánh giá",
				OffsetDateTime.parse("2026-12-07T09:00:00Z"), replyStatus, null);
		repository.seedReview(row);
		return row;
	}

	@Test
	void listReturnsReviewsWithReplyState() {
		mockBranch();
		seed("Lan", 2, "PENDING");
		seed("Minh", 5, "REPLIED");

		var inbox = service.list(token, branchId, null, null);

		assertThat(inbox.available()).isTrue();
		assertThat(inbox.items()).hasSize(2);
		assertThat(inbox.items()).anySatisfy(item -> assertThat(item.replied()).isTrue());
		assertThat(inbox.items()).anySatisfy(item -> assertThat(item.replied()).isFalse());
	}

	@Test
	void listReportsUnavailableWhenE12IsNotDeployed() {
		mockBranch();
		repository.markUnavailable();

		var inbox = service.list(token, branchId, null, null);

		assertThat(inbox.available()).isFalse();
		assertThat(inbox.items()).isEmpty();
	}

	@Test
	void listRequiresAccessibleBranch() {
		when(accountRepository.findBranch(token, branchId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.list(token, branchId, null, null))
			.hasMessageContaining("Không tìm thấy chi nhánh");
	}

	@Test
	void replyStoresContentAndMarksReviewReplied() {
		mockBranch();
		ReviewRow review = seed("Lan", 2, "PENDING");

		var replied = service.reply(token, userId, branchId, review.id(), "  Cảm ơn bạn đã góp ý.  ");

		assertThat(replied.replied()).isTrue();
		assertThat(replied.replyContent()).isEqualTo("Cảm ơn bạn đã góp ý.");
		assertThat(replied.repliedAt()).isNotNull();
	}

	@Test
	void replyRequiresContent() {
		mockBranch();
		ReviewRow review = seed("Lan", 2, "PENDING");

		assertThatThrownBy(() -> service.reply(token, userId, branchId, review.id(), "   "))
			.hasMessageContaining("Vui lòng nhập nội dung trả lời");
	}

	@Test
	void replyToUnknownReviewIsNotFound() {
		mockBranch();

		assertThatThrownBy(() -> service.reply(token, userId, branchId, UUID.randomUUID(), "Cảm ơn"))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Không tìm thấy đánh giá");
	}

	@Test
	void replyRejectedWhenInboxUnavailable() {
		mockBranch();
		ReviewRow review = seed("Lan", 2, "PENDING");
		repository.markUnavailable();

		assertThatThrownBy(() -> service.reply(token, userId, branchId, review.id(), "Cảm ơn"))
			.hasMessageContaining("chưa được kết nối");
	}

	@Test
	void templatesReturnEmptyWhenUnavailable() {
		mockBranch();
		repository.markUnavailable();

		assertThat(service.templates(token, branchId)).isEmpty();
	}
}
