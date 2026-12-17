package com.cxshield.backend.reward;

import java.util.List;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.reward.ThankYouRewardRepository.VoucherRow;
import com.cxshield.backend.reward.VoucherRedemptionService.RedemptionRequest;
import com.cxshield.backend.reward.VoucherRedemptionService.RedemptionResponse;

import jakarta.validation.Valid;

@RestController
public class VoucherRedemptionController {

	private final VoucherRedemptionService service;
	private final AccountRepository accountRepository;
	private final ThankYouRewardService thankYouRewardService;

	public VoucherRedemptionController(VoucherRedemptionService service, AccountRepository accountRepository,
			ThankYouRewardService thankYouRewardService) {
		this.service = service;
		this.accountRepository = accountRepository;
		this.thankYouRewardService = thankYouRewardService;
	}

	@PostMapping("/api/v1/businesses/{businessId}/voucher-redemptions")
	public RedemptionResponse redeem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@Valid @RequestBody RedemptionRequest request) {
		return service.redeem(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()), businessId, request);
	}

	/**
	 * API ghi nhận sử dụng voucher theo chi nhánh để phục vụ đối soát và phát sự kiện webhook voucher_used.
	 */
	@PostMapping("/api/v1/businesses/{businessId}/branches/{branchId}/vouchers/{code}/use")
	public VoucherRow markUsed(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @PathVariable String code) {
		List<BranchRow> branches = accountRepository.findBranches(jwt.getTokenValue(), businessId);
		if (branches.isEmpty()) {
			throw ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở hoặc bạn không có quyền truy cập.");
		}
		if (branches.stream().noneMatch(branch -> branch.id().equals(branchId))) {
			throw ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh hoặc bạn không có quyền truy cập.");
		}
		return thankYouRewardService.markVoucherUsed(jwt.getTokenValue(), UUID.fromString(jwt.getSubject()),
				businessId, branchId, code);
	}

}
