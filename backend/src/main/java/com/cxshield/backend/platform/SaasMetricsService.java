package com.cxshield.backend.platform;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.platform.SaasMetricsRepository.BusinessRow;
import com.cxshield.backend.platform.SaasMetricsRepository.ChannelRow;
import com.cxshield.backend.platform.SaasMetricsRepository.PaymentRow;
import com.cxshield.backend.platform.SaasMetricsRepository.PlanRow;
import com.cxshield.backend.platform.SaasMetricsRepository.SubscriptionRow;
import com.cxshield.backend.support.PlatformAdminRepository;

/**
 * D6-11 / E36.2 — bảng điều khiển doanh thu & tăng trưởng SaaS.
 *
 * <p>
 * Chỉ số được tính từ dữ liệu thật của E8.x ({@code subscriptions},
 * {@code payments}, {@code plans}, {@code businesses}), không lưu bảng tổng hợp
 * riêng có thể bị lệch. MRR quy đổi gói năm/quý về tháng; thanh toán chưa thanh
 * toán ({@code PENDING}) không được tính vào doanh thu. Kênh bán do N6 gán riêng vì N5
 * không có cột nào mang nghĩa này.
 * </p>
 */
@Service
public class SaasMetricsService {

	private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

	private static final String NO_PLAN = "CHUA_CO_GOI";

	private static final String DIRECT = "DIRECT";

	private static final List<String> CHANNELS = List.of(DIRECT, "ONLINE", "PARTNER");

	private static final Map<String, String> CHANNEL_LABELS = Map.of(
			DIRECT, "Trực tiếp",
			"ONLINE", "Online",
			"PARTNER", "Đối tác");

	private static final List<String> PAID_STATUSES = List.of("PAID", "SUCCESS", "COMPLETED");

	private static final List<String> CHURN_STATUSES = List.of("CANCELLED", "EXPIRED", "CHURNED");

	private final PlatformAdminRepository adminRepository;

	private final SaasMetricsRepository repository;

	private final AuditLogService auditLogService;

	private final Clock clock;

	@Autowired
	public SaasMetricsService(PlatformAdminRepository adminRepository, SaasMetricsRepository repository,
			AuditLogService auditLogService) {
		this(adminRepository, repository, auditLogService, Clock.systemUTC());
	}

	SaasMetricsService(PlatformAdminRepository adminRepository, SaasMetricsRepository repository,
			AuditLogService auditLogService, Clock clock) {
		this.adminRepository = adminRepository;
		this.repository = repository;
		this.auditLogService = auditLogService;
		this.clock = clock;
	}

	public SaasMetricsView dashboard(Jwt jwt, Integer months) {
		requireAccess(jwt, "xem chỉ số SaaS");
		return build(clamp(months));
	}

	public List<ChannelAssignmentView> channels(Jwt jwt) {
		requireAccess(jwt, "xem kênh bán");
		return buildChannels();
	}

	public ChannelAssignmentView assignChannel(Jwt jwt, UUID businessId, ChannelRequest request) {
		requireAccess(jwt, "gán kênh bán");
		BusinessRow business = repository.findBusiness(businessId)
			.orElseThrow(() -> ApiException.notFound("TENANT_NOT_FOUND", "Không tìm thấy cơ sở."));
		String channel = normalizeChannel(request == null ? null : request.channel());
		String note = request == null || request.note() == null ? null : request.note().trim();
		OffsetDateTime now = OffsetDateTime.now(clock);

		// SCRUM-626: phải đọc kênh cũ TRƯỚC khi ghi đè, nếu không before_data sẽ
		// trùng after_data (audit log mất hoàn toàn lịch sử thay đổi).
		Map<String, Object> before = new LinkedHashMap<>();
		before.put("channel", currentChannel(businessId));
		repository.upsertChannel(businessId, channel, note, now);

		Map<String, Object> after = new LinkedHashMap<>();
		after.put("channel", channel);
		auditLogService.record(businessId, userId(jwt), "PLATFORM_ADMIN", "UPDATE", "SALES_CHANNEL",
				businessId.toString(), null, before, after, note);

		return new ChannelAssignmentView(businessId, business.label(), channel, label(channel), note, now);
	}

	private SaasMetricsView build(int monthCount) {
		LocalDate today = LocalDate.now(clock.withZone(VIETNAM));
		LocalDate thisMonth = today.withDayOfMonth(1);
		List<LocalDate> monthStarts = new ArrayList<>();
		for (int offset = monthCount - 1; offset >= 0; offset--) {
			monthStarts.add(thisMonth.minusMonths(offset));
		}

		Map<UUID, String> planNames = new HashMap<>();
		for (PlanRow plan : repository.findPlans()) {
			planNames.put(plan.id(), plan.name() == null ? NO_PLAN : plan.name());
		}

		Map<UUID, String> channels = new HashMap<>();
		for (ChannelRow row : repository.findChannels()) {
			channels.put(row.businessId(), normalizeChannel(row.channel()));
		}

		Map<UUID, SubscriptionRow> latestSubscriptions = new HashMap<>();
		for (SubscriptionRow row : repository.findSubscriptions()) {
			latestSubscriptions.merge(row.businessId(), row,
					(current, candidate) -> newer(candidate, current) ? candidate : current);
		}

		List<BusinessRow> businesses = repository.findBusinesses()
			.stream()
			.filter(row -> row.deletedAt() == null)
			.toList();

		Map<MetricKey, Bucket> buckets = new LinkedHashMap<>();
		for (BusinessRow business : businesses) {
			SubscriptionRow subscription = latestSubscriptions.get(business.id());
			String plan = subscription == null || subscription.planId() == null
					? NO_PLAN : planNames.getOrDefault(subscription.planId(), NO_PLAN);
			String channel = channels.getOrDefault(business.id(), DIRECT);
			LocalDate churnDate = churnDate(business, subscription);

			for (LocalDate month : monthStarts) {
				LocalDate monthEnd = month.plusMonths(1);
				boolean createdBefore = business.createdAt() != null
						&& business.createdAt().toLocalDate().isBefore(monthEnd);
				boolean churnedBefore = churnDate != null && churnDate.isBefore(monthEnd);
				boolean activeAtEnd = createdBefore && !churnedBefore;
				boolean activeAtStart = createdBefore && (churnDate == null || !churnDate.isBefore(month));
				Bucket bucket = buckets.computeIfAbsent(new MetricKey(month, plan, channel), key -> new Bucket());

				if (activeAtEnd) {
					bucket.active++;
				}
				if (activeAtStart) {
					bucket.activeStart++;
				}
				if (business.createdAt() != null) {
					LocalDate created = business.createdAt().toLocalDate();
					if (!created.isBefore(month) && created.isBefore(monthEnd)) {
						bucket.newBusinesses++;
					}
				}
				if (churnDate != null && !churnDate.isBefore(month) && churnDate.isBefore(monthEnd)) {
					bucket.churned++;
				}
			}
		}

		Map<UUID, String> businessPlans = new HashMap<>();
		Map<UUID, BusinessRow> businessById = new HashMap<>();
		for (BusinessRow business : businesses) {
			businessById.put(business.id(), business);
			SubscriptionRow subscription = latestSubscriptions.get(business.id());
			businessPlans.put(business.id(), subscription == null || subscription.planId() == null
					? NO_PLAN : planNames.getOrDefault(subscription.planId(), NO_PLAN));
		}

		// SCRUM-495: MRR là doanh thu định kỳ quy đổi theo tháng của thuê bao còn
		// hiệu lực — không phải doanh thu ghi nhận trong tháng thanh toán. Khoản
		// năm/quý được trải đều từ tháng bookedAt trong số tháng mà cơ sở thực sự
		// active (không cộng vào tháng trước khi cơ sở tồn tại hoặc sau khi churn).
		for (PaymentRow payment : repository.findPayments()) {
			if (!isPaid(payment) || payment.bookedAt() == null || payment.amount() == null) {
				continue;
			}
			long divisor = monthsPerCycle(payment.billingCycle());
			if (divisor == 0) {
				continue; // LIFETIME không phải doanh thu định kỳ.
			}
			LocalDate bookedMonth = payment.bookedAt().toLocalDate().withDayOfMonth(1);
			long monthly = Math.round(payment.amount().doubleValue() / divisor);
			String plan = payment.planId() == null ? businessPlans.getOrDefault(payment.businessId(), NO_PLAN)
					: planNames.getOrDefault(payment.planId(), NO_PLAN);
			String channel = channels.getOrDefault(payment.businessId(), DIRECT);
			BusinessRow business = businessById.get(payment.businessId());
			SubscriptionRow subscription = latestSubscriptions.get(payment.businessId());
			for (int offset = 0; offset < divisor; offset++) {
				LocalDate month = bookedMonth.plusMonths(offset);
				if (!monthStarts.contains(month) || !activeInMonth(business, subscription, month)) {
					continue;
				}
				buckets.computeIfAbsent(new MetricKey(month, plan, channel), key -> new Bucket()).mrr += monthly;
			}
		}

		List<MetricRow> rows = new ArrayList<>();
		buckets.forEach((key, bucket) -> {
			if (bucket.isEmpty()) {
				return;
			}
			rows.add(new MetricRow(key.month(), key.plan(), key.channel(), label(key.channel()), bucket.mrr,
					bucket.newBusinesses, bucket.churned, rate(bucket.churned, bucket.activeStart),
					bucket.active == 0 ? 0 : bucket.mrr / bucket.active, bucket.active, bucket.activeStart));
		});
		rows.sort(Comparator.comparing(MetricRow::month).reversed()
			.thenComparing(MetricRow::plan)
			.thenComparing(MetricRow::channel));

		MetricRow summary = summarize(rows.stream()
			.filter(row -> row.month().equals(thisMonth))
			.toList(), thisMonth);
		Map<String, Long> byPlan = aggregate(rows, MetricRow::plan);
		Map<String, Long> byChannel = aggregate(rows, MetricRow::channel);
		Map<String, String> channelLabels = new LinkedHashMap<>();
		for (String channel : CHANNELS) {
			channelLabels.put(channel, label(channel));
		}
		return new SaasMetricsView(monthCount, summary, rows, byPlan, byChannel, channelLabels);
	}

	private List<ChannelAssignmentView> buildChannels() {
		Map<UUID, String> channels = new HashMap<>();
		for (ChannelRow row : repository.findChannels()) {
			channels.put(row.businessId(), normalizeChannel(row.channel()));
		}
		return repository.findBusinesses()
			.stream()
			.filter(row -> row.deletedAt() == null)
			.map(business -> {
				String channel = channels.getOrDefault(business.id(), DIRECT);
				return new ChannelAssignmentView(business.id(), business.label(), channel, label(channel), null, null);
			})
			.sorted(Comparator.comparing(ChannelAssignmentView::name, String.CASE_INSENSITIVE_ORDER))
			.toList();
	}

	private String currentChannel(UUID businessId) {
		return repository.findChannels()
			.stream()
			.filter(row -> businessId.equals(row.businessId()))
			.map(row -> normalizeChannel(row.channel()))
			.findFirst()
			.orElse(DIRECT);
	}

	private static MetricRow summarize(List<MetricRow> monthRows, LocalDate month) {
		long mrr = 0;
		int newBusinesses = 0;
		int churned = 0;
		long active = 0;
		long activeStart = 0;
		for (MetricRow row : monthRows) {
			mrr += row.mrr();
			newBusinesses += row.newBusinesses();
			churned += row.churned();
			active += row.activeBusinesses();
			activeStart += row.activeStartBusinesses();
		}
		// SCRUM-495: cùng công thức churned / activeStart của từng dòng chi tiết.
		return new MetricRow(month, "TOAN_HE", DIRECT, "Tổng hợp", mrr, newBusinesses, churned,
				rate(churned, activeStart), active == 0 ? 0 : mrr / active, active, activeStart);
	}

	private static Map<String, Long> aggregate(List<MetricRow> rows, java.util.function.Function<MetricRow, String> key) {
		Map<String, Long> result = new LinkedHashMap<>();
		for (MetricRow row : rows) {
			result.merge(key.apply(row), row.mrr(), Long::sum);
		}
		return result;
	}

	private static double rate(long part, long whole) {
		return whole == 0 ? 0 : Math.round(10000.0 * part / whole) / 100.0;
	}

	private static boolean activeInMonth(BusinessRow business, SubscriptionRow subscription, LocalDate month) {
		if (business == null) {
			return false;
		}
		if (business.createdAt() != null
				&& !business.createdAt().toLocalDate().isBefore(month.plusMonths(1))) {
			return false;
		}
		LocalDate churn = churnDate(business, subscription);
		return churn == null || !churn.isBefore(month.plusMonths(1));
	}

	private static boolean isPaid(PaymentRow payment) {
		return payment.paidAt() != null
				|| (payment.status() != null && PAID_STATUSES.contains(payment.status().toUpperCase(Locale.ROOT)));
	}

	private static long monthsPerCycle(String billingCycle) {
		if (billingCycle == null) {
			return 1;
		}
		return switch (billingCycle.toUpperCase(Locale.ROOT)) {
			case "MONTHLY" -> 1;
			case "QUARTERLY" -> 3;
			case "YEARLY" -> 12;
			default -> 0;
		};
	}

	private static LocalDate churnDate(BusinessRow business, SubscriptionRow subscription) {
		LocalDate fromSubscription = subscription != null && subscription.endDate() != null
				&& subscription.status() != null && CHURN_STATUSES.contains(subscription.status().toUpperCase(Locale.ROOT))
						? subscription.endDate() : null;
		LocalDate fromBusiness = business.status() != null && "SUSPENDED".equalsIgnoreCase(business.status())
				&& business.updatedAt() != null ? business.updatedAt().toLocalDate() : null;
		if (fromSubscription == null) {
			return fromBusiness;
		}
		return fromBusiness == null || fromSubscription.isBefore(fromBusiness) ? fromSubscription : fromBusiness;
	}

	private static boolean newer(SubscriptionRow current, SubscriptionRow candidate) {
		if (candidate.createdAt() == null) {
			return false;
		}
		return current.createdAt() == null || candidate.createdAt().isAfter(current.createdAt());
	}

	private static int clamp(Integer months) {
		if (months == null) {
			return 6;
		}
		return Math.max(3, Math.min(months, 12));
	}

	private static String normalizeChannel(String value) {
		if (value == null || value.isBlank()) {
			return DIRECT;
		}
		String normalized = value.trim().toUpperCase(Locale.ROOT);
		if (!CHANNELS.contains(normalized)) {
			throw ApiException.badRequest("INVALID_CHANNEL", "Kênh bán phải là DIRECT, ONLINE hoặc PARTNER.");
		}
		return normalized;
	}

	private static String label(String channel) {
		return CHANNEL_LABELS.getOrDefault(channel, channel);
	}

	private void requireAccess(Jwt jwt, String action) {
		if (!adminRepository.isPlatformAdmin(jwt)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "PLATFORM_ADMIN_REQUIRED",
					"Chỉ nhân sự vận hành nền tảng mới được " + action + ".");
		}
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	private record MetricKey(LocalDate month, String plan, String channel) {
	}

	private static final class Bucket {
		private long mrr;
		private int newBusinesses;
		private int churned;
		private int active;
		private int activeStart;

		private boolean isEmpty() {
			return mrr == 0 && newBusinesses == 0 && churned == 0 && active == 0;
		}
	}

	public record SaasMetricsView(int months, MetricRow summary, List<MetricRow> rows, Map<String, Long> byPlan,
			Map<String, Long> byChannel, Map<String, String> channelLabels) {
	}

	public record MetricRow(LocalDate month, String plan, String channel, String channelLabel, long mrr,
			int newBusinesses, int churned, double churnRate, long arpu, long activeBusinesses,
			long activeStartBusinesses) {
	}

	public record ChannelAssignmentView(UUID businessId, String name, String channel, String channelLabel, String note,
			OffsetDateTime updatedAt) {
	}

	public record ChannelRequest(String channel, String note) {
	}
}
