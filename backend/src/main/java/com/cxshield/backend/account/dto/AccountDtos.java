package com.cxshield.backend.account.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * DTO của API tài khoản & onboarding (E7.1 · D3-01, D3-02).
 */
public final class AccountDtos {

	private AccountDtos() {
	}

	public record MeResponse(UUID userId, String email, String fullName, String authProvider, boolean onboarded,
			List<MembershipResponse> memberships) {
	}

	public record MembershipResponse(UUID membershipId, String role, BusinessResponse business) {
	}

	public record BusinessResponse(UUID id, String brandName, String displayName, String industry, String phone,
			String logoUrl, String primaryColor) {
	}

	public record BranchResponse(UUID id, UUID businessId, String code, String name, String address, String hotline,
			String status) {
	}

	public record OnboardingRequest(
			@NotBlank(message = "Vui lòng nhập tên thương hiệu.") @Size(max = 120,
					message = "Tên thương hiệu tối đa 120 ký tự.") String brandName,
			@Size(max = 120, message = "Tên cơ sở / chi nhánh tối đa 120 ký tự.") String branchName,
			@NotBlank(message = "Vui lòng chọn ngành nghề.") @Size(max = 60) String industry,
			@Pattern(regexp = "^(\\+84|0)[0-9]{9,10}$",
					message = "Số điện thoại không hợp lệ (ví dụ 0901234567).") String phone,
			@Size(max = 1000) String logoUrl,
			@Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "Mã màu phải có dạng #RRGGBB.") String primaryColor) {
	}

	public record OnboardingResponse(BusinessResponse business, BranchResponse branch) {
	}

	public record SaveBranchRequest(
			@NotBlank(message = "Vui lòng nhập mã chi nhánh.")
			@Size(max = 32, message = "Mã chi nhánh tối đa 32 ký tự.")
			@Pattern(regexp = "^(\\s*|\\s*[A-Za-z0-9_-]{2,32}\\s*)$",
					message = "Mã chi nhánh gồm 2–32 ký tự chữ không dấu, số, dấu - hoặc _.")
			String code,
			@NotBlank(message = "Vui lòng nhập tên chi nhánh.")
			@Size(max = 120, message = "Tên chi nhánh tối đa 120 ký tự.")
			String name,
			@Size(max = 300, message = "Địa chỉ tối đa 300 ký tự.")
			String address,
			@Pattern(regexp = "^(\\s*|\\s*(\\+84|0)[0-9]{9,10}\\s*)$",
					message = "Số hotline không hợp lệ (ví dụ 0901234567 hoặc 02838221122).")
			String hotline,
			@Pattern(regexp = "^(\\s*|\\s*(ACTIVE|INACTIVE|CLOSED)\\s*)$",
					message = "Trạng thái chi nhánh không hợp lệ (ACTIVE, INACTIVE hoặc CLOSED).")
			String status) {
	}

	public record RoleResponse(UUID id, String name, List<String> permissions) {
	}

	public record StaffMemberResponse(UUID membershipId, UUID userId, String email, String fullName, String staffCode,
			String role, String status, List<UUID> branchIds, List<String> branchNames) {
	}

	public record AddStaffRequest(
			@NotBlank(message = "Vui lòng nhập email nhân sự.")
			@Email(message = "Email không hợp lệ.")
			@Size(max = 255, message = "Email tối đa 255 ký tự.")
			String email,
			@NotBlank(message = "Vui lòng chọn vai trò.")
			String role,
			List<UUID> branchIds,
			@Size(max = 50, message = "Mã nhân sự tối đa 50 ký tự.")
			String staffCode) {
	}

	public record UpdateStaffRequest(
			@NotBlank(message = "Vui lòng chọn vai trò.")
			String role,
			@NotBlank(message = "Vui lòng chọn trạng thái.")
			@Pattern(regexp = "^\\s*(ACTIVE|INACTIVE)\\s*$",
					message = "Trạng thái nhân sự chỉ chấp nhận ACTIVE hoặc INACTIVE.")
			String status,
			List<UUID> branchIds,
			@Size(max = 50, message = "Mã nhân sự tối đa 50 ký tự.")
			String staffCode) {
	}

	/** SCRUM-624 (E7.3): lời mời nhân sự qua email dành cho người chưa có tài khoản. */
	public record StaffInvitationResponse(UUID id, UUID businessId, String email, String role, String staffCode,
			String status, List<UUID> branchIds, List<String> branchNames, boolean emailSent,
			OffsetDateTime createdAt) {
	}

}
