package com.cxshield.backend.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.report.BranchComparisonRepository.ComplaintRow;
import com.cxshield.backend.report.BranchComparisonRepository.FunnelRow;
import com.cxshield.backend.report.dto.BranchComparisonDtos.BranchComparisonResponse;
import com.cxshield.backend.report.dto.BranchComparisonDtos.BranchMetrics;

class BranchComparisonServiceTest {

	private static final String TOKEN = "token";
	private static final UUID BUSINESS = UUID.randomUUID();
	private static final UUID Q1 = UUID.randomUUID();
	private static final UUID Q3 = UUID.randomUUID();
	private static final UUID Q7 = UUID.randomUUID();

	private AccountRepository accounts;
	private BranchComparisonRepository repository;
	private BranchComparisonService service;

	@BeforeEach
	void setUp() {
		accounts = mock(AccountRepository.class);
		repository = mock(BranchComparisonRepository.class);
		service = new BranchComparisonService(accounts, repository,
				Clock.fixed(Instant.parse("2026-12-17T03:00:00Z"), ZoneOffset.UTC));
		when(accounts.findBranches(TOKEN, BUSINESS)).thenReturn(List.of(branch(Q1, "CN01", "Quận 1"),
				branch(Q3, "CN02", "Quận 3"), branch(Q7, "CN03", "Quận 7")));
		when(repository.findFunnel(eq(TOKEN), eq(BUSINESS), any(), any())).thenReturn(List.of());
		when(repository.findComplaints(eq(TOKEN), eq(BUSINESS), any(), any())).thenReturn(List.of());
	}

	private static BranchRow branch(UUID id, String code, String name) {
		return new BranchRow(id, BUSINESS, code, name, null, null, "ACTIVE", null);
	}

	@Test
	void computesRatesPerBranchAndRanksBySatisfaction() {
		when(repository.findFunnel(eq(TOKEN), eq(BUSINESS), any(), any())).thenReturn(List.of(
				new FunnelRow(Q1, 100, 80, 60, 40), new FunnelRow(Q3, 50, 40, 36, 30)));
		when(repository.findComplaints(eq(TOKEN), eq(BUSINESS), any(), any())).thenReturn(List.of(
				new ComplaintRow(Q1, 10, 8, 90.0), new ComplaintRow(Q3, 4, 2, 30.0)));

		BranchComparisonResponse response = service.compare(TOKEN, BUSINESS, null, null);

		assertThat(response.branches()).extracting(BranchMetrics::branchCode).containsExactly("CN02", "CN01", "CN03");
		BranchMetrics q3 = response.branches().get(0);
		assertThat(q3.rank()).isEqualTo(1);
		assertThat(q3.satisfactionRate()).isEqualTo(90.0);
		assertThat(q3.redirectRate()).isEqualTo(60.0);
		assertThat(q3.resolvedRate()).isEqualTo(50.0);
		assertThat(q3.avgResolveMinutes()).isEqualTo(30.0);
		BranchMetrics q1 = response.branches().get(1);
		assertThat(q1.satisfactionRate()).isEqualTo(75.0);
		assertThat(q1.complaintCount()).isEqualTo(10);
	}

	@Test
	void branchWithoutDataIsListedLastWithNullRates() {
		when(repository.findFunnel(eq(TOKEN), eq(BUSINESS), any(), any()))
			.thenReturn(List.of(new FunnelRow(Q1, 10, 5, 1, 0)));

		BranchComparisonResponse response = service.compare(TOKEN, BUSINESS, null, null);

		BranchMetrics last = response.branches().get(2);
		assertThat(response.branches().get(0).branchId()).isEqualTo(Q1);
		assertThat(last.scanCount()).isZero();
		assertThat(last.satisfactionRate()).isNull();
		assertThat(last.redirectRate()).isNull();
		assertThat(last.avgResolveMinutes()).isNull();
		assertThat(last.rank()).isEqualTo(3);
	}

	@Test
	void totalsWeightResolveTimeByResolvedCount() {
		when(repository.findFunnel(eq(TOKEN), eq(BUSINESS), any(), any())).thenReturn(List.of(
				new FunnelRow(Q1, 100, 80, 60, 40), new FunnelRow(Q3, 50, 40, 36, 30)));
		when(repository.findComplaints(eq(TOKEN), eq(BUSINESS), any(), any())).thenReturn(List.of(
				new ComplaintRow(Q1, 10, 8, 90.0), new ComplaintRow(Q3, 4, 2, 30.0)));

		BranchComparisonResponse response = service.compare(TOKEN, BUSINESS, null, null);

		assertThat(response.totals().scanCount()).isEqualTo(150);
		assertThat(response.totals().satisfactionRate()).isEqualTo(80.0);
		assertThat(response.totals().redirectRate()).isEqualTo(46.7);
		assertThat(response.totals().complaintCount()).isEqualTo(14);
		assertThat(response.totals().resolvedRate()).isEqualTo(71.4);
		// (90 × 8 + 30 × 2) / 10 = 78
		assertThat(response.totals().avgResolveMinutes()).isEqualTo(78.0);
	}

	@Test
	void tieOnSatisfactionFavoursMoreRatings() {
		when(repository.findFunnel(eq(TOKEN), eq(BUSINESS), any(), any())).thenReturn(List.of(
				new FunnelRow(Q1, 10, 4, 2, 0), new FunnelRow(Q7, 30, 20, 10, 0)));

		BranchComparisonResponse response = service.compare(TOKEN, BUSINESS, null, null);

		assertThat(response.branches()).extracting(BranchMetrics::branchId).startsWith(Q7, Q1);
	}

	@Test
	void defaultsToLast30DaysInVietnamTime() {
		BranchComparisonResponse response = service.compare(TOKEN, BUSINESS, null, null);

		assertThat(response.to()).isEqualTo(LocalDate.of(2026, 12, 17));
		assertThat(response.from()).isEqualTo(LocalDate.of(2026, 11, 18));
		verify(repository).findFunnel(TOKEN, BUSINESS, LocalDate.of(2026, 11, 18), LocalDate.of(2026, 12, 17));
	}

	@Test
	void rejectsReversedOrTooLongRange() {
		assertThatThrownBy(() -> service.compare(TOKEN, BUSINESS, LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1)))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Ngày bắt đầu");
		assertThatThrownBy(() -> service.compare(TOKEN, BUSINESS, LocalDate.of(2025, 1, 1), LocalDate.of(2026, 12, 1)))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("1 năm");
		verify(repository, never()).findFunnel(any(), any(), any(), any());
	}

	@Test
	void businessWithoutAccessIsNotFound() {
		UUID other = UUID.randomUUID();
		when(accounts.findBranches(TOKEN, other)).thenReturn(List.of());

		assertThatThrownBy(() -> service.compare(TOKEN, other, null, null))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("không có quyền");
		verify(repository, never()).findFunnel(any(), any(), any(), any());
	}

}
