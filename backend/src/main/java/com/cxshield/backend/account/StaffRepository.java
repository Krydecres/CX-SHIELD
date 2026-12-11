package com.cxshield.backend.account;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.supabase.SupabaseAdminClient;
import com.cxshield.backend.supabase.SupabaseDataClient;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Truy cập dữ liệu vai trò (roles), nhân sự (memberships) và phân quyền chi nhánh (branch_access).
 */
@Repository
public class StaffRepository {

	private static final ParameterizedTypeReference<List<RoleRow>> ROLE_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<StaffMembershipRow>> STAFF_MEMBERSHIP_ROWS = new ParameterizedTypeReference<>() {
	};
	private static final ParameterizedTypeReference<List<RegisteredUserRow>> REGISTERED_USER_ROWS = new ParameterizedTypeReference<>() {
	};

	private static final String STAFF_MEMBERSHIP_COLUMNS = "id,user_id,business_id,role_id,staff_code,status,deleted_at,"
			+ "roles(name),users(id,email,full_name),branch_access(branch_id,branches(id,name,deleted_at))";

	private final SupabaseDataClient supabase;
	private final SupabaseAdminClient supabaseAdmin;

	public StaffRepository(SupabaseDataClient supabase, SupabaseAdminClient supabaseAdmin) {
		this.supabase = supabase;
		this.supabaseAdmin = supabaseAdmin;
	}

	public List<RoleRow> findRoles(String token, UUID businessId) {
		return supabase.select(token, "roles",
				Map.of("select", "id,name,permissions", "business_id", "eq." + businessId), ROLE_ROWS);
	}

	public List<StaffMembershipRow> findStaffMemberships(String token, UUID businessId) {
		return supabase.select(token, "memberships", Map.of("select", STAFF_MEMBERSHIP_COLUMNS, "business_id",
				"eq." + businessId, "deleted_at", "is.null", "order", "created_at.asc"), STAFF_MEMBERSHIP_ROWS);
	}

	public Optional<StaffMembershipRow> findMembershipById(String token, UUID businessId, UUID membershipId) {
		return supabase
			.select(token, "memberships", Map.of("select", STAFF_MEMBERSHIP_COLUMNS, "id", "eq." + membershipId,
					"business_id", "eq." + businessId, "deleted_at", "is.null"), STAFF_MEMBERSHIP_ROWS)
			.stream()
			.findFirst();
	}

	public Optional<StaffMembershipRow> findMembershipByUser(String token, UUID businessId, UUID userId) {
		return supabase
			.select(token, "memberships", Map.of("select", STAFF_MEMBERSHIP_COLUMNS, "business_id",
					"eq." + businessId, "user_id", "eq." + userId), STAFF_MEMBERSHIP_ROWS)
			.stream()
			.findFirst();
	}

	public Optional<RegisteredUserRow> findRegisteredUserByEmail(String normalizedEmail) {
		if (!supabaseAdmin.isEnabled()) {
			throw new IllegalStateException("DB_PASSWORD (kết nối JDBC) chưa được cấu hình để tra cứu tài khoản theo email.");
		}
		return supabaseAdmin
			.select("users",
					Map.of("select", "id,email,full_name", "email", "eq." + normalizedEmail, "deleted_at", "is.null"),
					REGISTERED_USER_ROWS)
			.stream()
			.findFirst();
	}

	public UUID upsertStaffMembership(String token, UUID businessId, UUID membershipId, UUID userId, UUID roleId,
			String status, String staffCode, List<UUID> branchIds, boolean replaceBranches) {
		Map<String, Object> args = new LinkedHashMap<>();
		args.put("p_business_id", businessId);
		args.put("p_membership_id", membershipId);
		args.put("p_user_id", userId);
		args.put("p_role_id", roleId);
		args.put("p_status", status);
		args.put("p_staff_code", staffCode);
		args.put("p_branch_ids", branchIds == null ? List.of() : branchIds);
		args.put("p_replace_branches", replaceBranches);
		return supabase.rpc(token, "upsert_staff_membership", args, UUID.class);
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RoleRow(UUID id, String name, List<String> permissions) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RegisteredUserRow(UUID id, String email, @JsonProperty("full_name") String fullName) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record StaffMembershipRow(UUID id, @JsonProperty("user_id") UUID userId,
			@JsonProperty("business_id") UUID businessId, @JsonProperty("role_id") UUID roleId,
			@JsonProperty("staff_code") String staffCode, String status,
			@JsonProperty("deleted_at") OffsetDateTime deletedAt, AccountRepository.RoleRef roles,
			RegisteredUserRow users, @JsonProperty("branch_access") List<BranchAccessRef> branchAccess) {

		public String roleName() {
			return roles == null ? null : roles.name();
		}

	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BranchAccessRef(@JsonProperty("branch_id") UUID branchId, BranchSummaryRef branches) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BranchSummaryRef(UUID id, String name, @JsonProperty("deleted_at") OffsetDateTime deletedAt) {
	}

}
