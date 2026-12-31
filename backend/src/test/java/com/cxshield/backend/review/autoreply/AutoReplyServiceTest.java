package com.cxshield.backend.review.autoreply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.review.autoreply.AutoReplyDtos.AutoReplyRuleResponse;
import com.cxshield.backend.review.autoreply.AutoReplyDtos.AutoReplyRunResult;
import com.cxshield.backend.review.autoreply.AutoReplyDtos.SaveAutoReplyRuleRequest;
import com.cxshield.backend.review.autoreply.AutoReplyRepository.PendingReviewRow;
import com.cxshield.backend.review.autoreply.AutoReplyRepository.TemplateRow;

/**
 * SCRUM-292 (E12.3 / D4-08): Unit test quy tắc tự động phản hồi đánh giá 5 sao không lời nhắn (Rating-only).
 */
class AutoReplyServiceTest {

	private static final String TOKEN = "owner-token";
	private static final UUID OWNER_ID = UUID.randomUUID();
	private static final UUID STAFF_ID = UUID.randomUUID();
	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID BRANCH_ID = UUID.randomUUID();
	private static final UUID TPL_1 = UUID.randomUUID();
	private static final UUID TPL_2 = UUID.randomUUID();
	private static final Instant NOW = Instant.parse("2026-12-15T08:00:00Z");

	private AccountRepository accountRepository;
	private AutoReplyRepository repository;
	private AutoReplyService service;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		repository = new AutoReplyRepository(null, true);
		repository.clearForTest();
		repository.addTemplateForTest(new TemplateRow(TPL_1, BUSINESS_ID, "Cảm ơn bạn đã đánh giá 5 sao!", "THANK_YOU"));
		repository.addTemplateForTest(new TemplateRow(TPL_2, null, "Rất vui khi phục vụ bạn, hẹn gặp lại!", "THANK_YOU"));

		service = new AutoReplyService(accountRepository, repository, Clock.fixed(NOW, ZoneOffset.UTC), new Random(42L));

		when(accountRepository.findActiveMemberships(TOKEN, OWNER_ID)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), BUSINESS_ID, "ACTIVE", new RoleRef("OWNER"), null)));
		when(accountRepository.findActiveMemberships(TOKEN, STAFF_ID)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), BUSINESS_ID, "ACTIVE", new RoleRef("STAFF"), null)));
		when(accountRepository.findBranch(TOKEN, BRANCH_ID)).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "CN01", "Quận 1", null, null, "ACTIVE", null)));
	}

	@Test
	void saveRuleValidatesAndPersistsNaturalDelayAndTemplates() {
		AutoReplyRuleResponse saved = service.saveRule(TOKEN, OWNER_ID, BUSINESS_ID, BRANCH_ID,
				new SaveAutoReplyRuleRequest(true, 15, 30, List.of(TPL_1, TPL_2)));

		assertThat(saved.enabled()).isTrue();
		assertThat(saved.targetRating()).isEqualTo(5);
		assertThat(saved.ratingOnly()).isTrue();
		assertThat(saved.minDelayMinutes()).isEqualTo(15);
		assertThat(saved.maxDelayMinutes()).isEqualTo(30);
		assertThat(saved.templateIds()).containsExactly(TPL_1, TPL_2);
	}

	@Test
	void saveRuleRejectsStaffRoleInvalidDelayAndEmptyTemplatesWhenEnabled() {
		assertThatThrownBy(() -> service.saveRule(TOKEN, STAFF_ID, BUSINESS_ID, BRANCH_ID,
				new SaveAutoReplyRuleRequest(true, 15, 30, List.of(TPL_1))))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(403);
				assertThat(ex.getCode()).isEqualTo("AUTO_REPLY_FORBIDDEN");
			});

		assertThatThrownBy(() -> service.saveRule(TOKEN, OWNER_ID, BUSINESS_ID, BRANCH_ID,
				new SaveAutoReplyRuleRequest(true, 40, 20, List.of(TPL_1))))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("INVALID_DELAY_RANGE"));

		assertThatThrownBy(() -> service.saveRule(TOKEN, OWNER_ID, BUSINESS_ID, BRANCH_ID,
				new SaveAutoReplyRuleRequest(true, 15, 30, List.of())))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("TEMPLATES_REQUIRED"));
	}

	@Test
	void processPendingRepliesOnlyFiveStarRatingOnlyAndRespectsDelayWindow() {
		service.saveRule(TOKEN, OWNER_ID, BUSINESS_ID, BRANCH_ID,
				new SaveAutoReplyRuleRequest(true, 15, 30, List.of(TPL_1, TPL_2)));

		// 1. 5 sao không lời nhắn, cách đây 45 phút -> quá độ trễ 15-30p -> REPLIED
		UUID dueReviewId = UUID.randomUUID();
		repository.addReviewForTest(new PendingReviewRow(dueReviewId, BUSINESS_ID, BRANCH_ID, "Khách A", 5, "",
				NOW.minus(45, ChronoUnit.MINUTES), "PENDING"));
		// 2. 5 sao không lời nhắn, vừa gửi 5 phút trước -> chưa đủ 15-30p -> SCHEDULED
		UUID freshReviewId = UUID.randomUUID();
		repository.addReviewForTest(new PendingReviewRow(freshReviewId, BUSINESS_ID, BRANCH_ID, "Khách B", 5, null,
				NOW.minus(5, ChronoUnit.MINUTES), "PENDING"));
		// 3. 5 sao CÓ lời nhắn -> bỏ qua (không phải rating-only)
		repository.addReviewForTest(new PendingReviewRow(UUID.randomUUID(), BUSINESS_ID, BRANCH_ID, "Khách C", 5,
				"Cà phê ngon tuyệt vời!", NOW.minus(60, ChronoUnit.MINUTES), "PENDING"));
		// 4. 4 sao không lời nhắn -> bỏ qua (chỉ áp dụng 5 sao)
		repository.addReviewForTest(new PendingReviewRow(UUID.randomUUID(), BUSINESS_ID, BRANCH_ID, "Khách D", 4, "",
				NOW.minus(60, ChronoUnit.MINUTES), "PENDING"));

		AutoReplyRunResult result = service.processPending(TOKEN, OWNER_ID, BUSINESS_ID, BRANCH_ID, false);

		assertThat(result.scanned()).isEqualTo(4);
		assertThat(result.eligible()).isEqualTo(2);
		assertThat(result.replied()).isEqualTo(1);
		assertThat(result.scheduled()).isEqualTo(1);
		assertThat(result.items()).allSatisfy(item -> {
			assertThat(item.delayMinutes()).isBetween(15, 30);
			assertThat(item.templateId()).isIn(TPL_1, TPL_2);
		});
		assertThat(repository.repliedLogsForTest()).hasSize(1);
		assertThat(repository.repliedLogsForTest().get(0)).containsEntry("reviewId", dueReviewId);
	}

	/** E12.3: quy tắc bật thì tự trả lời theo lịch, không cần ai bấm; quy tắc tắt thì không chạy. */
	@Test
	void scheduledRunRepliesForEnabledRulesOnly() {
		repository.addReviewForTest(new PendingReviewRow(UUID.randomUUID(), BUSINESS_ID, BRANCH_ID, "Khách A", 5, "",
				NOW.minus(45, ChronoUnit.MINUTES), "PENDING"));
		service.saveRule(TOKEN, OWNER_ID, BUSINESS_ID, BRANCH_ID,
				new SaveAutoReplyRuleRequest(false, 15, 30, List.of(TPL_1)));
		assertThat(service.runEnabledRules()).isZero();

		service.saveRule(TOKEN, OWNER_ID, BUSINESS_ID, BRANCH_ID,
				new SaveAutoReplyRuleRequest(true, 15, 30, List.of(TPL_1)));
		assertThat(service.runEnabledRules()).isEqualTo(1);
		assertThat(service.runEnabledRules()).isZero();
	}
}
