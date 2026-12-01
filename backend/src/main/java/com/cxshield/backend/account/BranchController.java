package com.cxshield.backend.account;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.account.dto.AccountDtos.BranchResponse;
import com.cxshield.backend.account.dto.AccountDtos.SaveBranchRequest;

import jakarta.validation.Valid;

/**
 * API thêm mới và chỉnh sửa chi nhánh (E7.2 · D3-03).
 * API lấy danh sách chi nhánh dùng chung GET /api/v1/businesses/{businessId}/branches ở {@link AccountController}.
 */
@RestController
@RequestMapping("/api/v1/businesses/{businessId}/branches")
public class BranchController {

	private final BranchService branchService;

	public BranchController(BranchService branchService) {
		this.branchService = branchService;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public BranchResponse create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@Valid @RequestBody SaveBranchRequest request) {
		return branchService.createBranch(jwt.getTokenValue(), AccountController.userId(jwt), businessId, request);
	}

	@PutMapping("/{branchId}")
	public BranchResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID branchId, @Valid @RequestBody SaveBranchRequest request) {
		return branchService.updateBranch(jwt.getTokenValue(), AccountController.userId(jwt), businessId, branchId,
				request);
	}

}
