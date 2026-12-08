package com.cxshield.backend.platform;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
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
import com.cxshield.backend.platform.TenantAdminRepository.BranchRow;
import com.cxshield.backend.platform.TenantAdminRepository.BusinessRow;
import com.cxshield.backend.platform.TenantAdminRepository.PlanRow;
import com.cxshield.backend.platform.TenantAdminRepository.QrRow;
import com.cxshield.backend.platform.TenantAdminRepository.SubscriptionRow;
import com.cxshield.backend.support.PlatformAdminRepository;

/**
 * D6-10 / E36.1 — quản trị cơ sở thuê bao: xem gói, ngày hết hạn, hạn mức
 * chi nhánh/mã QR và trạng thái dùng thử; gia hạn, tạm khoá hoặc mở lại.
 *
 * <p>
 * Mọi thao tác ghi đều để lại một dòng trong nhật ký thao tác (D5-14) để đội vận
 * hành truy lại được ai đã đổi trạng thái của cơ sở nào và vì lý do gì.
 */
@Service
public class TenantAdminService {

	private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

	private static final int MAX_EXTEND_DAYS = 3650;

	private static final int EXPIRING_SOON_DAYS = 7;

	private static final String SUSPENDED = "SUSPENDED";

	private static final String ACTIVE = "ACTIVE";

	private final PlatformAdminRepository adminRepository;

	private final TenantAdminRepository repository;

	private final AuditLogService auditLogService;

	private final Clock clock;

	@Autowired
	public TenantAdminService(PlatformAdminRepository adminRepository, TenantAdminRepository repository,
			AuditLogService auditLogService) {
		this(adminRepository, repository, auditLogService, Clock.systemUTC());
	}

	TenantAdminService(PlatformAdminRepository adminRepository, TenantAdminRepository repository,
			AuditLogService auditLogService, Clock clock) {
		this.adminRepository = adminRepository;
		this.repository = repository;
		this.auditLogService = auditLogService;
		this.clock = clock;
	}

	public List<TenantView> list(Jwt jwt, String state, String search) {
		requireAccess(jwt);
		List<TenantView> views = buildViews();
		String normalizedState = state == null ? "" : state.trim().toUpperCase(Locale.ROOT);
		String keyword = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
		return views.stream()
			.filter(view -> normalizedState.isEmpty() || "ALL".equals(normalizedState)
					|| normalizedState.equals(view.state()))
			.filter(view -> keyword.isEmpty() || view.name().toLowerCase(Locale.ROOT).contains(keyword)
					|| (view.industry() != null && view.industry().toLowerCase(Locale.ROOT).contains(keyword))
					|| (view.phone() != null && view.phone().contains(keyword)))
			.toList();
	}

	public TenantStats stats(Jwt jwt) {
		requireAccess(jwt);
		List<TenantView> views = buildViews();
		Map<String, Long> byState = new LinkedHashMap<>();
		for (String state : List.of("ACTIVE", "TRIAL", "EXPIRING_SOON", "EXPIRED", "SUSPENDED", "NO_PLAN")) {
			byState.put(state, views.stream().filter(view -> state.equals(view.state())).count());
		}
		return new TenantStats(views.size(), byState);
	}

	public TenantView extend(Jwt jwt, UUID businessId, Integer days, String note) {
		requireAccess(jwt);
		BusinessRow business = requireBusiness(businessId);
		SubscriptionRow subscription = requireSubscription(businessId);
		int extendDays = days == null ? 30 : days;
		if (extendDays < 1 || extendDays > MAX_EXTEND_DAYS) {
			throw ApiException.badRequest("INVALID_DAYS", "Số ngày gia hạn phải từ 1 đến " + MAX_EXTEND_DAYS + ".");
		}

		LocalDate today = LocalDate.now(clock.withZone(VIETNAM));
		LocalDate base = subscription.endDate() == null || subscription.endDate().isBefore(today)
				? today : subscription.endDate();
		LocalDate newEnd = base.plusDays(extendDays);

		Map<String, Object> values = new LinkedHashMap<>();
		values.put("end_date", newEnd.toString());
		values.put("status", "ACTIVE");
		values.put("updated_at", OffsetDateTime.now(clock).toString());
		repository.updateSubscription(subscription.id(), values);

		Map<String, Object> before = new LinkedHashMap<>();
		before.put("end_date", subscription.endDate() == null ? null : subscription.endDate().toString());
		before.put("status", subscription.status());
		Map<String, Object> after = new LinkedHashMap<>();
		after.put("end_date", newEnd.toString());
		after.put("status", "ACTIVE");
		auditLogService.record(business.id(), userId(jwt), "PLATFORM_ADMIN", "UPDATE", "SUBSCRIPTION",
				subscription.id().toString(), null, before, after, trimmed(note));

		return buildViews().stream()
			.filter(view -> view.businessId().equals(business.id()))
			.findFirst()
			.orElseThrow(() -> ApiException.notFound("TENANT_NOT_FOUND", "Không tìm thấy cơ sở."));
	}

	public TenantView suspend(Jwt jwt, UUID businessId, String reason) {
		requireAccess(jwt);
		BusinessRow business = requireBusiness(businessId);
		if (SUSPENDED.equalsIgnoreCase(business.status())) {
			throw ApiException.conflict("ALREADY_SUSPENDED", "Cơ sở này đã bị tạm khoá.");
		}
		repository.updateBusinessStatus(businessId, SUSPENDED, OffsetDateTime.now(clock));
		Map<String, Object> before = new LinkedHashMap<>();
		before.put("status", business.status());
		Map<String, Object> after = new LinkedHashMap<>();
		after.put("status", SUSPENDED);
		auditLogService.record(businessId, userId(jwt), "PLATFORM_ADMIN", "REVOKE", "BUSINESS", businessId.toString(),
				null, before, after, trimmed(reason));
		return buildViews().stream()
			.filter(view -> view.businessId().equals(businessId))
			.findFirst()
			.orElseThrow(() -> ApiException.notFound("TENANT_NOT_FOUND", "Không tìm thấy cơ sở."));
	}

	public TenantView reactivate(Jwt jwt, UUID businessId, String note) {
		requireAccess(jwt);
		BusinessRow business = requireBusiness(businessId);
		if (!SUSPENDED.equalsIgnoreCase(business.status())) {
			throw ApiException.conflict("NOT_SUSPENDED", "Cơ sở này đang không bị tạm khoá.");
		}
		repository.updateBusinessStatus(businessId, ACTIVE, OffsetDateTime.now(clock));
		Map<String, Object> before = new LinkedHashMap<>();
		before.put("status", business.status());
		Map<String, Object> after = new LinkedHashMap<>();
		after.put("status", ACTIVE);
		auditLogService.record(businessId, userId(jwt), "PLATFORM_ADMIN", "UPDATE", "BUSINESS", businessId.toString(),
				null, before, after, trimmed(note));
		return buildViews().stream()
			.filter(view -> view.businessId().equals(businessId))
			.findFirst()
			.orElseThrow(() -> ApiException.notFound("TENANT_NOT_FOUND", "Không tìm thấy cơ sở."));
	}

	public void requireAccess(Jwt jwt) {
		if (!adminRepository.isPlatformAdmin(jwt)) {
			throw new ApiException(HttpStatus.FORBIDDEN, "PLATFORM_ADMIN_REQUIRED",
					"Chỉ nhân sự vận hành nền tảng mới được quản trị cơ sở thuê bao.");
		}
	}

	/** Gom dữ liệu của bốn bảng thành một dòng cho mỗi cơ sở. */
	private List<TenantView> buildViews() {
		LocalDate today = LocalDate.now(clock.withZone(VIETNAM));
		Map<UUID, PlanRow> plans = new HashMap<>();
		repository.findAllPlans().forEach(plan -> plans.put(plan.id(), plan));

		Map<UUID, SubscriptionRow> latestSubscriptions = new HashMap<>();
		for (SubscriptionRow row : repository.findAllSubscriptions()) {
			latestSubscriptions.merge(row.businessId(), row,
					(current, candidate) -> newer(candidate, current) ? candidate : current);
		}

		Map<UUID, UUID> branchToBusiness = new HashMap<>();
		Map<UUID, Long> branchCounts = new HashMap<>();
		for (BranchRow branch : repository.findAllBranches()) {
			branchToBusiness.put(branch.id(), branch.businessId());
			branchCounts.merge(branch.businessId(), 1L, Long::sum);
		}
		Map<UUID, Long> qrCounts = new HashMap<>();
		for (QrRow qr : repository.findAllQrCodes()) {
			UUID businessId = branchToBusiness.get(qr.branchId());
			if (businessId != null) {
				qrCounts.merge(businessId, 1L, Long::sum);
			}
		}

		return repository.findAllBusinesses().stream().map(business -> {
			SubscriptionRow subscription = latestSubscriptions.get(business.id());
			PlanRow plan = subscription == null ? null : plans.get(subscription.planId());
			return toView(business, subscription, plan, branchCounts.getOrDefault(business.id(), 0L),
					qrCounts.getOrDefault(business.id(), 0L), today);
		}).toList();
	}

	private static boolean newer(SubscriptionRow candidate, SubscriptionRow current) {
		if (candidate.createdAt() == null) {
			return false;
		}
		return current.createdAt() == null || candidate.createdAt().isAfter(current.createdAt());
	}

	private static TenantView toView(BusinessRow business, SubscriptionRow subscription, PlanRow plan,
			long branchUsed, long qrUsed, LocalDate today) {
		boolean suspended = SUSPENDED.equalsIgnoreCase(business.status());
		Long daysRemaining = null;
		boolean expiringSoon = false;
		boolean overdue = false;
		boolean trial = false;
		Long trialDaysRemaining = null;

		if (subscription != null) {
			boolean lifetime = "LIFETIME".equalsIgnoreCase(subscription.billingCycle());
			if (!lifetime && subscription.endDate() != null) {
				daysRemaining = ChronoUnit.DAYS.between(today, subscription.endDate());
				expiringSoon = daysRemaining >= 0 && daysRemaining <= EXPIRING_SOON_DAYS;
				overdue = daysRemaining < 0 || "OVERDUE".equalsIgnoreCase(subscription.status());
			}
			if (subscription.trialEndDate() != null) {
				trialDaysRemaining = ChronoUnit.DAYS.between(today, subscription.trialEndDate());
				trial = trialDaysRemaining >= 0;
			}
		}

		String state;
		if (suspended) {
			state = SUSPENDED;
		}
		else if (subscription == null) {
			state = "NO_PLAN";
		}
		else if (trial) {
			state = "TRIAL";
		}
		else if (overdue) {
			state = "EXPIRED";
		}
		else if (expiringSoon) {
			state = "EXPIRING_SOON";
		}
		else {
			state = ACTIVE;
		}

		return new TenantView(business.id(), business.label(), business.industry(), business.phone(),
				business.status(), plan == null ? null : plan.name(),
				subscription == null ? null : subscription.billingCycle(),
				subscription == null ? null : subscription.status(),
				subscription == null ? null : subscription.startDate(),
				subscription == null ? null : subscription.endDate(), daysRemaining, trial,
				subscription == null ? null : subscription.trialEndDate(), trialDaysRemaining,
				plan == null ? null : plan.maxBranches(), branchUsed, plan == null ? null : plan.maxQrCodes(), qrUsed,
				expiringSoon, overdue, state);
	}

	private BusinessRow requireBusiness(UUID businessId) {
		if (businessId == null) {
			throw ApiException.badRequest("BUSINESS_REQUIRED", "Vui lòng chọn cơ sở.");
		}
		return repository.findBusiness(businessId)
			.orElseThrow(() -> ApiException.notFound("TENANT_NOT_FOUND", "Không tìm thấy cơ sở."));
	}

	private SubscriptionRow requireSubscription(UUID businessId) {
		return repository.findLatestSubscription(businessId)
			.orElseThrow(() -> ApiException.notFound("SUBSCRIPTION_NOT_FOUND",
					"Cơ sở này chưa có thuê bao để gia hạn."));
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	private static String trimmed(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	public record TenantView(UUID businessId, String name, String industry, String phone, String businessStatus,
			String planName, String billingCycle, String subscriptionStatus, LocalDate startDate, LocalDate endDate,
			Long daysRemaining, boolean trial, LocalDate trialEndDate, Long trialDaysRemaining, Integer branchLimit,
			long branchUsed, Integer qrLimit, long qrUsed, boolean expiringSoon, boolean overdue, String state) {
	}

	public record TenantStats(long total, Map<String, Long> byState) {
	}

	public record ExtendRequest(Integer days, String note) {
	}

	public record ReasonRequest(String reason) {
	}
}
