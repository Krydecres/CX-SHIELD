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
import com.cxshield.backend.supabase.SupabaseException;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * D6-11 / E36.2 — dữ liệu nền cho bảng doanh thu & tăng trưởng SaaS.
 *
 * <p>
 * Chỉ đọc các bảng của Người 5 ({@code businesses}, {@code subscriptions},
 * {@code payments}, {@code plans}) qua service role. Kênh bán là dữ liệu riêng
 * của N6, lưu ở {@code platform_sales_channels} để không đụng schema của họ.
 * Khi migration chưa apply thì coi như mọi cơ sở ở kênh {@code DIRECT}.
 * </p>
 */
@Repository
public class SaasMetricsRepository {

	private static final ParameterizedTypeReference<List<BusinessRow>> BUSINESSES = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<SubscriptionRow>> SUBSCRIPTIONS = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<PaymentRow>> PAYMENTS = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<PlanRow>> PLANS = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<ChannelRow>> CHANNELS = new ParameterizedTypeReference<>() {
	};

	private final SupabaseAdminClient supabase;

	private final boolean smokeMode;

	private final List<BusinessRow> businessStore = new ArrayList<>();

	private final List<SubscriptionRow> subscriptionStore = new ArrayList<>();

	private final List<PaymentRow> paymentStore = new ArrayList<>();

	private final List<PlanRow> planStore = new ArrayList<>();

	private final List<ChannelRow> channelStore = new ArrayList<>();

	public SaasMetricsRepository() {
		this(null, true);
	}

	@Autowired
	public SaasMetricsRepository(SupabaseAdminClient supabase,
			@Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(supabase, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	SaasMetricsRepository(SupabaseAdminClient supabase, boolean smokeMode) {
		this.supabase = supabase;
		this.smokeMode = smokeMode || supabase == null || !supabase.isEnabled();
	}

	public List<BusinessRow> findBusinesses() {
		if (smokeMode) {
			return List.copyOf(businessStore);
		}
		return select("businesses", "id,brand_name,display_name,industry,status,created_at,updated_at,deleted_at",
				"created_at.desc", 500, BUSINESSES);
	}

	public List<SubscriptionRow> findSubscriptions() {
		if (smokeMode) {
			return List.copyOf(subscriptionStore);
		}
		return select("subscriptions",
				"id,business_id,plan_id,billing_cycle,status,start_date,end_date,created_at",
				"created_at.desc", 2000, SUBSCRIPTIONS);
	}

	public List<PaymentRow> findPayments() {
		if (smokeMode) {
			return List.copyOf(paymentStore);
		}
		return select("payments",
				"id,business_id,plan_id,amount,status,billing_cycle,paid_at,created_at",
				"created_at.desc", 5000, PAYMENTS);
	}

	public List<PlanRow> findPlans() {
		if (smokeMode) {
			return List.copyOf(planStore);
		}
		return select("plans", "id,name,is_active", "name.asc", 100, PLANS);
	}

	public List<ChannelRow> findChannels() {
		if (smokeMode) {
			return List.copyOf(channelStore);
		}
		return select("platform_sales_channels", "business_id,channel,note,updated_at", null, 500, CHANNELS);
	}

	/** Gán hoặc đổi kênh bán của một cơ sở. */
	public void upsertChannel(UUID businessId, String channel, String note, OffsetDateTime now) {
		if (smokeMode) {
			channelStore.removeIf(row -> businessId.equals(row.businessId()));
			channelStore.add(new ChannelRow(businessId, channel, note, now));
			return;
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("business_id", businessId);
		body.put("channel", channel);
		body.put("note", note);
		body.put("updated_at", now);
		supabase.upsert("platform_sales_channels", "business_id", body);
	}

	public Optional<BusinessRow> findBusiness(UUID businessId) {
		return findBusinesses().stream().filter(row -> businessId.equals(row.id())).findFirst();
	}

	private <T> List<T> select(String table, String columns, String order, int limit,
			ParameterizedTypeReference<List<T>> type) {
		Map<String, String> query = new LinkedHashMap<>();
		query.put("select", columns);
		if (order != null) {
			query.put("order", order);
		}
		query.put("limit", String.valueOf(limit));
		try {
			return supabase.select(table, query, type);
		}
		catch (SupabaseException ex) {
			// Bảng của N5 chưa có trên môi trường smoke/local: báo cáo rỗng thay vì
			// làm sập console. Lỗi cấu hình/quyền thật vẫn được ném tiếp.
			if (ex.getStatus() == 404 || "42P01".equals(ex.getCode()) || "42703".equals(ex.getCode())
					|| "PGRST205".equals(ex.getCode())) {
				return List.of();
			}
			throw ex;
		}
	}

	/** Chỉ dùng cho test/smoke. */
	void seed(List<BusinessRow> businesses, List<SubscriptionRow> subscriptions, List<PaymentRow> payments,
			List<PlanRow> plans, List<ChannelRow> channels) {
		businessStore.clear();
		businessStore.addAll(businesses);
		subscriptionStore.clear();
		subscriptionStore.addAll(subscriptions);
		paymentStore.clear();
		paymentStore.addAll(payments);
		planStore.clear();
		planStore.addAll(plans);
		channelStore.clear();
		channelStore.addAll(channels);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BusinessRow(UUID id, @JsonAlias("brand_name") String brandName,
			@JsonAlias("display_name") String displayName, String industry, String status,
			@JsonAlias("created_at") OffsetDateTime createdAt, @JsonAlias("updated_at") OffsetDateTime updatedAt,
			@JsonAlias("deleted_at") OffsetDateTime deletedAt) {

		public String label() {
			return displayName == null || displayName.isBlank() ? brandName : displayName;
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record SubscriptionRow(UUID id, @JsonAlias("business_id") UUID businessId,
			@JsonAlias("plan_id") UUID planId, @JsonAlias("billing_cycle") String billingCycle, String status,
			@JsonAlias("start_date") LocalDate startDate, @JsonAlias("end_date") LocalDate endDate,
			@JsonAlias("created_at") OffsetDateTime createdAt) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record PaymentRow(UUID id, @JsonAlias("business_id") UUID businessId,
			@JsonAlias("plan_id") UUID planId, Long amount, String status,
			@JsonAlias("billing_cycle") String billingCycle, @JsonAlias("paid_at") OffsetDateTime paidAt,
			@JsonAlias("created_at") OffsetDateTime createdAt) {

		/** Thời điểm ghi doanh thu: ưu tiên ngày thanh toán, fallback ngày tạo. */
		public OffsetDateTime bookedAt() {
			return paidAt() == null ? createdAt() : paidAt();
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record PlanRow(UUID id, String name, @JsonAlias("is_active") Boolean active) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ChannelRow(@JsonAlias("business_id") UUID businessId, String channel, String note,
			@JsonAlias("updated_at") OffsetDateTime updatedAt) {
	}
}
