package com.cxshield.backend.kpi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.alert.AlertChannelType;
import com.cxshield.backend.alert.ChannelBroadcaster;
import com.cxshield.backend.alert.ChannelBroadcaster.Delivery;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.BranchAccessGuard;
import com.cxshield.backend.kpi.KpiRepository.ComplaintRow;
import com.cxshield.backend.kpi.KpiRepository.RatingRow;
import com.cxshield.backend.kpi.KpiRepository.SettingsRow;
import com.cxshield.backend.kpi.KpiRepository.StaffRow;
import com.cxshield.backend.kpi.KpiRepository.TransactionRow;
import com.cxshield.backend.kpi.KpiService.AnnounceResult;
import com.cxshield.backend.kpi.KpiService.KpiEntry;
import com.cxshield.backend.kpi.KpiService.KpiSettings;
import com.cxshield.backend.kpi.KpiService.Leaderboard;
import com.cxshield.backend.shift.ShiftRepository;
import com.cxshield.backend.shift.ShiftRepository.ShiftRow;

class KpiServiceTest {

	private static final String TOKEN = "t";
	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final UUID branchId = UUID.randomUUID();
	private final UUID morning = UUID.randomUUID();
	private final UUID evening = UUID.randomUUID();
	private final UUID lan = UUID.randomUUID();

	private AccountRepository accounts;
	private KpiRepository repository;
	private ShiftRepository shifts;
	private ChannelBroadcaster broadcaster;
	private KpiService service;

	@BeforeEach
	void setUp() {
		accounts = mock(AccountRepository.class);
		repository = mock(KpiRepository.class);
		shifts = mock(ShiftRepository.class);
		broadcaster = mock(ChannelBroadcaster.class);
		// Thứ Năm 17/12/2026 10:00 giờ Việt Nam.
		service = new KpiService(new BranchAccessGuard(accounts), repository, shifts, broadcaster, null,
				Clock.fixed(Instant.parse("2026-12-17T03:00:00Z"), ZoneOffset.UTC));
		role("OWNER");
		when(accounts.findBranches(TOKEN, businessId)).thenReturn(
				List.of(new BranchRow(branchId, businessId, "CN01", "Q1", null, null, "ACTIVE", null)));
		when(shifts.findByBranch(branchId)).thenReturn(List.of(
				new ShiftRow(morning, branchId, "Ca sáng", "06:00", "14:00", null, null),
				new ShiftRow(evening, branchId, "Ca tối", "14:00", "22:00", null, null)));
		when(repository.findSettings(any(), anyString())).thenReturn(Optional.empty());
		when(repository.findStaff(businessId)).thenReturn(List.of(new StaffRow(lan, "TN01", "Nguyễn Lan")));
	}

	private void role(String role) {
		when(accounts.findActiveMemberships(TOKEN, userId))
			.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role), null)));
	}

	private static Instant vn(String day, String time) {
		return Instant.parse("2026-12-" + day + "T" + time + ":00+07:00");
	}

	private void sampleWeek() {
		when(repository.findTransactions(any(), any(), any())).thenReturn(List.of(
				new TransactionRow(vn("15", "08:00"), null, lan, "A01"),
				new TransactionRow(vn("15", "09:00"), null, lan, "A02"),
				new TransactionRow(vn("15", "10:00"), null, null, "B01"),
				new TransactionRow(vn("16", "18:00"), null, null, "B02")));
		when(repository.findRatings(any(), any(), any())).thenReturn(List.of(
				new RatingRow(vn("15", "08:30"), 5, "A01", null, null, null, lan, vn("15", "08:00")),
				new RatingRow(vn("15", "10:30"), 4, "B01", null, null, null, null, null),
				new RatingRow(vn("16", "18:30"), 2, "B02", null, null, null, null, null)));
		when(repository.findComplaints(any(), any(), any())).thenReturn(List.of(
				new ComplaintRow(vn("16", "18:31"), vn("16", "18:30"), "B02", null, null, null, "open", null, true)));
	}

	@Test
	void shiftLeaderboardScoresAndGivesBonusToLeader() {
		when(repository.findSettings(branchId, "SHIFT")).thenReturn(Optional.of(new SettingsRow(UUID.randomUUID(),
				branchId, "SHIFT", Map.of("reviewRate", 50, "satisfaction", 50, "complaintResolution", 0), 50.0,
				500_000L, 10L, false)));
		sampleWeek();

		Leaderboard board = service.leaderboard(TOKEN, userId, businessId, branchId, "shift", "week", 0);

		assertThat(board.from()).isEqualTo(LocalDate.of(2026, 12, 14));
		assertThat(board.to()).isEqualTo(LocalDate.of(2026, 12, 20));
		KpiEntry first = board.entries().get(0);
		// Ca sáng: 3 hoá đơn, 2 đánh giá → 66,7% / mục tiêu 50% = 100; hài lòng 100% → 100 điểm.
		assertThat(first.name()).isEqualTo("Ca sáng");
		assertThat(first.score()).isEqualTo(100.0);
		assertThat(first.reviewRate()).isEqualTo(66.7);
		assertThat(first.bonus()).isEqualTo(500_000);
		KpiEntry second = board.entries().get(1);
		// Ca tối: 1 hoá đơn, 1 đánh giá 2 sao → xin ĐG 100, hài lòng 0 → 50 điểm.
		assertThat(second.name()).isEqualTo("Ca tối");
		assertThat(second.score()).isEqualTo(50.0);
		assertThat(second.reopened()).isEqualTo(1);
		assertThat(second.bonus()).isZero();
	}

	@Test
	void complaintComponentPenalisesReopened() {
		sampleWeek();

		Leaderboard board = service.leaderboard(TOKEN, userId, businessId, branchId, "SHIFT", "WEEK", 0);

		KpiEntry evening = board.entries().stream().filter(e -> e.name().equals("Ca tối")).findFirst().orElseThrow();
		assertThat(evening.complaints()).isEqualTo(1);
		assertThat(evening.complaintScore()).isEqualTo(0.0);
		KpiEntry morningEntry = board.entries().get(0);
		assertThat(morningEntry.complaintScore()).isEqualTo(100.0);
	}

	@Test
	void staffAndAreaScopesGroupDifferently() {
		sampleWeek();

		Leaderboard staff = service.leaderboard(TOKEN, userId, businessId, branchId, "STAFF", "WEEK", 0);
		assertThat(staff.entries()).extracting(KpiEntry::name).containsExactly("Nguyễn Lan");
		assertThat(staff.entries().get(0).detail()).isEqualTo("TN01");

		Leaderboard area = service.leaderboard(TOKEN, userId, businessId, branchId, "AREA", "WEEK", 0);
		assertThat(area.entries()).extracting(KpiEntry::name).containsExactlyInAnyOrder("Khu vực A", "Khu vực B");
	}

	@Test
	void previousMonthPeriod() {
		Leaderboard board = service.leaderboard(TOKEN, userId, businessId, branchId, "SHIFT", "MONTH", -1);

		assertThat(board.from()).isEqualTo(LocalDate.of(2026, 11, 1));
		assertThat(board.to()).isEqualTo(LocalDate.of(2026, 11, 30));
		verify(repository).findTransactions(branchId, Instant.parse("2026-10-31T17:00:00Z"),
				Instant.parse("2026-11-30T17:00:00Z"));
		assertThat(board.entries()).allMatch(e -> e.score() == null && e.bonus() == 0);
	}

	@Test
	void saveSettingsValidatesAndStoresNormalizedWeights() {
		assertThatThrownBy(() -> service.saveSettings(TOKEN, userId, businessId, branchId,
				new KpiSettings("SHIFT", Map.of("reviewRate", 0), 30, 0, 10, false)))
			.isInstanceOf(ApiException.class).hasMessageContaining("ít nhất một");
		assertThatThrownBy(() -> service.saveSettings(TOKEN, userId, businessId, branchId,
				new KpiSettings("SHIFT", Map.of("reviewRate", 50), 0, 0, 10, false)))
			.isInstanceOf(ApiException.class).hasMessageContaining("Mục tiêu");
		assertThatThrownBy(() -> service.saveSettings(TOKEN, userId, businessId, branchId,
				new KpiSettings("TEAM", Map.of("reviewRate", 50), 30, 0, 10, false)))
			.isInstanceOf(ApiException.class).hasMessageContaining("Phạm vi");

		service.saveSettings(TOKEN, userId, businessId, branchId,
				new KpiSettings("staff", Map.of("reviewRate", 60, "satisfaction", 40), 25, 1_000_000, 5, true));

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository).saveSettings(captor.capture());
		assertThat(captor.getValue()).containsEntry("scope", "STAFF").containsEntry("bonus_fund", 1_000_000L)
			.containsEntry("notify_zalo", true);
		assertThat(captor.getValue().get("weights"))
			.isEqualTo(Map.of("reviewRate", 60, "satisfaction", 40, "complaintResolution", 0));
	}

	@Test
	void staffCannotChangeSettingsOrAnnounce() {
		role("CASHIER");

		assertThat(service.leaderboard(TOKEN, userId, businessId, branchId, "SHIFT", "WEEK", 0)).isNotNull();
		assertThatThrownBy(() -> service.saveSettings(TOKEN, userId, businessId, branchId,
				new KpiSettings("SHIFT", Map.of("reviewRate", 50), 30, 0, 10, false)))
			.isInstanceOf(ApiException.class).hasMessageContaining("Chỉ Chủ cơ sở");
		assertThatThrownBy(() -> service.announce(TOKEN, userId, businessId, branchId, "SHIFT", "WEEK", 0))
			.isInstanceOf(ApiException.class);
		verify(repository, never()).saveSettings(anyMap());
	}

	@Test
	void announceSendsZaloOnlyWhenEnabled() {
		sampleWeek();
		when(repository.findSettings(branchId, "SHIFT")).thenReturn(Optional.of(new SettingsRow(UUID.randomUUID(),
				branchId, "SHIFT", Map.of("reviewRate", 40, "satisfaction", 30, "complaintResolution", 30), 30.0,
				300_000L, 10L, true)));
		when(broadcaster.broadcast(eq(branchId), eq(Set.of(AlertChannelType.ZALO)), eq("KPI_LEADERBOARD"), anyString(),
				anyString(), anyInt()))
			.thenReturn(List.of(new Delivery(AlertChannelType.ZALO, "Nhóm ***", true, null)));

		AnnounceResult result = service.announce(TOKEN, userId, businessId, branchId, "SHIFT", "WEEK", 0);

		assertThat(result.message()).contains("1. Ca sáng").contains("300.000 ₫");
		assertThat(result.deliveries()).hasSize(1);
	}

	@Test
	void announceWithoutDataIsRejected() {
		assertThatThrownBy(() -> service.announce(TOKEN, userId, businessId, branchId, "SHIFT", "WEEK", 0))
			.isInstanceOf(ApiException.class).hasMessageContaining("chưa có dữ liệu");
		verify(broadcaster, never()).broadcast(any(), any(), any(), any(), any(), anyInt());
	}

	@Test
	void areaPrefixParsing() {
		assertThat(KpiService.area("a12")).isEqualTo("A");
		assertThat(KpiService.area("VIP-03")).isEqualTo("VIP");
		assertThat(KpiService.area("15")).isEqualTo("15");
		assertThat(KpiService.area(" ")).isNull();
	}

}
