package com.cxshield.backend.kpi;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.cxshield.backend.alert.AlertChannelType;
import com.cxshield.backend.alert.ChannelBroadcaster;
import com.cxshield.backend.alert.ChannelBroadcaster.Delivery;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.BranchAccessGuard;
import com.cxshield.backend.kpi.KpiRepository.ComplaintRow;
import com.cxshield.backend.kpi.KpiRepository.RatingRow;
import com.cxshield.backend.kpi.KpiRepository.SettingsRow;
import com.cxshield.backend.kpi.KpiRepository.StaffRow;
import com.cxshield.backend.kpi.KpiRepository.TransactionRow;
import com.cxshield.backend.shift.ShiftMatcher;
import com.cxshield.backend.shift.ShiftRepository;
import com.cxshield.backend.shift.ShiftRepository.ShiftRow;

/**
 * KPI theo ca / nhân viên / khu vực và bảng đua top (E11.2 · D5-05).
 * <p>
 * Ba thành phần, mỗi thành phần 0–100 điểm:
 * <ul>
 * <li><b>Xin đánh giá</b>: (lượt đánh giá / hoá đơn) so với mục tiêu, tối đa 100.</li>
 * <li><b>Hài lòng</b>: tỷ lệ lượt 4–5 sao.</li>
 * <li><b>Xử lý khiếu nại triệt để</b>: tỷ lệ khiếu nại đã giải quyết / đóng mà không bị mở lại, trừ điểm phạt cho
 * mỗi khiếu nại mở lại; không có khiếu nại = 100.</li>
 * </ul>
 * Điểm KPI = trung bình có trọng số các thành phần có dữ liệu. Nhóm dẫn đầu (điểm cao nhất, có dữ liệu) nhận quỹ thưởng.
 */
@Service
public class KpiService {

	public static final List<String> SCOPES = List.of("SHIFT", "STAFF", "AREA");
	public static final List<String> PERIODS = List.of("WEEK", "MONTH");
	public static final List<String> COMPONENTS = List.of("reviewRate", "satisfaction", "complaintResolution");

	static final String DENIED = "Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được thiết lập và công bố KPI.";
	static final Map<String, Integer> DEFAULT_WEIGHTS = Map.of("reviewRate", 40, "satisfaction", 30,
			"complaintResolution", 30);
	static final double DEFAULT_TARGET = 30.0;
	static final long DEFAULT_PENALTY = 10;

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private final BranchAccessGuard guard;
	private final KpiRepository repository;
	private final ShiftRepository shiftRepository;
	private final ChannelBroadcaster broadcaster;
	private final AuditLogService auditLogService;
	private final Clock clock;

	@Autowired
	public KpiService(BranchAccessGuard guard, KpiRepository repository, ShiftRepository shiftRepository,
			ChannelBroadcaster broadcaster, @Autowired(required = false) AuditLogService auditLogService) {
		this(guard, repository, shiftRepository, broadcaster, auditLogService, Clock.system(ShiftMatcher.VIETNAM));
	}

	KpiService(BranchAccessGuard guard, KpiRepository repository, ShiftRepository shiftRepository,
			ChannelBroadcaster broadcaster, AuditLogService auditLogService, Clock clock) {
		this.guard = guard;
		this.repository = repository;
		this.shiftRepository = shiftRepository;
		this.broadcaster = broadcaster;
		this.auditLogService = auditLogService;
		this.clock = clock;
	}

	// ------------------------------------------------------------------ DTO

	public record KpiSettings(String scope, Map<String, Integer> weights, double reviewRateTarget, long bonusFund,
			long reopenPenalty, boolean notifyZalo) {
	}

	public record KpiEntry(int rank, String id, String name, String detail, Double score, Double reviewRate,
			Double reviewScore, Double satisfactionRate, Double complaintScore, long transactions, long ratings,
			long complaints, long resolvedThorough, long reopened, long bonus) {
	}

	public record Leaderboard(String scope, String period, LocalDate from, LocalDate to, KpiSettings settings,
			List<KpiEntry> entries) {
	}

	public record AnnounceResult(Leaderboard leaderboard, String message, List<Delivery> deliveries) {
	}

	// ------------------------------------------------------------------ Cấu hình

	public KpiSettings getSettings(String token, UUID userId, UUID businessId, UUID branchId, String scope) {
		guard.requireMember(token, userId, businessId, branchId);
		return settings(branchId, parse(scope, SCOPES, "KPI_SCOPE_INVALID", "Phạm vi KPI"));
	}

	public KpiSettings saveSettings(String token, UUID userId, UUID businessId, UUID branchId, KpiSettings request) {
		guard.requireManager(token, userId, businessId, branchId, DENIED);
		if (request == null) {
			throw ApiException.badRequest("KPI_INVALID", "Thiếu cấu hình KPI.");
		}
		String scope = parse(request.scope(), SCOPES, "KPI_SCOPE_INVALID", "Phạm vi KPI");
		Map<String, Integer> weights = new LinkedHashMap<>();
		int sum = 0;
		for (String key : COMPONENTS) {
			Integer value = request.weights() == null ? null : request.weights().get(key);
			int w = value == null ? 0 : value;
			if (w < 0 || w > 100) {
				throw ApiException.badRequest("KPI_WEIGHT_INVALID", "Trọng số mỗi thành phần từ 0 đến 100.");
			}
			weights.put(key, w);
			sum += w;
		}
		if (sum == 0) {
			throw ApiException.badRequest("KPI_WEIGHT_INVALID", "Cần ít nhất một thành phần có trọng số lớn hơn 0.");
		}
		if (request.reviewRateTarget() <= 0 || request.reviewRateTarget() > 100) {
			throw ApiException.badRequest("KPI_TARGET_INVALID", "Mục tiêu tỷ lệ xin đánh giá phải từ 1 đến 100%.");
		}
		if (request.bonusFund() < 0 || request.reopenPenalty() < 0 || request.reopenPenalty() > 100) {
			throw ApiException.badRequest("KPI_VALUE_INVALID",
					"Quỹ thưởng không được âm; điểm phạt mở lại khiếu nại từ 0 đến 100.");
		}
		Map<String, Object> columns = new LinkedHashMap<>();
		columns.put("branch_id", branchId);
		columns.put("scope", scope);
		columns.put("weights", new LinkedHashMap<String, Object>(weights));
		columns.put("review_rate_target", request.reviewRateTarget());
		columns.put("bonus_fund", request.bonusFund());
		columns.put("reopen_penalty", request.reopenPenalty());
		columns.put("notify_zalo", request.notifyZalo());
		columns.put("updated_at", clock.instant());
		repository.saveSettings(columns);
		if (auditLogService != null) {
			try {
				auditLogService.recordForUser(token, businessId, userId, "KPI_SETTINGS_UPDATED", "KPI_SETTINGS",
						branchId + ":" + scope, branchId, null, columns, null);
			}
			catch (RuntimeException ignored) {
				// Nhật ký không chặn thao tác chính.
			}
		}
		return settings(branchId, scope);
	}

	KpiSettings settings(UUID branchId, String scope) {
		SettingsRow row = repository.findSettings(branchId, scope).orElse(null);
		if (row == null) {
			return new KpiSettings(scope, new LinkedHashMap<>(orderedDefaults()), DEFAULT_TARGET, 0, DEFAULT_PENALTY,
					false);
		}
		Map<String, Integer> weights = new LinkedHashMap<>();
		for (String key : COMPONENTS) {
			Object v = row.weights() == null ? null : row.weights().get(key);
			weights.put(key, v instanceof Number n ? n.intValue() : DEFAULT_WEIGHTS.get(key));
		}
		return new KpiSettings(scope, weights, row.reviewRateTarget() == null ? DEFAULT_TARGET : row.reviewRateTarget(),
				row.bonusFund() == null ? 0 : row.bonusFund(),
				row.reopenPenalty() == null ? DEFAULT_PENALTY : row.reopenPenalty(), row.notifyZalo());
	}

	private static Map<String, Integer> orderedDefaults() {
		Map<String, Integer> map = new LinkedHashMap<>();
		COMPONENTS.forEach(k -> map.put(k, DEFAULT_WEIGHTS.get(k)));
		return map;
	}

	// ------------------------------------------------------------------ Bảng đua

	public Leaderboard leaderboard(String token, UUID userId, UUID businessId, UUID branchId, String scope,
			String period, int offset) {
		guard.requireMember(token, userId, businessId, branchId);
		return compute(businessId, branchId, parse(scope, SCOPES, "KPI_SCOPE_INVALID", "Phạm vi KPI"),
				parse(period, PERIODS, "KPI_PERIOD_INVALID", "Kỳ"), offset);
	}

	/** Công bố bảng đua: lưu thông báo trong ứng dụng và (nếu bật) gửi qua kênh Zalo của chi nhánh. */
	public AnnounceResult announce(String token, UUID userId, UUID businessId, UUID branchId, String scope,
			String period, int offset) {
		guard.requireManager(token, userId, businessId, branchId, DENIED);
		Leaderboard board = compute(businessId, branchId, parse(scope, SCOPES, "KPI_SCOPE_INVALID", "Phạm vi KPI"),
				parse(period, PERIODS, "KPI_PERIOD_INVALID", "Kỳ"), offset);
		if (board.entries().isEmpty() || board.entries().get(0).score() == null) {
			throw ApiException.badRequest("KPI_NO_DATA", "Kỳ này chưa có dữ liệu để công bố bảng đua.");
		}
		String message = message(board);
		String subject = "Bảng đua KPI " + scopeLabel(board.scope()) + " " + DAY.format(board.from()) + " – "
				+ DAY.format(board.to());
		Set<AlertChannelType> types = board.settings().notifyZalo() ? Set.of(AlertChannelType.ZALO) : Set.of();
		List<Delivery> deliveries = board.settings().notifyZalo()
				? broadcaster.broadcast(branchId, types, "KPI_LEADERBOARD", subject, message, 1)
				: List.of();
		if (auditLogService != null) {
			try {
				auditLogService.recordForUser(token, businessId, userId, "KPI_LEADERBOARD_ANNOUNCED", "KPI_LEADERBOARD",
						branchId + ":" + board.scope() + ":" + board.from(), branchId, null,
						Map.of("leader", board.entries().get(0).name(), "bonus", board.entries().get(0).bonus()), null);
			}
			catch (RuntimeException ignored) {
				// Nhật ký không chặn thao tác chính.
			}
		}
		return new AnnounceResult(board, message, deliveries);
	}

	Leaderboard compute(UUID businessId, UUID branchId, String scope, String period, int offset) {
		if (offset > 0 || offset < -24) {
			throw ApiException.badRequest("KPI_PERIOD_INVALID", "Chỉ xem được kỳ hiện tại hoặc tối đa 24 kỳ trước.");
		}
		LocalDate today = LocalDate.now(clock.withZone(ShiftMatcher.VIETNAM));
		LocalDate from;
		LocalDate to;
		if ("WEEK".equals(period)) {
			from = today.with(DayOfWeek.MONDAY).plusWeeks(offset);
			to = from.plusDays(6);
		}
		else {
			from = today.withDayOfMonth(1).plusMonths(offset);
			to = from.plusMonths(1).minusDays(1);
		}
		Instant start = from.atStartOfDay(ShiftMatcher.VIETNAM).toInstant();
		Instant end = to.plusDays(1).atStartOfDay(ShiftMatcher.VIETNAM).toInstant();
		KpiSettings settings = settings(branchId, scope);

		List<ShiftRow> shifts = shiftRepository.findByBranch(branchId);
		Map<String, Group> groups = new LinkedHashMap<>();
		if ("SHIFT".equals(scope)) {
			for (ShiftRow s : shifts) {
				groups.put(s.id().toString(), new Group(s.id().toString(), s.name(), s.startTime() + "–" + s.endTime()));
			}
		}
		Map<UUID, StaffRow> staff = new HashMap<>();
		if ("STAFF".equals(scope)) {
			repository.findStaff(businessId).forEach(s -> staff.put(s.id(), s));
		}

		for (TransactionRow tx : repository.findTransactions(branchId, start, end)) {
			String key = switch (scope) {
				case "SHIFT" -> str(tx.shiftId() != null ? tx.shiftId() : ShiftMatcher.match(shifts, tx.paidAt()));
				case "STAFF" -> str(tx.cashierMembershipId());
				default -> area(tx.tableCode());
			};
			group(groups, key, scope, staff).transactions++;
		}
		for (RatingRow r : repository.findRatings(branchId, start, end)) {
			if (r.starRating() == null) {
				continue;
			}
			String key = switch (scope) {
				case "SHIFT" -> str(first(r.qrShiftId(), r.txShiftId(), ShiftMatcher.match(shifts, r.txPaidAt()),
						ShiftMatcher.match(shifts, r.startedAt())));
				case "STAFF" -> str(first(r.txCashierId(), r.qrMembershipId()));
				default -> area(r.areaCode());
			};
			Group g = group(groups, key, scope, staff);
			g.ratings++;
			if (r.starRating() >= 4) {
				g.satisfied++;
			}
		}
		for (ComplaintRow c : repository.findComplaints(branchId, start, end)) {
			String key = switch (scope) {
				case "SHIFT" -> str(first(c.qrShiftId(), c.txShiftId(), ShiftMatcher.match(shifts, c.txPaidAt()),
						ShiftMatcher.match(shifts, c.startedAt() != null ? c.startedAt() : c.submittedAt())));
				case "STAFF" -> str(c.handlerMembershipId());
				default -> area(c.areaCode());
			};
			Group g = group(groups, key, scope, staff);
			g.complaints++;
			boolean done = c.ticketStatus() != null
					&& ("resolved".equalsIgnoreCase(c.ticketStatus()) || "closed".equalsIgnoreCase(c.ticketStatus()));
			if (done) {
				g.resolved++;
			}
			if (c.reopened()) {
				g.reopened++;
			}
		}
		// Nhóm "chưa xác định" không tham gia xếp hạng.
		groups.remove(null);

		List<KpiEntry> scored = new ArrayList<>();
		for (Group g : groups.values()) {
			scored.add(score(g, settings));
		}
		scored.sort(Comparator.comparing(KpiEntry::score, Comparator.nullsLast(Comparator.reverseOrder()))
			.thenComparing(KpiEntry::ratings, Comparator.reverseOrder())
			.thenComparing(KpiEntry::name));
		List<KpiEntry> ranked = new ArrayList<>();
		for (int i = 0; i < scored.size(); i++) {
			KpiEntry e = scored.get(i);
			long bonus = i == 0 && e.score() != null && e.score() > 0 ? settings.bonusFund() : 0;
			ranked.add(new KpiEntry(i + 1, e.id(), e.name(), e.detail(), e.score(), e.reviewRate(), e.reviewScore(),
					e.satisfactionRate(), e.complaintScore(), e.transactions(), e.ratings(), e.complaints(),
					e.resolvedThorough(), e.reopened(), bonus));
		}
		return new Leaderboard(scope, period, from, to, settings, ranked);
	}

	static KpiEntry score(Group g, KpiSettings settings) {
		Double reviewRate = g.transactions == 0 ? null : round(g.ratings * 100.0 / g.transactions);
		Double reviewScore = reviewRate == null ? null : round(Math.min(100, reviewRate / settings.reviewRateTarget() * 100));
		Double satisfaction = g.ratings == 0 ? null : round(g.satisfied * 100.0 / g.ratings);
		long thorough = Math.max(0, g.resolved - g.reopened);
		Double complaint;
		if (g.complaints == 0) {
			complaint = g.transactions == 0 && g.ratings == 0 ? null : 100.0;
		}
		else {
			complaint = round(Math.max(0, thorough * 100.0 / g.complaints - g.reopened * settings.reopenPenalty()));
		}
		double weighted = 0;
		double weightSum = 0;
		Double[] values = { reviewScore, satisfaction, complaint };
		for (int i = 0; i < COMPONENTS.size(); i++) {
			int w = settings.weights().getOrDefault(COMPONENTS.get(i), 0);
			if (values[i] != null && w > 0) {
				weighted += values[i] * w;
				weightSum += w;
			}
		}
		Double score = weightSum == 0 ? null : round(weighted / weightSum);
		return new KpiEntry(0, g.id, g.name, g.detail, score, reviewRate, reviewScore, satisfaction, complaint,
				g.transactions, g.ratings, g.complaints, thorough, g.reopened, 0);
	}

	static String message(Leaderboard board) {
		StringBuilder text = new StringBuilder("🏆 Bảng đua KPI " + scopeLabel(board.scope()) + " ("
				+ DAY.format(board.from()) + " – " + DAY.format(board.to()) + ")\n");
		int shown = 0;
		for (KpiEntry e : board.entries()) {
			if (e.score() == null || shown >= 5) {
				break;
			}
			text.append(e.rank()).append(". ").append(e.name()).append(": ").append(format(e.score())).append(" điểm");
			if (e.bonus() > 0) {
				text.append(" — nhận quỹ thưởng ").append(String.format(Locale.ROOT, "%,d", e.bonus()).replace(',', '.'))
					.append(" ₫");
			}
			text.append('\n');
			shown++;
		}
		return text.toString().trim();
	}

	// ------------------------------------------------------------------ Tiện ích

	static final class Group {

		final String id;
		final String name;
		final String detail;
		long transactions;
		long ratings;
		long satisfied;
		long complaints;
		long resolved;
		long reopened;

		Group(String id, String name, String detail) {
			this.id = id;
			this.name = name;
			this.detail = detail;
		}

	}

	private static Group group(Map<String, Group> groups, String key, String scope, Map<UUID, StaffRow> staff) {
		return groups.computeIfAbsent(key, k -> {
			if (k == null) {
				return new Group(null, "Chưa xác định", null);
			}
			if ("STAFF".equals(scope)) {
				StaffRow s = staff.get(UUID.fromString(k));
				String name = s == null || s.fullName() == null || s.fullName().isBlank() ? "Nhân viên" : s.fullName();
				return new Group(k, name, s == null ? null : s.staffCode());
			}
			if ("AREA".equals(scope)) {
				return new Group(k, "Khu vực " + k, null);
			}
			// Ca đã bị xoá nhưng hoá đơn còn gắn: vẫn hiện để không mất số liệu.
			return new Group(k, "Ca đã xoá", null);
		});
	}

	/** Khu vực = phần chữ đứng trước số bàn, vd. "A12" → "A", "VIP-03" → "VIP"; toàn số thì giữ nguyên. */
	static String area(String code) {
		if (code == null || code.isBlank()) {
			return null;
		}
		String trimmed = code.trim().toUpperCase(Locale.ROOT);
		String prefix = trimmed.replaceAll("[-_ ]?\\d+$", "");
		return prefix.isEmpty() ? trimmed : prefix;
	}

	private static String str(UUID id) {
		return id == null ? null : id.toString();
	}

	@SafeVarargs
	private static <T> T first(T... values) {
		for (T v : values) {
			if (v != null) {
				return v;
			}
		}
		return null;
	}

	private static String parse(String value, List<String> allowed, String code, String label) {
		String v = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
		if (!allowed.contains(v)) {
			throw ApiException.badRequest(code, label + " không hợp lệ: " + value);
		}
		return v;
	}

	static String scopeLabel(String scope) {
		return switch (scope) {
			case "STAFF" -> "nhân viên";
			case "AREA" -> "khu vực";
			default -> "ca";
		};
	}

	private static String format(double value) {
		return (value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value)).replace('.', ',');
	}

	private static double round(double value) {
		return Math.round(value * 10) / 10.0;
	}

}
