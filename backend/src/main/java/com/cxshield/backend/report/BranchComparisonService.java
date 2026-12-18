package com.cxshield.backend.report;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.report.BranchComparisonRepository.ComplaintRow;
import com.cxshield.backend.report.BranchComparisonRepository.FunnelRow;
import com.cxshield.backend.report.dto.BranchComparisonDtos.BranchComparisonResponse;
import com.cxshield.backend.report.dto.BranchComparisonDtos.BranchMetrics;
import com.cxshield.backend.report.dto.BranchComparisonDtos.ComparisonTotals;

/**
 * So sánh hiệu quả phễu giữa các chi nhánh (E3.2 · D5-02): lượt quét, tỷ lệ hài lòng (4–5 sao / lượt đánh giá),
 * tỷ lệ chuyển sang kênh đánh giá, số khiếu nại và thời gian xử lý khiếu nại trung bình.
 * Xếp hạng theo tỷ lệ hài lòng; chi nhánh chưa có lượt đánh giá xếp cuối.
 */
@Service
public class BranchComparisonService {

	static final int DEFAULT_RANGE_DAYS = 30;
	static final int MAX_RANGE_DAYS = 366;

	private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

	private final AccountRepository accountRepository;
	private final BranchComparisonRepository repository;
	private final Clock clock;

	@Autowired
	public BranchComparisonService(AccountRepository accountRepository, BranchComparisonRepository repository) {
		this(accountRepository, repository, Clock.system(VIETNAM));
	}

	BranchComparisonService(AccountRepository accountRepository, BranchComparisonRepository repository, Clock clock) {
		this.accountRepository = accountRepository;
		this.repository = repository;
		this.clock = clock;
	}

	public BranchComparisonResponse compare(String token, UUID businessId, LocalDate requestedFrom,
			LocalDate requestedTo) {
		LocalDate to = requestedTo == null ? LocalDate.now(clock) : requestedTo;
		LocalDate from = requestedFrom == null ? to.minusDays(DEFAULT_RANGE_DAYS - 1L) : requestedFrom;
		if (from.isAfter(to)) {
			throw ApiException.badRequest("INVALID_DATE_RANGE", "Ngày bắt đầu phải trước ngày kết thúc.");
		}
		if (ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
			throw ApiException.badRequest("INVALID_DATE_RANGE", "Khoảng thời gian không được vượt quá 1 năm.");
		}
		List<BranchRow> branches = accountRepository.findBranches(token, businessId);
		if (branches.isEmpty()) {
			throw ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở hoặc bạn không có quyền truy cập.");
		}

		Map<UUID, FunnelRow> funnel = repository.findFunnel(token, businessId, from, to).stream()
			.collect(Collectors.toMap(FunnelRow::branchId, Function.identity(), (a, b) -> a));
		Map<UUID, ComplaintRow> complaints = repository.findComplaints(token, businessId, from, to).stream()
			.collect(Collectors.toMap(ComplaintRow::branchId, Function.identity(), (a, b) -> a));

		List<BranchMetrics> rows = new ArrayList<>();
		long scans = 0, rated = 0, satisfied = 0, redirects = 0, complaintCount = 0, resolved = 0;
		double resolveMinutesSum = 0;
		for (BranchRow branch : branches) {
			FunnelRow f = funnel.get(branch.id());
			ComplaintRow c = complaints.get(branch.id());
			long bScans = f == null ? 0 : f.scanCount();
			long bRated = f == null ? 0 : f.ratedCount();
			long bSatisfied = f == null ? 0 : f.satisfiedCount();
			long bRedirects = f == null ? 0 : f.redirectCount();
			long bComplaints = c == null ? 0 : c.complaintCount();
			long bResolved = c == null ? 0 : c.resolvedCount();
			Double bMinutes = c == null || c.avgResolveMinutes() == null ? null : round(c.avgResolveMinutes());
			rows.add(new BranchMetrics(branch.id(), branch.code(), branch.name(), bScans, bRated, bSatisfied,
					percent(bSatisfied, bRated), bRedirects, percent(bRedirects, bScans), bComplaints, bResolved,
					percent(bResolved, bComplaints), bMinutes, 0));
			scans += bScans;
			rated += bRated;
			satisfied += bSatisfied;
			redirects += bRedirects;
			complaintCount += bComplaints;
			resolved += bResolved;
			if (bMinutes != null) {
				resolveMinutesSum += c.avgResolveMinutes() * bResolved;
			}
		}

		List<BranchMetrics> ranked = rank(rows);
		ComparisonTotals totals = new ComparisonTotals(scans, rated, satisfied, percent(satisfied, rated), redirects,
				percent(redirects, scans), complaintCount, resolved, percent(resolved, complaintCount),
				resolved == 0 ? null : round(resolveMinutesSum / resolved));
		return new BranchComparisonResponse(from, to, totals, ranked);
	}

	/** Thứ hạng 1..n theo tỷ lệ hài lòng giảm dần, hoà thì nhiều lượt đánh giá hơn đứng trước. */
	static List<BranchMetrics> rank(List<BranchMetrics> rows) {
		List<BranchMetrics> sorted = rows.stream()
			.sorted(Comparator.comparing(BranchMetrics::satisfactionRate, Comparator.nullsLast(Comparator.reverseOrder()))
				.thenComparing(BranchMetrics::ratedCount, Comparator.reverseOrder())
				.thenComparing(BranchMetrics::scanCount, Comparator.reverseOrder())
				.thenComparing(row -> row.branchCode() == null ? "" : row.branchCode()))
			.toList();
		List<BranchMetrics> result = new ArrayList<>();
		for (int i = 0; i < sorted.size(); i++) {
			result.add(sorted.get(i).withRank(i + 1));
		}
		return result;
	}

	static Double percent(long part, long total) {
		return total == 0 ? null : round(part * 100.0 / total);
	}

	private static double round(double value) {
		return Math.round(value * 10) / 10.0;
	}

}
