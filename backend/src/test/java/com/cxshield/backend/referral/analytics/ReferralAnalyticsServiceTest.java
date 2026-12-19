package com.cxshield.backend.referral.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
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
import com.cxshield.backend.referral.analytics.ReferralAnalyticsDtos.ReferralAnalyticsResponse;
import com.cxshield.backend.referral.analytics.ReferralAnalyticsRepository.ReferralStatRow;

/**
 * SCRUM-295 (E25.3 / D5-07): Unit test Dashboard thống kê tỷ lệ chuyển đổi giới thiệu & xếp hạng đại sứ thương hiệu.
 */
class ReferralAnalyticsServiceTest {

	private static final String TOKEN = "owner-token";
	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID OTHER_USER_ID = UUID.randomUUID();
	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID BRANCH_ID = UUID.randomUUID();
	private static final Instant NOW = Instant.parse("2026-12-15T06:00:00Z");

	private AccountRepository accountRepository;
	private ReferralAnalyticsRepository repository;
	private ReferralAnalyticsService service;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		repository = new ReferralAnalyticsRepository(null, true);
		repository.clearForTest();
		service = new ReferralAnalyticsService(accountRepository, repository, Clock.fixed(NOW, ZoneOffset.UTC));

		when(accountRepository.findActiveMemberships(TOKEN, USER_ID)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), BUSINESS_ID, "ACTIVE", new RoleRef("OWNER"), null)));
		when(accountRepository.findActiveMemberships(TOKEN, OTHER_USER_ID)).thenReturn(List.of());
		when(accountRepository.findBranch(TOKEN, BRANCH_ID)).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "CN01", "Quận 1", null, null, "ACTIVE", null)));
	}

	@Test
	void analyticsComputesConversionRateAndRanksTopAmbassadors() {
		repository.addForTest(new ReferralStatRow(UUID.randomUUID(), BUSINESS_ID, BRANCH_ID, UUID.randomUUID(),
				"Trần Văn B", "0902222222", "REF-B", "CONVERTED", NOW.minusSeconds(7200), 10, 2, NOW));
		repository.addForTest(new ReferralStatRow(UUID.randomUUID(), BUSINESS_ID, BRANCH_ID, UUID.randomUUID(),
				"Nguyễn Thị A", "0901111111", "REF-A", "CONVERTED", NOW.minusSeconds(3600), 20, 8, NOW));

		ReferralAnalyticsResponse res = service.getAnalytics(TOKEN, USER_ID, BUSINESS_ID, BRANCH_ID, 30, 10);

		assertThat(res.totalReferrals()).isEqualTo(2);
		assertThat(res.totalClicks()).isEqualTo(30);
		assertThat(res.totalConversions()).isEqualTo(10);
		assertThat(res.conversionRatePercent()).isEqualByComparingTo("33.33");
		assertThat(res.topAmbassadors()).hasSize(2);
		assertThat(res.topAmbassadors().get(0).rank()).isEqualTo(1);
		assertThat(res.topAmbassadors().get(0).referrerName()).isEqualTo("Nguyễn Thị A");
		assertThat(res.topAmbassadors().get(0).conversionRatePercent()).isEqualByComparingTo("40.00");
		assertThat(res.topAmbassadors().get(1).rank()).isEqualTo(2);
		assertThat(res.topAmbassadors().get(1).referrerName()).isEqualTo("Trần Văn B");
	}

	@Test
	void analyticsReturnsZeroRateWhenNoClicks() {
		ReferralAnalyticsResponse res = service.getAnalytics(TOKEN, USER_ID, BUSINESS_ID, null, 30, 20);

		assertThat(res.totalReferrals()).isEqualTo(0);
		assertThat(res.totalClicks()).isEqualTo(0);
		assertThat(res.totalConversions()).isEqualTo(0);
		assertThat(res.conversionRatePercent()).isEqualByComparingTo("0.00");
		assertThat(res.topAmbassadors()).isEmpty();
	}

	@Test
	void analyticsRejectsNonMemberAndInvalidDays() {
		assertThatThrownBy(() -> service.getAnalytics(TOKEN, OTHER_USER_ID, BUSINESS_ID, null, 30, 20))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(403);
				assertThat(ex.getCode()).isEqualTo("BUSINESS_FORBIDDEN");
			});

		assertThatThrownBy(() -> service.getAnalytics(TOKEN, USER_ID, BUSINESS_ID, null, 0, 20))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(422);
				assertThat(ex.getCode()).isEqualTo("INVALID_PERIOD");
			});
	}

	@Test
	void branchManagerWithoutBranchIdOnlySeesAssignedBranchesAndNotOtherBranchData() {
		UUID branch2Id = UUID.randomUUID();
		UUID managerId = UUID.randomUUID();
		String managerToken = "bm-token";

		when(accountRepository.findActiveMemberships(managerToken, managerId)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), BUSINESS_ID, "ACTIVE", new RoleRef("BRANCH_MANAGER"), null)));
		when(accountRepository.findBranches(managerToken, BUSINESS_ID)).thenReturn(List.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "CN01", "Quận 1", null, null, "ACTIVE", null)));

		repository.addForTest(new ReferralStatRow(UUID.randomUUID(), BUSINESS_ID, BRANCH_ID, UUID.randomUUID(),
				"Khách CN01", "0900018111", "QA252CN01", "CONVERTED", NOW.minusSeconds(3600), 5, 2, NOW));
		repository.addForTest(new ReferralStatRow(UUID.randomUUID(), BUSINESS_ID, branch2Id, UUID.randomUUID(),
				"Khách CN02", "0900018222", "QA252CN02", "PENDING", NOW.minusSeconds(1800), 8, 1, NOW));
		repository.addForTest(new ReferralStatRow(UUID.randomUUID(), BUSINESS_ID, null, UUID.randomUUID(),
				"Khách Không Chi Nhánh", "0900018333", "QA252NULL", "PENDING", NOW.minusSeconds(900), 4, 0, null));

		// Quản lý chi nhánh bỏ trống branchId -> chỉ thấy dữ liệu CN01, không lộ mã và SĐT CN02
		ReferralAnalyticsResponse bmRes = service.getAnalytics(managerToken, managerId, BUSINESS_ID, null, 30, 20);
		assertThat(bmRes.totalReferrals()).isEqualTo(1);
		assertThat(bmRes.totalClicks()).isEqualTo(5);
		assertThat(bmRes.totalConversions()).isEqualTo(2);
		assertThat(bmRes.conversionRatePercent()).isEqualByComparingTo("40.00");
		assertThat(bmRes.topAmbassadors()).hasSize(1);
		assertThat(bmRes.topAmbassadors().get(0).code()).isEqualTo("QA252CN01");
		assertThat(bmRes.topAmbassadors().get(0).referrerPhone()).isEqualTo("0900018111");

		// Chủ cơ sở (OWNER) bỏ trống branchId -> vẫn xem toàn bộ 3 mã của cơ sở
		ReferralAnalyticsResponse ownerRes = service.getAnalytics(TOKEN, USER_ID, BUSINESS_ID, null, 30, 20);
		assertThat(ownerRes.totalReferrals()).isEqualTo(3);
		assertThat(ownerRes.topAmbassadors()).hasSize(3);
	}
}
