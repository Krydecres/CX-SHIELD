package com.cxshield.backend.referral;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.config.SmokeTestMode;
import com.cxshield.backend.db.DatabaseException;
import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * SCRUM-294 (E25.2): Kho dữ liệu public.referrals & public.referral_clicks cho trang nhận quà M2-04.
 * Hỗ trợ fallback in-memory khi chạy SmokeTestMode / unit test.
 */
@Repository
public class ReferralLandingRepository {

	private final Db db;
	private final boolean smokeMode;

	private final Map<String, ReferralDetailRow> referralStore = new ConcurrentHashMap<>();
	private final List<ReferralClickRow> clickStore = new ArrayList<>();

	public ReferralLandingRepository() {
		this(null, true);
	}

	@Autowired
	public ReferralLandingRepository(Db db, @Autowired(required = false) SmokeTestMode smokeTestMode) {
		this(db, smokeTestMode != null && smokeTestMode.isEnabled());
	}

	ReferralLandingRepository(Db db, boolean smokeMode) {
		this.db = db;
		this.smokeMode = smokeMode || db == null || !db.isEnabled();
	}

	public Optional<ReferralDetailRow> findReferralByCode(String code) {
		if (code == null || code.isBlank()) {
			return Optional.empty();
		}
		String normalized = code.trim().toUpperCase(java.util.Locale.ROOT);
		if (smokeMode) {
			return Optional.ofNullable(referralStore.get(normalized));
		}
		try {
			return db.one(db.service(), ReferralDetailRow.class, """
					select r.id,
					       r.code as code,
					       coalesce(r.business_id, c.business_id) as business_id,
					       r.branch_id,
					       r.referrer_customer_id,
					       r.status::text as status,
					       r.created_at,
					       coalesce(b.display_name, b.brand_name) as business_name,
					       br.name as branch_name,
					       b.primary_color,
					       b.logo_url,
					       c.full_name as referrer_name,
					       c.phone as referrer_phone
					from referrals r
					left join customers c on c.id = r.referrer_customer_id
					left join businesses b on b.id = coalesce(r.business_id, c.business_id)
					left join branches br on br.id = r.branch_id
					where upper(coalesce(r.code, '')) = ?
					limit 1
					""", normalized);
		}
		catch (DatabaseException ex) {
			return db.one(db.service(), ReferralDetailRow.class, """
					select r.id,
					       r.code,
					       c.business_id,
					       null::uuid as branch_id,
					       r.referrer_customer_id,
					       r.status,
					       r.created_at,
					       coalesce(b.display_name, b.brand_name) as business_name,
					       null::text as branch_name,
					       b.primary_color,
					       b.logo_url,
					       c.full_name as referrer_name,
					       c.phone as referrer_phone
					from referrals r
					left join customers c on c.id = r.referrer_customer_id
					left join businesses b on b.id = c.business_id
					where upper(r.code) = ?
					limit 1
					""", normalized);
		}
	}

	public Optional<RewardSummaryRow> findWelcomeReward(UUID businessId) {
		if (businessId == null || smokeMode) {
			return Optional.empty();
		}
		try {
			return db.one(db.service(), RewardSummaryRow.class, """
					select id, name, type, value, description, expiry_days
					from rewards
					where business_id = ? and is_active = true
					order by created_at asc
					limit 1
					""", businessId);
		}
		catch (DatabaseException ex) {
			return Optional.empty();
		}
	}

	public ReferralClickRow insertClick(ReferralClickRow click) {
		if (smokeMode) {
			synchronized (clickStore) {
				clickStore.add(click);
			}
			return click;
		}
		try {
			Map<String, Object> body = new LinkedHashMap<>();
			body.put("id", click.id());
			body.put("referral_id", click.referralId());
			body.put("business_id", click.businessId());
			body.put("branch_id", click.branchId());
			body.put("client_ip", click.clientIp());
			body.put("user_agent", click.userAgent());
			body.put("referee_phone", click.refereePhone());
			body.put("referee_name", click.refereeName());
			body.put("voucher_id", click.voucherId());
			body.put("voucher_code", click.voucherCode());
			body.put("clicked_at", click.clickedAt());
			body.put("converted_at", click.convertedAt());
			return db.insertReturning(db.service(), ReferralClickRow.class, "referral_clicks", body).orElse(click);
		}
		catch (DatabaseException ex) {
			// Bảng referral_clicks chưa chạy migration -> vẫn giữ trải nghiệm nhận quà, chỉ lưu tạm trong bộ nhớ
			synchronized (clickStore) {
				clickStore.add(click);
			}
			return click;
		}
	}

	public Optional<ReferralClickRow> findExistingClaim(UUID referralId, String normalizedPhone) {
		if (referralId == null || normalizedPhone == null) {
			return Optional.empty();
		}
		if (smokeMode) {
			synchronized (clickStore) {
				return clickStore.stream()
					.filter(c -> referralId.equals(c.referralId())
							&& normalizedPhone.equals(c.refereePhone())
							&& c.convertedAt() != null)
					.findFirst();
			}
		}
		try {
			return db.one(db.service(), ReferralClickRow.class, """
					select id, referral_id, business_id, branch_id, client_ip, user_agent,
					       referee_phone, referee_name, voucher_id, voucher_code, clicked_at, converted_at
					from referral_clicks
					where referral_id = ? and referee_phone = ? and converted_at is not null
					order by converted_at desc
					limit 1
					""", referralId, normalizedPhone);
		}
		catch (DatabaseException ex) {
			synchronized (clickStore) {
				return clickStore.stream()
					.filter(c -> referralId.equals(c.referralId())
							&& normalizedPhone.equals(c.refereePhone())
							&& c.convertedAt() != null)
					.findFirst();
			}
		}
	}

	public List<ReferralClickRow> findClicksByReferral(UUID referralId) {
		if (referralId == null) {
			return List.of();
		}
		if (smokeMode) {
			synchronized (clickStore) {
				return clickStore.stream()
					.filter(c -> referralId.equals(c.referralId()))
					.sorted(Comparator.comparing(ReferralClickRow::clickedAt).reversed())
					.toList();
			}
		}
		try {
			return db.list(db.service(), ReferralClickRow.class, """
					select id, referral_id, business_id, branch_id, client_ip, user_agent,
					       referee_phone, referee_name, voucher_id, voucher_code, clicked_at, converted_at
					from referral_clicks
					where referral_id = ?
					order by clicked_at desc
					""", referralId);
		}
		catch (DatabaseException ex) {
			return List.of();
		}
	}

	public void tryInsertVoucher(UUID voucherId, UUID businessId, UUID rewardId, String voucherCode, Instant expiresAt) {
		if (smokeMode || businessId == null || rewardId == null) {
			return;
		}
		try {
			Map<String, Object> values = new LinkedHashMap<>();
			values.put("id", voucherId);
			values.put("business_id", businessId);
			values.put("reward_id", rewardId);
			values.put("code", voucherCode);
			values.put("status", "ISSUED");
			values.put("expires_at", expiresAt.toString());
			db.insert(db.service(), "vouchers", values);
		}
		catch (DatabaseException ignored) {
			// Best-effort: schema vouchers có thể có cột bổ sung tùy migration
		}
	}

	public void markReferralConverted(UUID referralId, UUID voucherId, Instant updatedAt) {
		if (referralId == null) {
			return;
		}
		if (smokeMode) {
			referralStore.replaceAll((k, v) -> referralId.equals(v.id())
					? new ReferralDetailRow(v.id(), v.code(), v.businessId(), v.branchId(), v.referrerCustomerId(),
							"CONVERTED", v.createdAt(), v.businessName(), v.branchName(), v.primaryColor(),
							v.logoUrl(), v.referrerName(), v.referrerPhone())
					: v);
			return;
		}
		Instant ts = updatedAt == null ? Instant.now() : updatedAt;
		try {
			if (voucherId != null) {
				db.update(db.service(), """
						update referrals
						set status = 'CONVERTED',
						    referee_voucher_id = case
						        when exists (select 1 from vouchers where id = ?) then ?
						        else referee_voucher_id
						    end,
						    updated_at = ?
						where id = ?
						""", voucherId, voucherId, ts, referralId);
			}
			else {
				db.update(db.service(), """
						update referrals
						set status = 'CONVERTED',
						    updated_at = ?
						where id = ?
						""", ts, referralId);
			}
		}
		catch (DatabaseException ex) {
			try {
				db.update(db.service(), "update referrals set status = 'CONVERTED', updated_at = ? where id = ?",
						ts, referralId);
			}
			catch (DatabaseException ignored) {
				try {
					db.update(db.service(), "update referrals set status = 'SUCCESSFUL', updated_at = ? where id = ?",
							ts, referralId);
				}
				catch (DatabaseException ignoredAgain) {
					// Best-effort
				}
			}
		}
	}

	/** Nạp dữ liệu mẫu vào bộ nhớ khi chạy test. */
	void putForTest(ReferralDetailRow row) {
		referralStore.put(row.code().trim().toUpperCase(java.util.Locale.ROOT), row);
	}

	void clearForTest() {
		referralStore.clear();
		synchronized (clickStore) {
			clickStore.clear();
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ReferralDetailRow(
			UUID id,
			String code,
			@JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId,
			@JsonAlias("referrer_customer_id") UUID referrerCustomerId,
			String status,
			@JsonAlias("created_at") Instant createdAt,
			@JsonAlias("business_name") String businessName,
			@JsonAlias("branch_name") String branchName,
			@JsonAlias("primary_color") String primaryColor,
			@JsonAlias("logo_url") String logoUrl,
			@JsonAlias("referrer_name") String referrerName,
			@JsonAlias("referrer_phone") String referrerPhone) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RewardSummaryRow(
			UUID id,
			String name,
			String type,
			Integer value,
			String description,
			@JsonAlias("expiry_days") Integer expiryDays) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record ReferralClickRow(
			UUID id,
			@JsonAlias("referral_id") UUID referralId,
			@JsonAlias("business_id") UUID businessId,
			@JsonAlias("branch_id") UUID branchId,
			@JsonAlias("client_ip") String clientIp,
			@JsonAlias("user_agent") String userAgent,
			@JsonAlias("referee_phone") String refereePhone,
			@JsonAlias("referee_name") String refereeName,
			@JsonAlias("voucher_id") UUID voucherId,
			@JsonAlias("voucher_code") String voucherCode,
			@JsonAlias("clicked_at") Instant clickedAt,
			@JsonAlias("converted_at") Instant convertedAt) {
	}
}
