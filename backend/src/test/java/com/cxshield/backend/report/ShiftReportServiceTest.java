package com.cxshield.backend.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.BranchAccessGuard;
import com.cxshield.backend.report.ShiftReportRepository.RatingRow;
import com.cxshield.backend.report.ShiftReportRepository.StaffRow;
import com.cxshield.backend.report.ShiftReportRepository.TransactionRow;
import com.cxshield.backend.report.dto.ShiftReportDtos.GroupMetrics;
import com.cxshield.backend.report.dto.ShiftReportDtos.ShiftReportResponse;
import com.cxshield.backend.shift.ShiftRepository;
import com.cxshield.backend.shift.ShiftRepository.ShiftRow;

class ShiftReportServiceTest {

	private static final String TOKEN = "t";
	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final UUID branchId = UUID.randomUUID();
	private final UUID morning = UUID.randomUUID();
	private final UUID evening = UUID.randomUUID();
	private final UUID lan = UUID.randomUUID();
	private final UUID minh = UUID.randomUUID();

	private AccountRepository accounts;
	private ShiftRepository shifts;
	private ShiftReportRepository repository;
	private ShiftReportService service;

	@BeforeEach
	void setUp() {
		accounts = mock(AccountRepository.class);
		shifts = mock(ShiftRepository.class);
		repository = mock(ShiftReportRepository.class);
		service = new ShiftReportService(new BranchAccessGuard(accounts), shifts, repository,
				Clock.fixed(Instant.parse("2026-12-17T03:00:00Z"), ZoneOffset.UTC));
		role("BRANCH_MANAGER");
		when(accounts.findBranches(TOKEN, businessId)).thenReturn(
				List.of(new BranchRow(branchId, businessId, "CN01", "Q1", null, null, "ACTIVE", null)));
		when(shifts.findByBranch(branchId)).thenReturn(List.of(
				new ShiftRow(morning, branchId, "Ca sáng", "06:00", "14:00", null, null),
				new ShiftRow(evening, branchId, "Ca tối", "14:00", "22:00", null, null)));
		when(repository.findStaff(businessId)).thenReturn(
				List.of(new StaffRow(lan, "TN01", "Nguyễn Lan"), new StaffRow(minh, "TN02", "Trần Minh")));
	}

	private void role(String role) {
		when(accounts.findActiveMemberships(TOKEN, userId))
			.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role), null)));
	}

	private static Instant vn(String localTime) {
		return Instant.parse("2026-12-16T" + localTime + ":00+07:00");
	}

	@Test
	void groupsRevenueAndRatingsByShiftAndCashier() {
		UUID tx1 = UUID.randomUUID();
		when(repository.findTransactions(any(), any(), any())).thenReturn(List.of(
				new TransactionRow(tx1, vn("08:00"), 200_000L, null, lan),
				new TransactionRow(UUID.randomUUID(), vn("09:00"), 100_000L, null, lan),
				new TransactionRow(UUID.randomUUID(), vn("19:00"), 300_000L, null, minh),
				new TransactionRow(UUID.randomUUID(), vn("23:30"), 50_000L, null, null)));
		when(repository.findRatings(any(), any(), any())).thenReturn(List.of(
				// quét hoá đơn của Lan lúc 08:00, quét lúc 15:00 vẫn tính ca sáng theo giờ thanh toán
				new RatingRow(vn("15:00"), 5, null, null, null, lan, vn("08:00")),
				// QR của ca tối
				new RatingRow(vn("10:00"), 4, evening, null, null, null, null),
				// không có dấu vết: theo giờ quét
				new RatingRow(vn("20:00"), 2, null, minh, null, null, null)));

		ShiftReportResponse r = service.report(TOKEN, userId, businessId, branchId, null, null);

		GroupMetrics m = r.shifts().get(0);
		assertThat(m.name()).isEqualTo("Ca sáng");
		assertThat(m.detail()).isEqualTo("06:00–14:00");
		assertThat(m.transactionCount()).isEqualTo(2);
		assertThat(m.revenue()).isEqualTo(300_000);
		assertThat(m.avgBill()).isEqualTo(150_000);
		assertThat(m.ratingCount()).isEqualTo(1);
		assertThat(m.fiveStarRate()).isEqualTo(100.0);
		assertThat(m.reviewRate()).isEqualTo(50.0);

		GroupMetrics e = r.shifts().get(1);
		assertThat(e.revenue()).isEqualTo(300_000);
		assertThat(e.ratingCount()).isEqualTo(2);
		assertThat(e.fiveStarRate()).isEqualTo(0.0);
		assertThat(e.satisfiedRate()).isEqualTo(50.0);
		assertThat(e.avgStars()).isEqualTo(3.0);

		assertThat(r.shifts()).hasSize(3);
		assertThat(r.shifts().get(2).id()).isNull();
		assertThat(r.shifts().get(2).revenue()).isEqualTo(50_000);

		assertThat(r.cashiers()).extracting(GroupMetrics::name)
			.containsExactly("Nguyễn Lan", "Trần Minh", "Chưa xác định thu ngân");
		assertThat(r.cashiers().get(0).detail()).isEqualTo("TN01");
		assertThat(r.cashiers().get(0).ratingCount()).isEqualTo(1);
		assertThat(r.cashiers().get(1).ratingCount()).isEqualTo(1);

		assertThat(r.total().revenue()).isEqualTo(650_000);
		assertThat(r.total().ratingCount()).isEqualTo(3);
	}

	@Test
	void storedShiftWinsOverPaidTime() {
		when(repository.findTransactions(any(), any(), any()))
			.thenReturn(List.of(new TransactionRow(UUID.randomUUID(), vn("08:00"), 10L, evening, null)));

		ShiftReportResponse r = service.report(TOKEN, userId, businessId, branchId, null, null);

		assertThat(r.shifts().get(0).transactionCount()).isZero();
		assertThat(r.shifts().get(1).transactionCount()).isEqualTo(1);
		assertThat(r.shifts().get(0).avgBill()).isNull();
		assertThat(r.shifts().get(0).reviewRate()).isNull();
	}

	@Test
	void periodUsesVietnamDayBoundaries() {
		ShiftReportResponse r = service.report(TOKEN, userId, businessId, branchId, LocalDate.of(2026, 12, 16),
				LocalDate.of(2026, 12, 16));

		assertThat(r.from()).isEqualTo(LocalDate.of(2026, 12, 16));
		verify(repository).findTransactions(branchId, Instant.parse("2026-12-15T17:00:00Z"),
				Instant.parse("2026-12-16T17:00:00Z"));
	}

	@Test
	void cashierRoleCannotSeeRevenue() {
		role("CASHIER");

		assertThatThrownBy(() -> service.report(TOKEN, userId, businessId, branchId, null, null))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("doanh thu");
		verify(repository, never()).findTransactions(any(), any(), any());
	}

	@Test
	void invalidRangeRejected() {
		assertThatThrownBy(() -> service.report(TOKEN, userId, businessId, branchId, LocalDate.of(2026, 12, 10),
				LocalDate.of(2026, 12, 1)))
			.isInstanceOf(ApiException.class);
	}

}
