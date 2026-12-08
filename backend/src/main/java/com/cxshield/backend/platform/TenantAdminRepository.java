package com.cxshield.backend.platform;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * D6-10 / E36.1 — đọc và ghi dữ liệu thuê bao của mọi cơ sở.
 *
 * <p>
 * Nhân sự vận hành nền tảng không phải thành viên của từng cơ sở nên RLS sẽ chặn
 * nếu dùng token người dùng; vì vậy kho này dùng service role và chỉ được gọi sau
 * khi {@link com.cxshield.backend.support.PlatformAdminRepository} đã xác nhận quyền.
 */
@Repository
public class TenantAdminRepository {

	private static final ParameterizedTypeReference<List<BusinessRow>> BUSINESSES = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<SubscriptionRow>> SUBSCRIPTIONS = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<PlanRow>> PLANS = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<BranchRow>> BRANCHES = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<QrRow>> QR_CODES = new ParameterizedTypeReference<>() {
	};

	private static final String BUSINESS_COLUMNS = "id,brand_name,display_name,industry,phone,status,created_at";

	private static final String SUBSCRIPTION_COLUMNS = "id,business_id,plan_id,billing_cycle,status,start_date,end_date,"
			+ "auto_renew,trial_end_date,grace_until,created_at";

	private static final int MAX_BUSINESSES = 500;

	private final SupabaseAdminClient supabase;

	private final boolean smokeMode;

	private final Map<UUID, BusinessRow> businessStore = new LinkedHashMap<>();

	private final List<SubscriptionRow> subscriptionStore = new ArrayList<>();

	private final Map<UUID, PlanRow> planStore = new LinkedHashMap<>();

	private final Map<UUID, BranchRow> branchStore = new LinkedHashMap<>();

	private final Map<UUID, QrRow> qrStore = new LinkedHashMap<>();

	public TenantAdminRepository() {
		this(null, true);
	}

	@Autowired
	public TenantAdminRepository(SupabaseAdminClient supabase,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(supabase, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	TenantAdminRepository(SupabaseAdminClient supabase, boolean smokeMode) {
		this.supabase = supabase;
		this.smokeMode = smokeMode || supabase == null || !supabase.isEnabled();
	}

	public List<BusinessRow> findAllBusinesses() {
		if (smokeMode) {
			return List.copyOf(businessStore.values());
		}
		return supabase.select("businesses",
				Map.of("select", BUSINESS_COLUMNS, "order", "created_at.desc", "limit", String.valueOf(MAX_BUSINESSES)),
				BUSINESSES);
	}

	public Optional<BusinessRow> findBusiness(UUID businessId) {
		if (smokeMode) {
			return Optional.ofNullable(businessStore.get(businessId));
		}
		return supabase
			.select("businesses", Map.of("select", BUSINESS_COLUMNS, "id", "eq." + businessId), BUSINESSES)
			.stream()
			.findFirst();
	}

	/** Toàn bộ thuê bao, mới nhất trước; service giữ lại dòng mới nhất cho mỗi cơ sở. */
	public List<SubscriptionRow> findAllSubscriptions() {
		if (smokeMode) {
			return List.copyOf(subscriptionStore);
		}
		return supabase.select("subscriptions", Map.of("select", SUBSCRIPTION_COLUMNS, "order", "created_at.desc",
				"limit", "2000"), SUBSCRIPTIONS);
	}

	public Optional<SubscriptionRow> findLatestSubscription(UUID businessId) {
		if (smokeMode) {
			return subscriptionStore.stream()
				.filter(row -> businessId.equals(row.businessId()))
				.max((a, b) -> a.createdAt().compareTo(b.createdAt()));
		}
		return supabase
			.select("subscriptions", Map.of("select", SUBSCRIPTION_COLUMNS, "business_id", "eq." + businessId,
					"order", "created_at.desc", "limit", "1"), SUBSCRIPTIONS)
			.stream()
			.findFirst();
	}

	public List<PlanRow> findAllPlans() {
		if (smokeMode) {
			return List.copyOf(planStore.values());
		}
		return supabase.select("plans", Map.of("select",
				"id,name,max_branches,max_qr_codes,monthly_price,yearly_price,lifetime_price,is_active", "limit", "100"),
				PLANS);
	}

	public List<BranchRow> findAllBranches() {
		if (smokeMode) {
			return List.copyOf(branchStore.values());
		}
		return supabase.select("branches", Map.of("select", "id,business_id,status", "limit", "5000"), BRANCHES);
	}

	public List<QrRow> findAllQrCodes() {
		if (smokeMode) {
			return List.copyOf(qrStore.values());
		}
		return supabase.select("qr_codes", Map.of("select", "id,branch_id", "limit", "20000"), QR_CODES);
	}

	public void updateBusinessStatus(UUID businessId, String status, OffsetDateTime now) {
		if (smokeMode) {
			BusinessRow old = businessStore.get(businessId);
			if (old != null) {
				businessStore.put(businessId, new BusinessRow(old.id(), old.brandName(), old.displayName(),
						old.industry(), old.phone(), status, old.createdAt()));
			}
			return;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("status", status);
		body.put("updated_at", now.toString());
		supabase.update("businesses", Map.of("id", "eq." + businessId), body);
	}

	public void updateSubscription(UUID subscriptionId, Map<String, Object> values) {
		if (smokeMode) {
			for (int index = 0; index < subscriptionStore.size(); index++) {
				SubscriptionRow old = subscriptionStore.get(index);
				if (!old.id().equals(subscriptionId)) {
					continue;
				}
				subscriptionStore.set(index, new SubscriptionRow(old.id(), old.businessId(), old.planId(),
						old.billingCycle(), stringValue(values, "status", old.status()),
						dateValue(values, "start_date", old.startDate()), dateValue(values, "end_date", old.endDate()),
						old.autoRenew(), dateValue(values, "trial_end_date", old.trialEndDate()),
						dateValue(values, "grace_until", old.graceUntil()), old.createdAt()));
			}
			return;
		}
		supabase.update("subscriptions", Map.of("id", "eq." + subscriptionId), values);
	}

	/** Chỉ dùng cho test/smoke: nạp sẵn dữ liệu. */
	void seed(BusinessRow business, SubscriptionRow subscription, PlanRow plan, List<BranchRow> branches,
			List<QrRow> qrCodes) {
		businessStore.put(business.id(), business);
		if (subscription != null) {
			subscriptionStore.add(subscription);
		}
		if (plan != null) {
			planStore.put(plan.id(), plan);
		}
		for (BranchRow branch : branches) {
			branchStore.put(branch.id(), branch);
		}
		for (QrRow qr : qrCodes) {
			qrStore.put(qr.id(), qr);
		}
	}

	private static String stringValue(Map<String, Object> values, String key, String fallback) {
		Object value = values.get(key);
		return value == null ? fallback : value.toString();
	}

	private static LocalDate dateValue(Map<String, Object> values, String key, LocalDate fallback) {
		Object value = values.get(key);
		if (value == null) {
			return fallback;
		}
		if (value instanceof LocalDate date) {
			return date;
		}
		return LocalDate.parse(value.toString());
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BusinessRow(UUID id, @JsonAlias("brand_name") String brandName,
			@JsonAlias("display_name") String displayName, String industry, String phone, String status,
			@JsonAlias("created_at") OffsetDateTime createdAt) {

		public String label() {
			return displayName == null || displayName.isBlank() ? brandName : displayName;
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SubscriptionRow(UUID id, @JsonAlias("business_id") UUID businessId,
			@JsonAlias("plan_id") UUID planId, @JsonAlias("billing_cycle") String billingCycle, String status,
			@JsonAlias("start_date") LocalDate startDate, @JsonAlias("end_date") LocalDate endDate,
			@JsonAlias("auto_renew") Boolean autoRenew, @JsonAlias("trial_end_date") LocalDate trialEndDate,
			@JsonAlias("grace_until") LocalDate graceUntil, @JsonAlias("created_at") OffsetDateTime createdAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record PlanRow(UUID id, String name, @JsonAlias("max_branches") Integer maxBranches,
			@JsonAlias("max_qr_codes") Integer maxQrCodes, @JsonAlias("monthly_price") Long monthlyPrice,
			@JsonAlias("yearly_price") Long yearlyPrice, @JsonAlias("lifetime_price") Long lifetimePrice,
			@JsonAlias("is_active") Boolean isActive) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BranchRow(UUID id, @JsonAlias("business_id") UUID businessId, String status) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record QrRow(UUID id, @JsonAlias("branch_id") UUID branchId) {
	}
}
