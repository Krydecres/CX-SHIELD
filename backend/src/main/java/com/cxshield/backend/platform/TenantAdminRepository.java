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
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.Db;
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

	private static final String BUSINESS_SELECT = "select id, brand_name, display_name, industry, phone, status, created_at "
			+ "from businesses";

	private static final String SUBSCRIPTION_SELECT = "select id, business_id, plan_id, billing_cycle, status, start_date, "
			+ "end_date, auto_renew, trial_end_date, grace_until, created_at from subscriptions";

	private static final int MAX_BUSINESSES = 500;

	private final Db db;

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
	public TenantAdminRepository(Db db,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	TenantAdminRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public List<BusinessRow> findAllBusinesses() {
		if (smokeMode) {
			return List.copyOf(businessStore.values());
		}
		return db.list(db.service(), BusinessRow.class, BUSINESS_SELECT + " order by created_at desc limit ?",
				MAX_BUSINESSES);
	}

	public Optional<BusinessRow> findBusiness(UUID businessId) {
		if (smokeMode) {
			return Optional.ofNullable(businessStore.get(businessId));
		}
		return db.one(db.service(), BusinessRow.class, BUSINESS_SELECT + " where id = ?", businessId);
	}

	/** Toàn bộ thuê bao, mới nhất trước; service giữ lại dòng mới nhất cho mỗi cơ sở. */
	public List<SubscriptionRow> findAllSubscriptions() {
		if (smokeMode) {
			return List.copyOf(subscriptionStore);
		}
		return db.list(db.service(), SubscriptionRow.class, SUBSCRIPTION_SELECT + " order by created_at desc limit 2000");
	}

	public Optional<SubscriptionRow> findLatestSubscription(UUID businessId) {
		if (smokeMode) {
			return subscriptionStore.stream()
				.filter(row -> businessId.equals(row.businessId()))
				.max((a, b) -> a.createdAt().compareTo(b.createdAt()));
		}
		return db.one(db.service(), SubscriptionRow.class,
				SUBSCRIPTION_SELECT + " where business_id = ? order by created_at desc limit 1", businessId);
	}

	public List<PlanRow> findAllPlans() {
		if (smokeMode) {
			return List.copyOf(planStore.values());
		}
		return db.list(db.service(), PlanRow.class, """
				select id, name, max_branches, max_qr_codes, monthly_price, yearly_price, lifetime_price, is_active
				from plans limit 100
				""");
	}

	public List<BranchRow> findAllBranches() {
		if (smokeMode) {
			return List.copyOf(branchStore.values());
		}
		return db.list(db.service(), BranchRow.class, "select id, business_id, status from branches limit 5000");
	}

	public List<QrRow> findAllQrCodes() {
		if (smokeMode) {
			return List.copyOf(qrStore.values());
		}
		return db.list(db.service(), QrRow.class, "select id, branch_id from qr_codes limit 20000");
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
		db.updateColumns(db.service(), "businesses", body, "id = ?", businessId);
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
		db.updateColumns(db.service(), "subscriptions", values, "id = ?", subscriptionId);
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
