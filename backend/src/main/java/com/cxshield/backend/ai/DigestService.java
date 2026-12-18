package com.cxshield.backend.ai;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.ai.AiGateway.AiException;
import com.cxshield.backend.ai.DigestRepository.BranchLine;
import com.cxshield.backend.ai.DigestRepository.ReportRow;
import com.cxshield.backend.ai.DigestRepository.SettingsRow;
import com.cxshield.backend.ai.DigestRepository.TopicLine;
import com.cxshield.backend.ai.DigestRepository.Totals;
import com.cxshield.backend.alert.AlertChannelType;
import com.cxshield.backend.alert.ChannelBroadcaster;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.BranchAccessGuard;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Bản tin AI định kỳ (E11.3 · D5-04): tổng hợp số liệu tuần / tháng vừa qua (lượt quét, hài lòng, chuyển kênh đánh
 * giá, khiếu nại, chi nhánh, chủ đề góp ý), nhờ Claude viết tóm tắt điều hành, lưu ai_reports (type DIGEST) rồi gửi
 * qua email (Chủ cơ sở + người nhận thêm) và kênh Telegram / Zalo của các chi nhánh.
 */
@Service
public class DigestService {

	public static final String TYPE = "DIGEST";
	public static final List<String> FREQUENCIES = List.of("WEEKLY", "MONTHLY");
	public static final List<String> CHANNELS = List.of("EMAIL", "TELEGRAM", "ZALO");
	public static final List<String> SECTIONS = List.of("OVERVIEW", "BRANCHES", "COMPLAINTS", "TOPICS",
			"RECOMMENDATIONS");
	static final String DENIED = "Chỉ Chủ cơ sở được cấu hình bản tin AI.";
	private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
	private static final ObjectMapper JSON = new ObjectMapper();
	private static final Logger log = LoggerFactory.getLogger(DigestService.class);

	private final BranchAccessGuard guard;
	private final DigestRepository repository;
	private final AiGateway ai;
	private final DigestMailer mailer;
	private final ChannelBroadcaster broadcaster;
	private final Clock clock;

	@Autowired
	public DigestService(BranchAccessGuard guard, DigestRepository repository, AiGateway ai, DigestMailer mailer,
			ChannelBroadcaster broadcaster) {
		this(guard, repository, ai, mailer, broadcaster, Clock.system(VIETNAM));
	}

	DigestService(BranchAccessGuard guard, DigestRepository repository, AiGateway ai, DigestMailer mailer,
			ChannelBroadcaster broadcaster, Clock clock) {
		this.guard = guard;
		this.repository = repository;
		this.ai = ai;
		this.mailer = mailer;
		this.broadcaster = broadcaster;
		this.clock = clock;
	}

	// ------------------------------------------------------------------ Schema AI

	public record DigestAnalysis(@JsonPropertyDescription("Một câu tiêu đề nêu điểm chính của kỳ") String headline,
			@JsonPropertyDescription("2–4 điểm tích cực, mỗi điểm một câu") List<String> highlights,
			@JsonPropertyDescription("1–3 rủi ro / điểm cần chú ý") List<String> risks,
			@JsonPropertyDescription("2–4 hành động cụ thể đề xuất cho tuần / tháng tới") List<String> actions) {
	}

	// ------------------------------------------------------------------ DTO

	public record DigestSettings(boolean enabled, String frequency, String sendDayTime, List<String> channels,
			List<String> sections, List<String> extraRecipients, String lastSentPeriod, String lastError,
			boolean aiConfigured, boolean emailConfigured) {
	}

	public record Delivery(String channel, String recipient, boolean sent, String error) {
	}

	public record Digest(UUID id, String period, String summary, String text, Map<String, Object> details,
			Instant sentAt, Instant createdAt) {
	}

	public record SendResult(Digest digest, List<Delivery> deliveries) {
	}

	record Period(String label, String title, LocalDate from, LocalDate to, Instant start, Instant end,
			Instant previousStart) {
	}

	// ------------------------------------------------------------------ Cấu hình

	public DigestSettings getSettings(String token, UUID userId, UUID businessId) {
		requireOwner(token, userId, businessId);
		return toSettings(repository.findSettings(businessId).orElse(null));
	}

	public DigestSettings saveSettings(String token, UUID userId, UUID businessId, DigestSettings request) {
		requireOwner(token, userId, businessId);
		if (request == null) {
			throw ApiException.badRequest("DIGEST_INVALID", "Thiếu cấu hình bản tin.");
		}
		String frequency = upper(request.frequency());
		if (!FREQUENCIES.contains(frequency)) {
			throw ApiException.badRequest("DIGEST_FREQUENCY_INVALID", "Tần suất phải là hằng tuần hoặc hằng tháng.");
		}
		String dayTime = normalizeDayTime(frequency, request.sendDayTime());
		List<String> channels = filter(request.channels(), CHANNELS, "kênh gửi");
		List<String> sections = filter(request.sections(), SECTIONS, "mục bản tin");
		if (request.enabled() && channels.isEmpty()) {
			throw ApiException.badRequest("DIGEST_CHANNEL_REQUIRED", "Chọn ít nhất một kênh gửi bản tin.");
		}
		List<String> emails = new ArrayList<>(new LinkedHashSet<>(request.extraRecipients() == null ? List.of()
				: request.extraRecipients().stream().map(String::trim).filter(e -> !e.isEmpty()).toList()));
		for (String email : emails) {
			if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
				throw ApiException.badRequest("DIGEST_EMAIL_INVALID", "Email không hợp lệ: " + email);
			}
		}
		if (emails.size() > 10) {
			throw ApiException.badRequest("DIGEST_EMAIL_LIMIT", "Tối đa 10 email nhận thêm.");
		}
		Map<String, Object> columns = new LinkedHashMap<>();
		columns.put("business_id", businessId);
		columns.put("is_enabled", request.enabled());
		columns.put("frequency", frequency);
		columns.put("send_day_time", dayTime);
		columns.put("channels", channels);
		columns.put("sections", sections.isEmpty() ? SECTIONS : sections);
		columns.put("extra_recipients", emails);
		columns.put("updated_at", clock.instant());
		repository.saveSettings(columns);
		return toSettings(repository.findSettings(businessId).orElse(null));
	}

	private DigestSettings toSettings(SettingsRow row) {
		if (row == null) {
			return new DigestSettings(false, "WEEKLY", "MON 08:00", List.of("EMAIL"), SECTIONS, List.of(), null, null,
					ai.configured(), mailer.configured());
		}
		return new DigestSettings(row.enabled(), row.frequency(), row.sendDayTime() == null
				? ("MONTHLY".equals(row.frequency()) ? "1 08:00" : "MON 08:00") : row.sendDayTime(),
				nz(row.channels()), row.sections() == null || row.sections().isEmpty() ? SECTIONS : row.sections(),
				nz(row.extraRecipients()), row.lastSentPeriod(), row.lastError(), ai.configured(), mailer.configured());
	}

	/** WEEKLY: "MON 08:00" (MON..SUN); MONTHLY: "1 08:00" (ngày 1–28). */
	static String normalizeDayTime(String frequency, String value) {
		String v = value == null || value.isBlank() ? ("WEEKLY".equals(frequency) ? "MON 08:00" : "1 08:00")
				: value.trim().toUpperCase(Locale.ROOT);
		String[] parts = v.split("\\s+");
		if (parts.length != 2) {
			throw ApiException.badRequest("DIGEST_TIME_INVALID", "Thời điểm gửi phải có dạng \"MON 08:00\" hoặc \"1 08:00\".");
		}
		LocalTime time;
		try {
			time = LocalTime.parse(parts[1].length() == 4 ? "0" + parts[1] : parts[1]);
		}
		catch (RuntimeException ex) {
			throw ApiException.badRequest("DIGEST_TIME_INVALID", "Giờ gửi phải có dạng HH:mm.");
		}
		String hm = String.format("%02d:%02d", time.getHour(), time.getMinute());
		if ("WEEKLY".equals(frequency)) {
			try {
				DayOfWeek day = parseDay(parts[0]);
				return day.name().substring(0, 3) + " " + hm;
			}
			catch (IllegalArgumentException ex) {
				throw ApiException.badRequest("DIGEST_TIME_INVALID", "Ngày trong tuần phải là MON … SUN.");
			}
		}
		int day;
		try {
			day = Integer.parseInt(parts[0]);
		}
		catch (NumberFormatException ex) {
			day = 0;
		}
		if (day < 1 || day > 28) {
			throw ApiException.badRequest("DIGEST_TIME_INVALID", "Ngày gửi hằng tháng từ 1 đến 28.");
		}
		return day + " " + hm;
	}

	private static DayOfWeek parseDay(String value) {
		for (DayOfWeek d : DayOfWeek.values()) {
			if (d.name().startsWith(value)) {
				return d;
			}
		}
		throw new IllegalArgumentException(value);
	}

	// ------------------------------------------------------------------ Tạo / gửi

	public List<Digest> list(String token, UUID userId, UUID businessId) {
		requireOwner(token, userId, businessId);
		return repository.findReports(businessId, TYPE, 20).stream().map(DigestService::toDigest).toList();
	}

	/** Tạo bản tin cho kỳ vừa kết thúc; {@code send} = gửi luôn theo cấu hình. */
	public SendResult generateNow(String token, UUID userId, UUID businessId, boolean send) {
		requireOwner(token, userId, businessId);
		SettingsRow settings = repository.findSettings(businessId).orElse(null);
		String frequency = settings == null ? "WEEKLY" : settings.frequency();
		Digest digest = call(() -> generate(businessId, previousPeriod(frequency, LocalDate.now(clock)),
				settings == null ? SECTIONS : settings.sections()));
		List<Delivery> deliveries = send ? deliver(businessId, settings, digest) : List.of();
		return new SendResult(digest, deliveries);
	}

	public SendResult send(String token, UUID userId, UUID businessId, UUID digestId) {
		requireOwner(token, userId, businessId);
		ReportRow row = repository.findReport(businessId, digestId)
			.filter(r -> TYPE.equals(r.type()))
			.orElseThrow(() -> ApiException.notFound("DIGEST_NOT_FOUND", "Không tìm thấy bản tin."));
		Digest digest = toDigest(row);
		SettingsRow settings = repository.findSettings(businessId).orElse(null);
		List<Delivery> deliveries = deliver(businessId, settings, digest);
		return new SendResult(toDigest(repository.findReport(businessId, digestId).orElse(row)), deliveries);
	}

	/** Bộ hẹn giờ gọi định kỳ: gửi bản tin cho cơ sở đến hạn và chưa gửi kỳ này. */
	public int runDue() {
		if (!repository.isEnabled() || !ai.configured()) {
			return 0;
		}
		int sent = 0;
		LocalDateTime now = LocalDateTime.now(clock);
		for (SettingsRow s : repository.findEnabledSettings()) {
			try {
				if (!isDue(s, now)) {
					continue;
				}
				Period period = previousPeriod(s.frequency(), now.toLocalDate());
				Digest digest = generate(s.businessId(), period, s.sections());
				List<Delivery> deliveries = deliver(s.businessId(), s, digest);
				boolean any = deliveries.stream().anyMatch(Delivery::sent);
				repository.markSent(s.businessId(), period.label(), any ? null : summarizeErrors(deliveries));
				sent++;
			}
			catch (RuntimeException ex) {
				log.warn("Không tạo / gửi được bản tin AI cho cơ sở {}: {}", s.businessId(), ex.getMessage());
				repository.markSent(s.businessId(), null, truncate(ex.getMessage()));
			}
		}
		return sent;
	}

	static boolean isDue(SettingsRow s, LocalDateTime now) {
		if (!s.enabled() || !FREQUENCIES.contains(s.frequency())) {
			return false;
		}
		String dayTime = normalizeDayTime(s.frequency(), s.sendDayTime());
		String[] parts = dayTime.split(" ");
		LocalTime time = LocalTime.parse(parts[1]);
		Period period = previousPeriod(s.frequency(), now.toLocalDate());
		if (period.label().equals(s.lastSentPeriod())) {
			return false;
		}
		LocalDate scheduledDay;
		if ("WEEKLY".equals(s.frequency())) {
			scheduledDay = now.toLocalDate().with(java.time.temporal.TemporalAdjusters.previousOrSame(parseDay(parts[0])));
			// Ngày hẹn phải nằm sau kỳ được tổng hợp (tức trong tuần hiện tại).
			if (scheduledDay.isBefore(period.to().plusDays(1))) {
				return false;
			}
		}
		else {
			scheduledDay = now.toLocalDate().withDayOfMonth(Integer.parseInt(parts[0]));
		}
		return !now.isBefore(scheduledDay.atTime(time));
	}

	static Period previousPeriod(String frequency, LocalDate today) {
		if ("MONTHLY".equals(frequency)) {
			YearMonth ym = YearMonth.from(today).minusMonths(1);
			LocalDate from = ym.atDay(1);
			LocalDate to = ym.atEndOfMonth();
			return new Period(ym.toString(), "Bản tin tháng " + ym.getMonthValue() + "/" + ym.getYear(), from, to,
					from.atStartOfDay(VIETNAM).toInstant(), to.plusDays(1).atStartOfDay(VIETNAM).toInstant(),
					ym.minusMonths(1).atDay(1).atStartOfDay(VIETNAM).toInstant());
		}
		LocalDate from = today.with(DayOfWeek.MONDAY).minusWeeks(1);
		LocalDate to = from.plusDays(6);
		String label = from.get(IsoFields.WEEK_BASED_YEAR) + "-W"
				+ String.format("%02d", from.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
		return new Period(label, "Bản tin tuần " + DAY.format(from) + " – " + DAY.format(to), from, to,
				from.atStartOfDay(VIETNAM).toInstant(), to.plusDays(1).atStartOfDay(VIETNAM).toInstant(),
				from.minusWeeks(1).atStartOfDay(VIETNAM).toInstant());
	}

	Digest generate(UUID businessId, Period period, List<String> sectionList) {
		Set<String> sections = new LinkedHashSet<>(sectionList == null || sectionList.isEmpty() ? SECTIONS : sectionList);
		String business = repository.businessName(businessId).orElse("Cơ sở");
		Totals now = repository.totals(businessId, period.start(), period.end());
		Totals before = repository.totals(businessId, period.previousStart(), period.start());
		List<BranchLine> branches = repository.branches(businessId, period.start(), period.end());
		List<TopicLine> topics = repository.topics(businessId, period.start(), period.end());
		String facts = facts(business, period, now, before, branches, topics);
		DigestAnalysis analysis = ai.structured(SYSTEM, facts, DigestAnalysis.class, 4000);
		String text = render(business, period, now, before, branches, topics, analysis, sections);
		Map<String, Object> details = new LinkedHashMap<>();
		details.put("title", period.title());
		details.put("from", period.from().toString());
		details.put("to", period.to().toString());
		details.put("text", text);
		details.put("analysis", JSON.convertValue(analysis, Map.class));
		details.put("totals", JSON.convertValue(now, Map.class));
		details.put("previousTotals", JSON.convertValue(before, Map.class));
		details.put("model", ai.model());
		Map<String, Object> columns = new LinkedHashMap<>();
		columns.put("business_id", businessId);
		columns.put("type", TYPE);
		columns.put("period", period.label());
		columns.put("summary", analysis.headline());
		columns.put("details", details);
		columns.put("confidence", now.rated() < 20 ? "LOW" : (now.rated() < 100 ? "MEDIUM" : "HIGH"));
		ReportRow row = repository.insertReport(columns)
			.orElseThrow(() -> ApiException.badRequest("DIGEST_NOT_SAVED", "Không lưu được bản tin."));
		return toDigest(row);
	}

	static final String SYSTEM = """
			Bạn là cố vấn trải nghiệm khách hàng cho chủ nhà hàng / quán cà phê tại Việt Nam.
			Dựa trên số liệu kỳ vừa qua (đã kèm số kỳ trước để so sánh), viết bản tóm tắt điều hành ngắn gọn bằng
			tiếng Việt: một câu tiêu đề, điểm tích cực, rủi ro và hành động cụ thể. Chỉ dùng số liệu được cung cấp,
			không bịa số. Số liệu ít thì nói rõ là chưa đủ để kết luận.
			""";

	static String facts(String business, Period period, Totals now, Totals before, List<BranchLine> branches,
			List<TopicLine> topics) {
		StringBuilder sb = new StringBuilder();
		sb.append("Cơ sở: ").append(business).append("\nKỳ: ").append(period.title()).append('\n');
		sb.append("Lượt quét QR: ").append(now.scans()).append(" (kỳ trước ").append(before.scans()).append(")\n");
		sb.append("Lượt đánh giá: ").append(now.rated()).append(", hài lòng 4–5 sao: ").append(rate(now.satisfied(), now.rated()))
			.append(" (kỳ trước ").append(rate(before.satisfied(), before.rated())).append(")\n");
		sb.append("Chuyển sang kênh đánh giá công khai: ").append(now.redirects()).append(" (kỳ trước ")
			.append(before.redirects()).append(")\n");
		sb.append("Khiếu nại (góp ý 1–3 sao): ").append(now.complaints()).append(", đã xử lý ").append(now.resolved())
			.append(" (kỳ trước ").append(before.complaints()).append(")\n");
		sb.append("Theo chi nhánh:\n");
		for (BranchLine b : branches) {
			sb.append("- ").append(b.name()).append(": ").append(b.scans()).append(" lượt quét, hài lòng ")
				.append(rate(b.satisfied(), b.rated())).append('\n');
		}
		if (!topics.isEmpty()) {
			sb.append("Chủ đề góp ý tiêu cực nhiều nhất:\n");
			for (TopicLine t : topics) {
				sb.append("- ").append(t.name()).append(": ").append(t.total()).append('\n');
			}
		}
		return sb.toString();
	}

	static String render(String business, Period period, Totals now, Totals before, List<BranchLine> branches,
			List<TopicLine> topics, DigestAnalysis a, Set<String> sections) {
		StringBuilder sb = new StringBuilder();
		sb.append("📊 ").append(period.title()).append(" – ").append(business).append("\n\n");
		sb.append(a.headline() == null ? "" : a.headline()).append("\n");
		if (sections.contains("OVERVIEW")) {
			sb.append("\nTỔNG QUAN\n");
			sb.append("• Lượt quét QR: ").append(now.scans()).append(delta(now.scans(), before.scans())).append('\n');
			sb.append("• Hài lòng 4–5 sao: ").append(rate(now.satisfied(), now.rated())).append(" trên ")
				.append(now.rated()).append(" lượt đánh giá\n");
			sb.append("• Chuyển sang kênh đánh giá: ").append(now.redirects()).append(delta(now.redirects(), before.redirects()))
				.append('\n');
		}
		if (sections.contains("BRANCHES") && !branches.isEmpty()) {
			sb.append("\nCHI NHÁNH\n");
			for (BranchLine b : branches) {
				sb.append("• ").append(b.name()).append(": ").append(b.scans()).append(" lượt quét, hài lòng ")
					.append(rate(b.satisfied(), b.rated())).append('\n');
			}
		}
		if (sections.contains("COMPLAINTS")) {
			sb.append("\nKHIẾU NẠI\n• ").append(now.complaints()).append(" khiếu nại")
				.append(delta(now.complaints(), before.complaints())).append(", đã xử lý ").append(now.resolved())
				.append('\n');
		}
		if (sections.contains("TOPICS") && !topics.isEmpty()) {
			sb.append("\nCHỦ ĐỀ GÓP Ý NỔI BẬT\n");
			topics.forEach(t -> sb.append("• ").append(t.name()).append(": ").append(t.total()).append('\n'));
		}
		if (sections.contains("RECOMMENDATIONS")) {
			appendList(sb, "ĐIỂM TÍCH CỰC", a.highlights());
			appendList(sb, "CẦN CHÚ Ý", a.risks());
			appendList(sb, "ĐỀ XUẤT", a.actions());
		}
		sb.append("\n— Bản tin tự động từ CX-SHIELD (AI tổng hợp, vui lòng đối chiếu số liệu trên hệ thống).");
		return sb.toString();
	}

	private static void appendList(StringBuilder sb, String title, List<String> items) {
		if (items == null || items.isEmpty()) {
			return;
		}
		sb.append('\n').append(title).append('\n');
		items.forEach(i -> sb.append("• ").append(i).append('\n'));
	}

	List<Delivery> deliver(UUID businessId, SettingsRow settings, Digest digest) {
		List<String> channels = settings == null ? List.of("EMAIL") : nz(settings.channels());
		if (channels.isEmpty()) {
			throw ApiException.badRequest("DIGEST_CHANNEL_REQUIRED", "Chưa chọn kênh gửi bản tin.");
		}
		String subject = String.valueOf(digest.details().getOrDefault("title", "Bản tin AI")) + " – CX-SHIELD";
		List<Delivery> result = new ArrayList<>();
		if (channels.contains("EMAIL")) {
			LinkedHashSet<String> emails = new LinkedHashSet<>(repository.ownerEmails(businessId));
			if (settings != null) {
				emails.addAll(nz(settings.extraRecipients()));
			}
			if (emails.isEmpty()) {
				result.add(new Delivery("EMAIL", "—", false, "Không có email người nhận."));
			}
			else {
				try {
					mailer.send(new ArrayList<>(emails), subject, digest.text());
					emails.forEach(e -> result.add(new Delivery("EMAIL", mask(e), true, null)));
				}
				catch (IllegalStateException ex) {
					result.add(new Delivery("EMAIL", emails.size() + " người nhận", false, ex.getMessage()));
				}
			}
		}
		Set<AlertChannelType> chat = new java.util.HashSet<>();
		if (channels.contains("TELEGRAM")) {
			chat.add(AlertChannelType.TELEGRAM);
		}
		if (channels.contains("ZALO")) {
			chat.add(AlertChannelType.ZALO);
		}
		if (!chat.isEmpty()) {
			boolean any = false;
			for (UUID branchId : repository.branchIds(businessId)) {
				for (ChannelBroadcaster.Delivery d : broadcaster.broadcast(branchId, chat, "AI_DIGEST", subject,
						digest.text(), 1)) {
					result.add(new Delivery(d.type().name(), d.recipient(), d.sent(), d.error()));
					any = true;
				}
			}
			if (!any) {
				result.add(new Delivery(String.join("/", chat.stream().map(Enum::name).sorted().toList()), "—", false,
						"Chưa có kênh Telegram / Zalo nào được bật ở màn Kênh cảnh báo."));
			}
		}
		if (result.stream().anyMatch(Delivery::sent)) {
			repository.markReportSent(digest.id(), clock.instant());
		}
		return result;
	}

	// ------------------------------------------------------------------ Tiện ích

	private void requireOwner(String token, UUID userId, UUID businessId) {
		String role = guard.requireMember(token, userId, businessId, null);
		if (!"OWNER".equals(role)) {
			throw ApiException.forbidden(DENIED);
		}
	}

	private <T> T call(java.util.function.Supplier<T> action) {
		try {
			return action.get();
		}
		catch (AiException ex) {
			throw new ApiException("AI_NOT_CONFIGURED".equals(ex.code()) ? HttpStatus.SERVICE_UNAVAILABLE
					: HttpStatus.BAD_GATEWAY, ex.code(), ex.getMessage());
		}
	}

	@SuppressWarnings("unchecked")
	private static Digest toDigest(ReportRow r) {
		Map<String, Object> details = r.details() == null ? Map.of() : r.details();
		Object text = details.get("text");
		return new Digest(r.id(), r.period(), r.summary(), text == null ? r.summary() : text.toString(), details,
				r.sentAt(), r.createdAt());
	}

	private static List<String> filter(List<String> values, List<String> allowed, String label) {
		List<String> result = new ArrayList<>();
		for (String v : values == null ? List.<String>of() : values) {
			String u = upper(v);
			if (!allowed.contains(u)) {
				throw ApiException.badRequest("DIGEST_VALUE_INVALID", "Giá trị " + label + " không hợp lệ: " + v);
			}
			if (!result.contains(u)) {
				result.add(u);
			}
		}
		return result;
	}

	static String rate(long part, long total) {
		if (total == 0) {
			return "—";
		}
		double v = Math.round(part * 1000.0 / total) / 10.0;
		return (v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v)).replace('.', ',') + "%";
	}

	static String delta(long now, long before) {
		if (before == 0) {
			return "";
		}
		long change = Math.round((now - before) * 100.0 / before);
		return " (" + (change >= 0 ? "▲" : "▼") + Math.abs(change) + "% so với kỳ trước)";
	}

	private static String summarizeErrors(List<Delivery> deliveries) {
		return truncate(String.join("; ", deliveries.stream().map(Delivery::error).filter(e -> e != null).distinct()
			.toList()));
	}

	private static String truncate(String value) {
		if (value == null) {
			return null;
		}
		return value.length() > 300 ? value.substring(0, 300) : value;
	}

	static String mask(String email) {
		int at = email.indexOf('@');
		return at <= 1 ? "***" + email.substring(Math.max(at, 0)) : email.charAt(0) + "***" + email.substring(at);
	}

	private static String upper(String value) {
		return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
	}

	private static List<String> nz(List<String> list) {
		return list == null ? List.of() : list;
	}

}
