package com.cxshield.backend.common;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;

/**
 * Kiểm tra quyền theo vai trò trong cơ sở và quyền xem chi nhánh (RLS của bảng branches).
 * Dùng chung cho ca làm việc, báo cáo theo ca và KPI.
 */
@Component
public class BranchAccessGuard {

	public static final Set<String> MANAGER_ROLES = Set.of("OWNER", "BRANCH_MANAGER");

	private final AccountRepository accountRepository;

	public BranchAccessGuard(AccountRepository accountRepository) {
		this.accountRepository = accountRepository;
	}

	/** Thành viên đang hoạt động của cơ sở và xem được chi nhánh; trả về vai trò (viết hoa). */
	public String requireMember(String token, UUID userId, UUID businessId, UUID branchId) {
		MembershipRow membership = accountRepository.findActiveMemberships(token, userId).stream()
			.filter(m -> businessId.equals(m.businessId()))
			.findFirst()
			.orElseThrow(() -> ApiException.forbidden("Bạn không thuộc cơ sở này hoặc không có quyền truy cập."));
		if (branchId != null
				&& accountRepository.findBranches(token, businessId).stream().noneMatch(b -> b.id().equals(branchId))) {
			throw ApiException.notFound("BRANCH_NOT_FOUND", "Không tìm thấy chi nhánh hoặc bạn không có quyền truy cập.");
		}
		return membership.roleName() == null ? "" : membership.roleName().trim().toUpperCase(Locale.ROOT);
	}

	/** Như {@link #requireMember} nhưng chỉ Chủ cơ sở hoặc Quản lý chi nhánh. */
	public String requireManager(String token, UUID userId, UUID businessId, UUID branchId, String deniedMessage) {
		String role = requireMember(token, userId, businessId, branchId);
		if (!MANAGER_ROLES.contains(role)) {
			throw ApiException.forbidden(deniedMessage);
		}
		return role;
	}

}
