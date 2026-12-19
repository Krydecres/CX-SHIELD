package com.cxshield.backend.referral.analytics;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.referral.analytics.ReferralAnalyticsDtos.ReferralAmbassadorItem;
import com.cxshield.backend.referral.analytics.ReferralAnalyticsDtos.ReferralAnalyticsResponse;
import com.cxshield.backend.referral.analytics.ReferralAnalyticsRepository.ReferralStatRow;

/**
 * SCRUM-295 (E25.3 / D5-07): Tính toán tỷ lệ chuyển đổi giới thiệu và bảng xếp hạng đại sứ thương hiệu.
 */
@Service
public class ReferralAnalyticsService {

	private static final int DEFAULT_DAYS = 30;
	private static final int DEFAULT_LIMIT = 20;
	private static final int MAX_LIMIT = 100;
	private static final BigDecimal HUNDRED = new BigDecimal("100");

	private final AccountRepository accountRepository;
	private final ReferralAnalyticsRepository repository;
	private final Clock clock;

	@Autowired
	public ReferralAnalyticsService(AccountRepository accountRepository, ReferralAnalyticsRepository repository) {
		this(accountRepository, repository, Clock.systemUTC());
	}

	ReferralAnalyticsService(AccountRepository accountRepository, ReferralAnalyticsRepository repository, Clock clock) {
		this.accountRepository = accountRepository;
		this.repository = repository;
		this.clock = clock;
	}

	public ReferralAnalyticsResponse getAnalytics(String token, UUID userId, UUID businessId, UUID branchId,
			Integer daysParam, Integer limitParam) {
		MembershipRow membership = requireBusinessMember(token, userId, businessId);
		Set<UUID> allowedBranchIds = null;
		if (branchId != null) {
			var branch = accountRepository.findBranch(token, branchId)
				.orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh."));
			if (!businessId.equals(branch.businessId())) {
				throw new ApiException(HttpStatus.FORBIDDEN, "BRANCH_FORBIDDEN", "Chi nhánh không thuộc cơ sở này.");
			}
		}
		else if (!isBusinessWideRole(membership.roleName())) {
			// SCRUM-635: Quản lý chi nhánh / nhân viên không truyền branchId chỉ được xem dữ liệu
			// thuộc các chi nhánh mình được phân quyền (RLS theo token), không lộ dữ liệu chi nhánh khác.
			allowedBranchIds = accountRepository.findBranches(token, businessId).stream()
				.map(BranchRow::id)
				.collect(Collectors.toSet());
		}

		int days = daysParam == null ? DEFAULT_DAYS : daysParam;
		if (days < 1 || days > 365) {
			throw ApiException.unprocessable("INVALID_PERIOD", "Khoảng thời gian thống kê phải từ 1 đến 365 ngày.");
		}
		int limit = limitParam == null ? DEFAULT_LIMIT : Math.max(1, Math.min(limitParam, MAX_LIMIT));

		Instant since = Instant.now(clock).minus(days, ChronoUnit.DAYS);
		List<ReferralStatRow> rows = repository.findStats(businessId, branchId, since);
		if (allowedBranchIds != null) {
			Set<UUID> permitted = allowedBranchIds;
			rows = rows.stream()
				.filter(row -> row.branchId() != null && permitted.contains(row.branchId()))
				.toList();
		}

		long totalReferrals = rows.size();
		long totalClicks = rows.stream().mapToLong(ReferralStatRow::totalClicks).sum();
		long totalConversions = rows.stream().mapToLong(ReferralStatRow::totalConversions).sum();
		BigDecimal overallRate = percent(totalConversions, totalClicks);

		List<ReferralAmbassadorItem> topAmbassadors = new ArrayList<>();
		int rank = 1;
		for (ReferralStatRow row : rows) {
			if (topAmbassadors.size() >= limit) {
				break;
			}
			topAmbassadors.add(new ReferralAmbassadorItem(
					rank++,
					row.referralId(),
					row.referrerCustomerId(),
					row.referrerName() == null || row.referrerName().isBlank() ? "Khách hàng ẩn danh" : row.referrerName(),
					row.referrerPhone(),
					row.code(),
					row.totalClicks(),
					row.totalConversions(),
					percent(row.totalConversions(), row.totalClicks()),
					row.status(),
					row.lastConvertedAt()));
		}

		return new ReferralAnalyticsResponse(
				businessId,
				branchId,
				days,
				totalReferrals,
				totalClicks,
				totalConversions,
				overallRate,
				topAmbassadors);
	}

	private MembershipRow requireBusinessMember(String token, UUID userId, UUID businessId) {
		return accountRepository.findActiveMemberships(token, userId).stream()
			.filter(m -> businessId.equals(m.businessId()) && "ACTIVE".equalsIgnoreCase(m.status()))
			.findFirst()
			.orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "BUSINESS_FORBIDDEN",
					"Bạn không có quyền xem thống kê giới thiệu của cơ sở này."));
	}

	private static boolean isBusinessWideRole(String roleName) {
		return "OWNER".equalsIgnoreCase(roleName)
				|| "SUPPORT_READONLY".equalsIgnoreCase(roleName)
				|| "PLATFORM_ADMIN".equalsIgnoreCase(roleName);
	}

	static BigDecimal percent(long conversions, long clicks) {
		if (clicks <= 0) {
			return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
		}
		long capped = Math.min(conversions, clicks);
		return BigDecimal.valueOf(capped)
			.multiply(HUNDRED)
			.divide(BigDecimal.valueOf(clicks), 2, RoundingMode.HALF_UP);
	}
}
