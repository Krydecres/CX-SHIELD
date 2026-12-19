package com.cxshield.backend.report.returning;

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
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.report.returning.ReturningCustomerDtos.ReturningCustomerReportResponse;
import com.cxshield.backend.report.returning.ReturningCustomerRepository.DetractorReturnRow;

/**
 * SCRUM-293 (E31.2 / D5-06): Unit test báo cáo tỷ lệ khách từng chê quay lại cơ sở.
 */
class ReturningCustomerServiceTest {

	private static final String TOKEN = "owner-token";
	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID OTHER_ID = UUID.randomUUID();
	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID BRANCH_ID = UUID.randomUUID();
	private static final Instant NOW = Instant.parse("2026-12-15T06:00:00Z");

	private AccountRepository accountRepository;
	private ReturningCustomerRepository repository;
	private ReturningCustomerService service;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		repository = new ReturningCustomerRepository(null, true);
		repository.clearForTest();
		service = new ReturningCustomerService(accountRepository, repository, Clock.fixed(NOW, ZoneOffset.UTC));

		when(accountRepository.findActiveMemberships(TOKEN, USER_ID)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), BUSINESS_ID, "ACTIVE", new RoleRef("OWNER"), null)));
		when(accountRepository.findActiveMemberships(TOKEN, OTHER_ID)).thenReturn(List.of());
		when(accountRepository.findBranch(TOKEN, BRANCH_ID)).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "CN01", "Quận 1", null, null, "ACTIVE", null)));
	}

	@Test
	void reportCalculatesReturnRateRecoveryRateAndAverageDaysAccurately() {
		Instant neg1 = NOW.minus(20, ChronoUnit.DAYS);
		Instant ret1 = NOW.minus(10, ChronoUnit.DAYS); // 10 days
		Instant neg2 = NOW.minus(30, ChronoUnit.DAYS);
		Instant ret2 = NOW.minus(10, ChronoUnit.DAYS); // 20 days

		repository.addForTest(new DetractorReturnRow(BUSINESS_ID, BRANCH_ID, "Quận 1", "0901", "Lê Văn A",
				"0901111111", 1, neg1, 2, true, ret1, 5, true));
		repository.addForTest(new DetractorReturnRow(BUSINESS_ID, BRANCH_ID, "Quận 1", "0902", "Phạm Thị B",
				"0902222222", 2, neg2, 1, true, ret2, 3, false));
		repository.addForTest(new DetractorReturnRow(BUSINESS_ID, BRANCH_ID, "Quận 1", "0903", "Khách C",
				"0903333333", 2, neg1, 0, false, null, null, false));
		repository.addForTest(new DetractorReturnRow(BUSINESS_ID, BRANCH_ID, "Quận 1", "0904", "Khách D",
				"0904444444", 3, neg1, 0, false, null, null, false));

		ReturningCustomerReportResponse report = service.getReport(TOKEN, USER_ID, BUSINESS_ID, BRANCH_ID, 90);

		assertThat(report.totalDetractors()).isEqualTo(4);
		assertThat(report.returnedCount()).isEqualTo(2);
		assertThat(report.improvedToSatisfiedCount()).isEqualTo(1);
		assertThat(report.returnRatePercent()).isEqualByComparingTo("50.00");
		assertThat(report.recoveryRatePercent()).isEqualByComparingTo("50.00");
		assertThat(report.avgDaysToReturn()).isEqualByComparingTo("15.0");
		assertThat(report.returningCustomers()).hasSize(2);
	}

	@Test
	void reportHandlesZeroDetractorsWithoutDivisionByZero() {
		ReturningCustomerReportResponse report = service.getReport(TOKEN, USER_ID, BUSINESS_ID, null, 90);

		assertThat(report.totalDetractors()).isEqualTo(0);
		assertThat(report.returnedCount()).isEqualTo(0);
		assertThat(report.returnRatePercent()).isEqualByComparingTo("0.00");
		assertThat(report.recoveryRatePercent()).isEqualByComparingTo("0.00");
		assertThat(report.avgDaysToReturn()).isEqualByComparingTo("0.0");
	}

	@Test
	void reportRejectsUnauthorizedUserAndInvalidDays() {
		assertThatThrownBy(() -> service.getReport(TOKEN, OTHER_ID, BUSINESS_ID, null, 90))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(403);
				assertThat(ex.getCode()).isEqualTo("BUSINESS_FORBIDDEN");
			});

		assertThatThrownBy(() -> service.getReport(TOKEN, USER_ID, BUSINESS_ID, null, 500))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus().value()).isEqualTo(422);
				assertThat(ex.getCode()).isEqualTo("INVALID_PERIOD");
			});
	}

	@Test
	void branchManagerWithoutBranchIdOnlySeesAssignedBranchAndReceivesExplicitBranchId() {
		UUID branch2Id = UUID.randomUUID();
		UUID managerId = UUID.randomUUID();
		String managerToken = "bm-token";

		when(accountRepository.findActiveMemberships(managerToken, managerId)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), BUSINESS_ID, "ACTIVE", new RoleRef("BRANCH_MANAGER"), null)));
		when(accountRepository.findBranches(managerToken, BUSINESS_ID)).thenReturn(List.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "BR1", "Quận 1", null, null, "ACTIVE", null)));

		Instant neg = NOW.minus(15, ChronoUnit.DAYS);
		Instant ret = NOW.minus(5, ChronoUnit.DAYS);
		repository.addForTest(new DetractorReturnRow(BUSINESS_ID, BRANCH_ID, "Quận 1", "0901", "Khách BR1",
				"0901111111", 2, neg, 1, true, ret, 5, true));
		repository.addForTest(new DetractorReturnRow(BUSINESS_ID, branch2Id, "Quận 2", "0902", "Khách BR2",
				"0902222222", 1, neg, 1, true, ret, 4, true));

		// BRANCH_MANAGER bỏ trống branchId -> tự khóa vào BR1, trả rõ branchId=BR1, không lộ dữ liệu BR2
		ReturningCustomerReportResponse bmReport = service.getReport(managerToken, managerId, BUSINESS_ID, null, 30);
		assertThat(bmReport.branchId()).isEqualTo(BRANCH_ID);
		assertThat(bmReport.totalDetractors()).isEqualTo(1);
		assertThat(bmReport.returnedCount()).isEqualTo(1);
		assertThat(bmReport.returningCustomers()).hasSize(1);
		assertThat(bmReport.returningCustomers().get(0).customerName()).isEqualTo("Khách BR1");

		// OWNER bỏ trống branchId -> vẫn xem toàn cơ sở (branchId=null, cả BR1 và BR2)
		ReturningCustomerReportResponse ownerReport = service.getReport(TOKEN, USER_ID, BUSINESS_ID, null, 30);
		assertThat(ownerReport.branchId()).isNull();
		assertThat(ownerReport.totalDetractors()).isEqualTo(2);
	}
}
