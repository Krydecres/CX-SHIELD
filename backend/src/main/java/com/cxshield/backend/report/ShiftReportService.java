package com.cxshield.backend.report;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.BranchAccessGuard;
import com.cxshield.backend.report.ShiftReportRepository.RatingRow;
import com.cxshield.backend.report.ShiftReportRepository.StaffRow;
import com.cxshield.backend.report.ShiftReportRepository.TransactionRow;
import com.cxshield.backend.report.dto.ShiftReportDtos.GroupMetrics;
import com.cxshield.backend.report.dto.ShiftReportDtos.ShiftReportResponse;
import com.cxshield.backend.shift.ShiftMatcher;
import com.cxshield.backend.shift.ShiftRepository;
import com.cxshield.backend.shift.ShiftRepository.ShiftRow;

/**
 * Đối soát doanh thu với đánh giá theo ca làm việc và theo thu ngân (E10.3 · D5-09).
 * <ul>
 * <li>Hoá đơn POS gán ca theo shift_id đã lưu, nếu chưa có thì theo giờ thanh toán; gán thu ngân theo
 * cashier_membership_id (mã nhân viên trên hoá đơn POS khớp mã nhân viên trong D3-04).</li>
 * <li>Lượt đánh giá gán ca theo: mã QR của ca → hoá đơn POS khách quét → giờ thanh toán hoá đơn → giờ quét;
 * gán nhân viên theo: thu ngân của hoá đơn → mã QR của nhân viên.</li>
 * </ul>
 * Chỉ Chủ cơ sở / Quản lý chi nhánh xem được vì có doanh thu.
 */
@Service
public class ShiftReportService {

	static final int DEFAULT_RANGE_DAYS = 30;
	static final int MAX_RANGE_DAYS = 366;
	static final String DENIED = "Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được xem báo cáo doanh thu theo ca.";

	private final BranchAccessGuard guard;
	private final ShiftRepository shiftRepository;
	private final ShiftReportRepository repository;
	private final Clock clock;

	@Autowired
	public ShiftReportService(BranchAccessGuard guard, ShiftRepository shiftRepository,
			ShiftReportRepository repository) {
		this(guard, shiftRepository, repository, Clock.system(ShiftMatcher.VIETNAM));
	}

	ShiftReportService(BranchAccessGuard guard, ShiftRepository shiftRepository, ShiftReportRepository repository,
			Clock clock) {
		this.guard = guard;
		this.shiftRepository = shiftRepository;
		this.repository = repository;
		this.clock = clock;
	}

	public ShiftReportResponse report(String token, UUID userId, UUID businessId, UUID branchId, LocalDate from,
			LocalDate to) {
		guard.requireManager(token, userId, businessId, branchId, DENIED);
		Period period = period(from, to, clock);
		List<ShiftRow> shifts = shiftRepository.findByBranch(branchId);
		Attributed data = attribute(shifts, repository.findTransactions(branchId, period.start(), period.end()),
				repository.findRatings(branchId, period.start(), period.end()));

		Map<UUID, StaffRow> staff = new HashMap<>();
		for (StaffRow row : repository.findStaff(businessId)) {
			staff.put(row.id(), row);
		}

		List<GroupMetrics> byShift = new ArrayList<>();
		for (ShiftRow shift : shifts) {
			byShift.add(data.byShift().getOrDefault(shift.id(), new Acc())
				.toMetrics(shift.id(), shift.name(), shift.startTime() + "–" + shift.endTime()));
		}
		Acc noShift = data.byShift().get(null);
		if (noShift != null && !noShift.isEmpty()) {
			byShift.add(noShift.toMetrics(null, "Ngoài ca / chưa gán ca", null));
		}

		List<GroupMetrics> byCashier = new ArrayList<>();
		data.byCashier().forEach((id, acc) -> {
			if (id == null) {
				return;
			}
			StaffRow s = staff.get(id);
			String name = s == null || s.fullName() == null || s.fullName().isBlank() ? "Nhân viên" : s.fullName();
			byCashier.add(acc.toMetrics(id, name, s == null ? null : s.staffCode()));
		});
		byCashier.sort(Comparator.comparingLong(GroupMetrics::revenue).reversed()
			.thenComparing(GroupMetrics::ratingCount, Comparator.reverseOrder()));
		Acc noCashier = data.byCashier().get(null);
		if (noCashier != null && !noCashier.isEmpty()) {
			byCashier.add(noCashier.toMetrics(null, "Chưa xác định thu ngân", null));
		}

		return new ShiftReportResponse(branchId, period.from(), period.to(), data.total().toMetrics(null, "Tổng", null),
				byShift, byCashier);
	}

	// ------------------------------------------------------------------ Gán ca / nhân viên

	/** Kết quả gán: theo ca (khoá null = ngoài ca), theo thu ngân (khoá null = chưa xác định), tổng. */
	public record Attributed(Map<UUID, Acc> byShift, Map<UUID, Acc> byCashier, Acc total) {
	}

	public static Attributed attribute(List<ShiftRow> shifts, List<TransactionRow> transactions,
			List<RatingRow> ratings) {
		Map<UUID, Acc> byShift = new LinkedHashMap<>();
		Map<UUID, Acc> byCashier = new LinkedHashMap<>();
		Acc total = new Acc();
		for (TransactionRow tx : transactions) {
			long amount = tx.amount() == null ? 0 : tx.amount();
			UUID shift = tx.shiftId() != null ? tx.shiftId() : ShiftMatcher.match(shifts, tx.paidAt());
			byShift.computeIfAbsent(shift, k -> new Acc()).addTransaction(amount);
			byCashier.computeIfAbsent(tx.cashierMembershipId(), k -> new Acc()).addTransaction(amount);
			total.addTransaction(amount);
		}
		for (RatingRow rating : ratings) {
			if (rating.starRating() == null) {
				continue;
			}
			UUID shift = firstNonNull(rating.qrShiftId(), rating.txShiftId(),
					ShiftMatcher.match(shifts, rating.txPaidAt()), ShiftMatcher.match(shifts, rating.startedAt()));
			UUID cashier = firstNonNull(rating.txCashierId(), rating.qrMembershipId());
			byShift.computeIfAbsent(shift, k -> new Acc()).addRating(rating.starRating());
			byCashier.computeIfAbsent(cashier, k -> new Acc()).addRating(rating.starRating());
			total.addRating(rating.starRating());
		}
		return new Attributed(byShift, byCashier, total);
	}

	@SafeVarargs
	private static <T> T firstNonNull(T... values) {
		for (T value : values) {
			if (value != null) {
				return value;
			}
		}
		return null;
	}

	/** Bộ cộng dồn số liệu của một nhóm (ca / nhân viên). */
	public static final class Acc {

		long transactions;
		long revenue;
		long ratings;
		long fiveStars;
		long satisfied;
		long starSum;

		void addTransaction(long amount) {
			transactions++;
			revenue += amount;
		}

		void addRating(int stars) {
			ratings++;
			starSum += stars;
			if (stars >= 4) {
				satisfied++;
			}
			if (stars == 5) {
				fiveStars++;
			}
		}

		public boolean isEmpty() {
			return transactions == 0 && ratings == 0;
		}

		public long transactions() {
			return transactions;
		}

		public long ratings() {
			return ratings;
		}

		public long fiveStars() {
			return fiveStars;
		}

		public long satisfied() {
			return satisfied;
		}

		public long revenue() {
			return revenue;
		}

		public GroupMetrics toMetrics(UUID id, String name, String detail) {
			return new GroupMetrics(id, name, detail, transactions, revenue,
					transactions == 0 ? null : Math.round((double) revenue / transactions), ratings, fiveStars,
					percent(fiveStars, ratings), percent(satisfied, ratings),
					ratings == 0 ? null : Math.round(starSum * 100.0 / ratings) / 100.0,
					percent(ratings, transactions));
		}

	}

	// ------------------------------------------------------------------ Khoảng thời gian

	public record Period(LocalDate from, LocalDate to, Instant start, Instant end) {
	}

	/** Khoảng [from 00:00, to+1 00:00) giờ Việt Nam; mặc định 30 ngày gần nhất, tối đa 1 năm. */
	public static Period period(LocalDate requestedFrom, LocalDate requestedTo, Clock clock) {
		LocalDate to = requestedTo == null ? LocalDate.now(clock.withZone(ShiftMatcher.VIETNAM)) : requestedTo;
		LocalDate from = requestedFrom == null ? to.minusDays(DEFAULT_RANGE_DAYS - 1L) : requestedFrom;
		if (from.isAfter(to)) {
			throw ApiException.badRequest("INVALID_DATE_RANGE", "Ngày bắt đầu phải trước ngày kết thúc.");
		}
		if (ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
			throw ApiException.badRequest("INVALID_DATE_RANGE", "Khoảng thời gian không được vượt quá 1 năm.");
		}
		return new Period(from, to, from.atStartOfDay(ShiftMatcher.VIETNAM).toInstant(),
				to.plusDays(1).atStartOfDay(ShiftMatcher.VIETNAM).toInstant());
	}

	static Double percent(long part, long total) {
		return total == 0 ? null : Math.round(part * 1000.0 / total) / 10.0;
	}

}
