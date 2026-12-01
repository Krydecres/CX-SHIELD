package com.cxshield.backend.account;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.dto.AccountDtos.BranchResponse;
import com.cxshield.backend.account.dto.AccountDtos.SaveBranchRequest;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.supabase.SupabaseException;

/**
 * Quản lý chi nhánh thuộc cơ sở kinh doanh (E7.2 · D3-03).
 */
@Service
public class BranchService {

	static final String DEFAULT_STATUS = "ACTIVE";
	private static final String OWNER = "OWNER";
	private static final Set<String> CAN_EDIT_ROLES = Set.of(OWNER, "BRANCH_MANAGER");

	private final AccountRepository accountRepository;
	private final AuditLogService auditLogService;

	public BranchService(AccountRepository accountRepository, AuditLogService auditLogService) {
		this.accountRepository = accountRepository;
		this.auditLogService = auditLogService;
	}

	/**
	 * Tạo mới chi nhánh thuộc cơ sở. Chỉ Chủ cơ sở (OWNER) được phép thực hiện.
	 */
	public BranchResponse createBranch(String token, UUID userId, UUID businessId, SaveBranchRequest request) {
		MembershipRow membership = requireMembership(token, userId, businessId);
		if (!OWNER.equals(membership.roleName())) {
			throw ApiException.forbidden("Chỉ Chủ cơ sở được thêm chi nhánh mới.");
		}

		String code = normalizeCode(request.code());
		String name = request.name().trim();
		String address = blankToNull(request.address());
		String hotline = blankToNull(request.hotline());
		String status = isBlank(request.status()) ? DEFAULT_STATUS : request.status().trim();

		UUID branchId = UUID.randomUUID();
		try {
			accountRepository.createBranch(token, branchId, businessId, code, name, address, hotline, status);
		}
		catch (SupabaseException ex) {
			if (ex.isUniqueViolation()) {
				throw ApiException.conflict("DUPLICATE_BRANCH_CODE",
						"Mã chi nhánh \"" + code + "\" đã tồn tại trong cơ sở.");
			}
			throw ex;
		}

		BranchRow created = accountRepository.findBranch(token, branchId)
			.orElseThrow(() -> new IllegalStateException("Không đọc lại được chi nhánh vừa tạo."));
		auditLogService.record(businessId, userId, membership.roleName(), "CREATE", "BRANCH",
				created.id().toString(), created.id(), null, branchSnapshot(created), null);
		return AccountService.toBranch(created);
	}

	/**
	 * Chỉnh sửa thông tin chi nhánh. Chỉ Chủ cơ sở hoặc Quản lý chi nhánh có quyền trên chi nhánh mới được sửa.
	 */
	public BranchResponse updateBranch(String token, UUID userId, UUID businessId, UUID branchId,
			SaveBranchRequest request) {
		MembershipRow membership = requireMembership(token, userId, businessId);
		if (!CAN_EDIT_ROLES.contains(membership.roleName())) {
			throw ApiException.forbidden("Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được chỉnh sửa thông tin chi nhánh.");
		}

		BranchRow existing = accountRepository.findBranch(token, branchId)
			.filter(branch -> businessId.equals(branch.businessId()))
			.orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND",
					"Không tìm thấy chi nhánh hoặc bạn không có quyền truy cập."));

		String code = normalizeCode(request.code());
		String name = request.name().trim();
		String address = blankToNull(request.address());
		String hotline = blankToNull(request.hotline());
		String status = isBlank(request.status())
				? (existing.status() != null ? existing.status() : DEFAULT_STATUS)
				: request.status().trim();

		Map<String, Object> changes = new LinkedHashMap<>();
		changes.put("code", code);
		changes.put("name", name);
		changes.put("address", address);
		changes.put("hotline", hotline);
		changes.put("status", status);

		try {
			BranchRow updated = accountRepository.updateBranch(token, branchId, changes)
				.orElseThrow(() -> ApiException.forbidden(
						"Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được chỉnh sửa thông tin chi nhánh."));
			auditLogService.record(businessId, userId, membership.roleName(), "UPDATE", "BRANCH",
					updated.id().toString(), updated.id(), branchSnapshot(existing), branchSnapshot(updated), null);
			return AccountService.toBranch(updated);
		}
		catch (SupabaseException ex) {
			if (ex.isUniqueViolation()) {
				throw ApiException.conflict("DUPLICATE_BRANCH_CODE",
						"Mã chi nhánh \"" + code + "\" đã tồn tại trong cơ sở.");
			}
			throw ex;
		}
	}

	private MembershipRow requireMembership(String token, UUID userId, UUID businessId) {
		return accountRepository.findActiveMemberships(token, userId)
			.stream()
			.filter(membership -> businessId.equals(membership.businessId()))
			.findFirst()
			.orElseThrow(() -> ApiException.notFound("BUSINESS_NOT_FOUND", "Không tìm thấy cơ sở."));
	}

	private static String normalizeCode(String value) {
		return value.trim().toUpperCase(Locale.ROOT);
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	private static String blankToNull(String value) {
		return isBlank(value) ? null : value.trim();
	}

	private static Map<String, Object> branchSnapshot(BranchRow row) {
		Map<String, Object> data = new LinkedHashMap<>();
		data.put("code", row.code());
		data.put("name", row.name());
		data.put("address", row.address());
		data.put("hotline", row.hotline());
		data.put("status", row.status());
		return data;
	}

}
