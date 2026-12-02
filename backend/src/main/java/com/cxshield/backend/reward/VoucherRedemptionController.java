package com.cxshield.backend.reward;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.reward.ThankYouRewardRepository.VoucherRow;

/**
 * API ghi nhận sử dụng voucher theo chi nhánh để phục vụ đối soát và phát sự kiện webhook voucher_used.
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/branches/{branchId}/vouchers")
public class VoucherRedemptionController {

	private final AccountRepository accountRepository;
	private final ThankYouRewardService thankYouRewardService;

	public VoucherRedemptionController(AccountRepository accountRepository,
			ThankYouRewardService thankYouRewardService) {
		this.accountRepository = accountRepository;
		this.thankYouRewardService = thankYouRewardService;
	}

	@PostMapping("/{code}/use")
	public VoucherRow markUsed(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable String code) {
		List<BranchRow> branches = accountRepository.findBranches(jwt.getTokenValue(), businessId);
		if (branches.isEmpty()) {
			throw ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở hoặc bạn không có quyền truy cập.");
		}
		if (branches.stream().noneMatch(branch -> branch.id().equals(branchId))) {
			throw ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh hoặc bạn không có quyền truy cập.");
		}
		return thankYouRewardService.markVoucherUsed(businessId, branchId, code);
	}

}
