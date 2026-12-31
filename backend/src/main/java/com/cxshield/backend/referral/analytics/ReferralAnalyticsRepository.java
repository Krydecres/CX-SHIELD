package com.cxshield.backend.referral.analytics;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.DatabaseException;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * SCRUM-295 (E25.3 / D5-07): Truy vấn view thống kê giới thiệu & referral_clicks theo doanh nghiệp / chi nhánh.
 */
@Repository
public class ReferralAnalyticsRepository {

	private final Db db;
	private final boolean smokeMode;
	private final List<ReferralStatRow> testStore = new ArrayList<>();

	public ReferralAnalyticsRepository() {
		this(null, true);
	}

	@Autowired
	public ReferralAnalyticsRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	ReferralAnalyticsRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public List<ReferralStatRow> findStats(UUID businessId, UUID branchId, Instant since) {
		if (businessId == null) {
			return List.of();
		}
		if (smokeMode) {
			synchronized (testStore) {
				return testStore.stream()
					.filter(r -> businessId.equals(r.businessId()))
					.filter(r -> branchId == null || branchId.equals(r.branchId()))
					.filter(r -> since == null || r.createdAt() == null || !r.createdAt().isBefore(since))
					.sorted(Comparator.comparingLong(ReferralStatRow::totalConversions).reversed()
						.thenComparing(Comparator.comparingLong(ReferralStatRow::totalClicks).reversed()))
					.toList();
			}
		}
		try {
			if (branchId != null) {
				return db.list(db.service(), ReferralStatRow.class, """
						select r.id as referral_id,
						       coalesce(r.business_id, c.business_id) as business_id,
						       r.branch_id,
						       r.referrer_customer_id,
						       coalesce(nullif(trim(c.full_name), ''), c.phone, 'Khách hàng ẩn danh') as referrer_name,
						       c.phone as referrer_phone,
						       r.code as code,
						       coalesce(r.status::text, 'PENDING') as status,
						       r.created_at,
						       count(rc.id) as total_clicks,
						       count(rc.converted_at) as total_conversions,
						       max(rc.converted_at) as last_converted_at
						from referrals r
						left join customers c on c.id = r.referrer_customer_id
						left join referral_clicks rc on rc.referral_id = r.id and rc.clicked_at >= ?
						where coalesce(r.business_id, c.business_id) = ?
						  and coalesce(r.branch_id, (select s.branch_id from survey_sessions s
						       where s.customer_id = r.referrer_customer_id order by s.started_at desc limit 1)) = ?
						group by r.id, coalesce(r.business_id, c.business_id), r.branch_id, r.referrer_customer_id,
						         coalesce(nullif(trim(c.full_name), ''), c.phone, 'Khách hàng ẩn danh'),
						         c.phone, r.code, coalesce(r.status::text, 'PENDING'), r.created_at
						order by total_conversions desc, total_clicks desc, r.created_at desc
						""", since, businessId, branchId);
			}
			return db.list(db.service(), ReferralStatRow.class, """
					select r.id as referral_id,
					       coalesce(r.business_id, c.business_id) as business_id,
					       r.branch_id,
					       r.referrer_customer_id,
					       coalesce(nullif(trim(c.full_name), ''), c.phone, 'Khách hàng ẩn danh') as referrer_name,
					       c.phone as referrer_phone,
					       r.code as code,
					       coalesce(r.status::text, 'PENDING') as status,
					       r.created_at,
					       count(rc.id) as total_clicks,
					       count(rc.converted_at) as total_conversions,
					       max(rc.converted_at) as last_converted_at
					from referrals r
					left join customers c on c.id = r.referrer_customer_id
					left join referral_clicks rc on rc.referral_id = r.id and rc.clicked_at >= ?
					where coalesce(r.business_id, c.business_id) = ?
					group by r.id, coalesce(r.business_id, c.business_id), r.branch_id, r.referrer_customer_id,
					         coalesce(nullif(trim(c.full_name), ''), c.phone, 'Khách hàng ẩn danh'),
					         c.phone, r.code, coalesce(r.status::text, 'PENDING'), r.created_at
					order by total_conversions desc, total_clicks desc, r.created_at desc
					""", since, businessId);
		}
		catch (DatabaseException ex) {
			return List.of();
		}
	}

	void addForTest(ReferralStatRow row) {
		synchronized (testStore) {
			testStore.add(row);
		}
	}

	void clearForTest() {
		synchronized (testStore) {
			testStore.clear();
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ReferralStatRow(
			@JsonAlias("referral_id") UUID referralId,
			@JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId,
			@JsonAlias("referrer_customer_id") UUID referrerCustomerId,
			@JsonAlias("referrer_name") String referrerName,
			@JsonAlias("referrer_phone") String referrerPhone,
			String code,
			String status,
			@JsonAlias("created_at") Instant createdAt,
			@JsonAlias("total_clicks") long totalClicks,
			@JsonAlias("total_conversions") long totalConversions,
			@JsonAlias("last_converted_at") Instant lastConvertedAt) {
	}
}
