package com.cxshield.backend.nps;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.nps.NpsDtos.BranchNpsComparisonDto;
import com.cxshield.backend.nps.NpsDtos.NpsAnalyticsResponse;
import com.cxshield.backend.nps.NpsDtos.NpsResponseItemDto;
import com.cxshield.backend.nps.NpsDtos.NpsSettingsDto;
import com.cxshield.backend.nps.NpsDtos.PeriodTrendPointDto;
import com.cxshield.backend.nps.NpsDtos.SubmitNpsRequest;
import com.cxshield.backend.nps.NpsDtos.SubmitNpsResponse;
import com.cxshield.backend.nps.NpsDtos.UpdateNpsSettingsRequest;
import com.cxshield.backend.nps.NpsRepository.ResponseRow;
import com.cxshield.backend.nps.NpsRepository.SettingsRow;

/**
 * SCRUM-489 (E34.2 / D6-08 & M6-01): Nghiệp vụ phân nhóm Promoter / Passive / Detractor,
 * tính chỉ số NPS theo chi nhánh & theo kỳ song song điểm sao CSAT.
 */
@Service
public class NpsService {

	private static final Set<String> MANAGER_ROLES = Set.of("OWNER", "BRANCH_MANAGER");
	private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
	private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("dd/MM").withZone(VN_ZONE);

	private final AccountRepository accountRepository;
	private final NpsRepository repository;

	public NpsService(AccountRepository accountRepository, NpsRepository repository) {
		this.accountRepository = accountRepository;
		this.repository = repository;
	}

	public static String classifySegment(int npsScore) {
		if (npsScore >= 9) {
			return NpsDtos.SEGMENT_PROMOTER;
		}
		if (npsScore >= 7) {
			return NpsDtos.SEGMENT_PASSIVE;
		}
		return NpsDtos.SEGMENT_DETRACTOR;
	}

	public static int computeNpsScore(int promoters, int detractors, int total) {
		if (total <= 0) {
			return 0;
		}
		return (int) Math.round(((promoters - detractors) * 100.0) / total);
	}

	public NpsAnalyticsResponse getAnalytics(String token, UUID userId, UUID businessId, Integer periodDays,
			UUID branchId) {
		MembershipRow membership = requireMembership(token, userId, businessId);
		int safeDays = normalizePeriodDays(periodDays);
		SettingsRow settings = repository.findSettings(businessId);

		Instant now = Instant.now();
		Instant currentStart = now.minus(safeDays, ChronoUnit.DAYS);
		Instant previousStart = now.minus((long) safeDays * 2, ChronoUnit.DAYS);

		List<ResponseRow> allTwoPeriods = repository.findResponsesSince(businessId, previousStart);

		List<ResponseRow> currentAllBranches = allTwoPeriods.stream()
				.filter(r -> !r.submittedAt().isBefore(currentStart))
				.toList();
		List<ResponseRow> currentFiltered = branchId == null
				? currentAllBranches
				: currentAllBranches.stream().filter(r -> branchId.equals(r.branchId())).toList();

		List<ResponseRow> previousFiltered = allTwoPeriods.stream()
				.filter(r -> r.submittedAt().isBefore(currentStart))
				.filter(r -> branchId == null || branchId.equals(r.branchId()))
				.toList();

		Stats cur = summarize(currentFiltered);
		Integer prevNps = previousFiltered.isEmpty() ? null : summarize(previousFiltered).npsScore();
		Integer deltaNps = prevNps == null ? null : (cur.npsScore() - prevNps);

		// So sánh NPS giữa các chi nhánh trong kỳ hiện tại
		Map<String, List<ResponseRow>> byBranch = new LinkedHashMap<>();
		for (ResponseRow r : currentAllBranches) {
			String key = r.branchId() != null ? r.branchId().toString() : "DEFAULT";
			byBranch.computeIfAbsent(key, k -> new ArrayList<>()).add(r);
		}
		List<BranchNpsComparisonDto> branches = byBranch.values().stream()
				.map(rows -> {
					ResponseRow sample = rows.getFirst();
					Stats st = summarize(rows);
					String bName = sample.branchName() != null && !sample.branchName().isBlank()
							? sample.branchName()
							: "Chi nhánh chính";
					return new BranchNpsComparisonDto(
							sample.branchId(),
							bName,
							st.npsScore(),
							st.avgCsat(),
							st.total(),
							st.promoters(),
							st.passives(),
							st.detractors());
				})
				.sorted(Comparator.comparingInt(BranchNpsComparisonDto::npsScore).reversed())
				.toList();

		List<PeriodTrendPointDto> trend = buildTrend(currentFiltered, currentStart, now, safeDays);
		List<NpsResponseItemDto> recent = currentFiltered.stream()
				.limit(15)
				.map(r -> new NpsResponseItemDto(
						r.id(),
						r.branchId(),
						r.branchName(),
						r.customerName(),
						r.npsScore(),
						r.csatRating(),
						r.segment(),
						r.commentText(),
						r.submittedAt()))
				.toList();

		return new NpsAnalyticsResponse(
				settings.npsEnabled(),
				settings.questionPrompt(),
				safeDays,
				cur.npsScore(),
				prevNps,
				deltaNps,
				cur.avgCsat(),
				cur.total(),
				cur.promoters(),
				cur.passives(),
				cur.detractors(),
				cur.promoterPct(),
				cur.passivePct(),
				cur.detractorPct(),
				branches,
				trend,
				recent,
				canManage(membership));
	}

	public NpsSettingsDto updateSettings(String token, UUID userId, UUID businessId,
			UpdateNpsSettingsRequest request) {
		requireManager(token, userId, businessId);
		if (request == null) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "VALIDATION_ERROR",
					"Thiếu thông tin cấu hình NPS.");
		}
		SettingsRow current = repository.findSettings(businessId);
		boolean enabled = request.npsEnabled() != null ? request.npsEnabled() : current.npsEnabled();
		String prompt = request.questionPrompt() != null && !request.questionPrompt().isBlank()
				? request.questionPrompt().trim()
				: current.questionPrompt();
		if (prompt.length() < 10 || prompt.length() > 300) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_PROMPT",
					"Nội dung câu hỏi NPS phải từ 10 đến 300 ký tự.");
		}
		SettingsRow saved = repository.upsertSettings(businessId, enabled, prompt, userId);
		return new NpsSettingsDto(saved.businessId(), saved.npsEnabled(), saved.questionPrompt(), saved.updatedAt());
	}

	public NpsSettingsDto getPublicConfig(UUID businessId) {
		SettingsRow s = repository.findSettings(businessId);
		return new NpsSettingsDto(businessId, s.npsEnabled(), s.questionPrompt(), s.updatedAt());
	}

	public SubmitNpsResponse submitPublicResponse(UUID businessId, SubmitNpsRequest request) {
		if (businessId == null) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "BUSINESS_ID_REQUIRED", "Thiếu mã doanh nghiệp.");
		}
		SettingsRow settings = repository.findSettings(businessId);
		if (!settings.npsEnabled()) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "NPS_DISABLED",
					"Khảo sát NPS hiện đang tạm tắt cho cơ sở này.");
		}
		if (request == null || request.npsScore() == null || request.npsScore() < 0 || request.npsScore() > 10) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_NPS_SCORE",
					"Điểm NPS bắt buộc nằm trong khoảng từ 0 đến 10.");
		}
		if (request.csatRating() != null && (request.csatRating() < 1 || request.csatRating() > 5)) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_CSAT_RATING",
					"Điểm sao CSAT phải nằm trong khoảng từ 1 đến 5 sao.");
		}

		String segment = classifySegment(request.npsScore());
		ResponseRow saved = repository.insertResponse(new ResponseRow(
				null,
				businessId,
				request.branchId(),
				trimToNull(request.branchName()),
				trimToNull(request.customerName()),
				trimToNull(request.customerPhone()),
				request.npsScore(),
				request.csatRating(),
				segment,
				trimToNull(request.commentText()),
				Instant.now()));

		return new SubmitNpsResponse(
				saved.id(),
				saved.npsScore(),
				saved.csatRating(),
				saved.segment(),
				saved.submittedAt());
	}

	private static List<PeriodTrendPointDto> buildTrend(List<ResponseRow> rows, Instant start, Instant end,
			int periodDays) {
		int buckets = 4;
		long stepSeconds = Math.max(1, ChronoUnit.SECONDS.between(start, end) / buckets);
		List<PeriodTrendPointDto> points = new ArrayList<>();
		for (int i = 0; i < buckets; i++) {
			Instant bStart = start.plusSeconds(stepSeconds * i);
			Instant bEnd = (i == buckets - 1) ? end.plusSeconds(1) : start.plusSeconds(stepSeconds * (i + 1));
			List<ResponseRow> slice = rows.stream()
					.filter(r -> !r.submittedAt().isBefore(bStart) && r.submittedAt().isBefore(bEnd))
					.toList();
			Stats st = summarize(slice);
			String label = DAY_FMT.format(bStart) + "–" + DAY_FMT.format(bEnd.minusSeconds(1));
			points.add(new PeriodTrendPointDto(label, st.npsScore(), st.avgCsat(), st.total()));
		}
		return points;
	}

	private static Stats summarize(List<ResponseRow> rows) {
		int total = rows.size();
		if (total == 0) {
			return new Stats(0, 0, 0, 0, 0, 0.0, 0.0, 0.0, 0.0);
		}
		int promoters = 0;
		int passives = 0;
		int detractors = 0;
		int csatSum = 0;
		int csatCount = 0;
		for (ResponseRow r : rows) {
			String seg = r.segment() != null ? r.segment() : classifySegment(r.npsScore());
			switch (seg) {
				case NpsDtos.SEGMENT_PROMOTER -> promoters++;
				case NpsDtos.SEGMENT_PASSIVE -> passives++;
				default -> detractors++;
			}
			if (r.csatRating() != null) {
				csatSum += r.csatRating();
				csatCount++;
			}
		}
		int nps = computeNpsScore(promoters, detractors, total);
		double avgCsat = csatCount == 0 ? 0.0 : round1((csatSum * 1.0) / csatCount);
		return new Stats(
				nps,
				total,
				promoters,
				passives,
				detractors,
				round1((promoters * 100.0) / total),
				round1((passives * 100.0) / total),
				round1((detractors * 100.0) / total),
				avgCsat);
	}

	private static double round1(double v) {
		return Math.round(v * 10.0) / 10.0;
	}

	private static int normalizePeriodDays(Integer periodDays) {
		if (periodDays == null || periodDays <= 0) {
			return 30;
		}
		return Math.min(periodDays, 365);
	}

	private MembershipRow requireMembership(String token, UUID userId, UUID businessId) {
		if (businessId == null) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "BUSINESS_ID_REQUIRED", "Thiếu mã doanh nghiệp.");
		}
		return accountRepository.findActiveMemberships(token, userId).stream()
				.filter(m -> businessId.equals(m.businessId()))
				.findFirst()
				.orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
						"Bạn không có quyền truy cập doanh nghiệp này."));
	}

	private MembershipRow requireManager(String token, UUID userId, UUID businessId) {
		MembershipRow m = requireMembership(token, userId, businessId);
		if (!canManage(m)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
					"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh mới được bật/tắt cấu hình NPS.");
		}
		return m;
	}

	private static boolean canManage(MembershipRow membership) {
		String role = membership.roleName();
		return role != null && MANAGER_ROLES.contains(role.toUpperCase(Locale.ROOT));
	}

	private static String trimToNull(String s) {
		if (s == null) {
			return null;
		}
		String t = s.trim();
		return t.isEmpty() ? null : t;
	}

	private record Stats(
			int npsScore,
			int total,
			int promoters,
			int passives,
			int detractors,
			double promoterPct,
			double passivePct,
			double detractorPct,
			double avgCsat) {
	}
}
