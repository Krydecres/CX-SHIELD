package com.cxshield.backend.report.returning;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import com.cxshield.backend.report.returning.ReturningCustomerDtos.ReturningCustomerItem;
import com.cxshield.backend.report.returning.ReturningCustomerDtos.ReturningCustomerReportResponse;
import com.cxshield.backend.report.returning.ReturningCustomerRepository.DetractorReturnRow;

/**
 * SCRUM-293 (E31.2 / D5-06): Tính toán tỷ lệ khách từng chê (1-3 sao) quay lại cơ sở và tỷ lệ chuyển hóa hài lòng.
 */
@Service
public class ReturningCustomerService {

	private static final int DEFAULT_DAYS = 90;
	private static final BigDecimal HUNDRED = new BigDecimal("100");

	private final AccountRepository accountRepository;
	private final ReturningCustomerRepository repository;
	private final Clock clock;

	@Autowired
	public ReturningCustomerService(AccountRepository accountRepository, ReturningCustomerRepository repository) {
		this(accountRepository, repository, Clock.systemUTC());
	}

	ReturningCustomerService(AccountRepository accountRepository, ReturningCustomerRepository repository, Clock clock) {
		this.accountRepository = accountRepository;
		this.repository = repository;
		this.clock = clock;
	}

	public ReturningCustomerReportResponse getReport(String token, UUID userId, UUID businessId, UUID branchId,
			Integer daysParam) {
		MembershipRow membership = accountRepository.findActiveMemberships(token, userId).stream()
			.filter(m -> businessId.equals(m.businessId()) && "ACTIVE".equalsIgnoreCase(m.status()))
			.findFirst()
			.orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "BUSINESS_FORBIDDEN",
					"Bạn không có quyền xem báo cáo khách quay lại của cơ sở này."));

		UUID effectiveBranchId = branchId;
		Set<UUID> allowedBranchIds = null;
		if (branchId != null) {
			var branch = accountRepository.findBranch(token, branchId)
				.orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh."));
			if (!businessId.equals(branch.businessId())) {
				throw new ApiException(HttpStatus.FORBIDDEN, "BRANCH_FORBIDDEN", "Chi nhánh không thuộc cơ sở này.");
			}
		}
		else if (!isBusinessWideRole(membership.roleName())) {
			// SCRUM-651: Quản lý chi nhánh / nhân viên không truyền branchId chỉ được xem dữ liệu
			// trong phạm vi các chi nhánh được phân quyền (nếu chỉ có 1 chi nhánh thì trả rõ branchId đó).
			List<BranchRow> assigned = accountRepository.findBranches(token, businessId);
			allowedBranchIds = assigned.stream().map(BranchRow::id).collect(Collectors.toSet());
			if (assigned.size() == 1) {
				effectiveBranchId = assigned.get(0).id();
			}
		}

		int days = daysParam == null ? DEFAULT_DAYS : daysParam;
		if (days < 1 || days > 365) {
			throw ApiException.unprocessable("INVALID_PERIOD", "Khoảng thời gian báo cáo phải từ 1 đến 365 ngày.");
		}

		Instant since = Instant.now(clock).minus(days, ChronoUnit.DAYS);
		List<DetractorReturnRow> all = repository.findByBusiness(businessId, effectiveBranchId, since);
		if (effectiveBranchId == null && allowedBranchIds != null) {
			Set<UUID> permitted = allowedBranchIds;
			all = all.stream()
				.filter(row -> row.branchId() != null && permitted.contains(row.branchId()))
				.toList();
		}

		long totalDetractors = all.size();
		List<ReturningCustomerItem> returnedItems = all.stream()
			.filter(DetractorReturnRow::returned)
			.map(row -> {
				long daysGap = (row.firstNegativeAt() != null && row.lastReturnAt() != null
						&& !row.lastReturnAt().isBefore(row.firstNegativeAt()))
						? Duration.between(row.firstNegativeAt(), row.lastReturnAt()).toDays()
						: 0L;
				return new ReturningCustomerItem(
						row.customerKey(),
						row.customerName() == null || row.customerName().isBlank() ? "Khách hàng" : row.customerName(),
						row.customerPhone(),
						row.branchId(),
						row.branchName(),
						row.initialStarRating(),
						row.firstNegativeAt(),
						row.returnVisitCount(),
						row.lastReturnAt(),
						row.latestStarRating(),
						row.improvedToSatisfied(),
						daysGap);
			})
			.toList();

		long returnedCount = returnedItems.size();
		long improvedCount = returnedItems.stream().filter(ReturningCustomerItem::improvedToSatisfied).count();
		BigDecimal returnRate = percent(returnedCount, totalDetractors);
		BigDecimal recoveryRate = percent(improvedCount, returnedCount);
		BigDecimal avgDays = returnedCount > 0
				? BigDecimal.valueOf(returnedItems.stream().mapToLong(ReturningCustomerItem::daysToReturn).sum())
					.divide(BigDecimal.valueOf(returnedCount), 1, RoundingMode.HALF_UP)
				: BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);

		return new ReturningCustomerReportResponse(
				businessId,
				effectiveBranchId,
				days,
				totalDetractors,
				returnedCount,
				improvedCount,
				returnRate,
				recoveryRate,
				avgDays,
				returnedItems);
	}

	private static boolean isBusinessWideRole(String roleName) {
		return "OWNER".equalsIgnoreCase(roleName)
				|| "SUPPORT_READONLY".equalsIgnoreCase(roleName)
				|| "PLATFORM_ADMIN".equalsIgnoreCase(roleName);
	}

	static BigDecimal percent(long part, long total) {
		if (total <= 0) {
			return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
		}
		return BigDecimal.valueOf(part)
			.multiply(HUNDRED)
			.divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
	}
}
