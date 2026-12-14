package com.cxshield.backend.account;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Truy cập dữ liệu vai trò (roles), nhân sự (memberships) và phân quyền chi nhánh (branch_access).
 */
@Repository
public class StaffRepository {

	/** Nhân sự kèm vai trò, tài khoản và danh sách chi nhánh được phân quyền (mảng JSON). */
	private static final String STAFF_MEMBERSHIP_SELECT = """
			select m.id, m.user_id, m.business_id, m.role_id, m.staff_code, m.status, m.deleted_at,
			       (select json_build_object('name', r.name) from roles r where r.id = m.role_id) as roles,
			       (select json_build_object('id', u.id, 'email', u.email, 'full_name', u.full_name)
			          from users u where u.id = m.user_id) as users,
			       coalesce((select json_agg(json_build_object('branch_id', ba.branch_id,
			                        'branches', (select json_build_object('id', b.id, 'name', b.name,
			                                                              'deleted_at', b.deleted_at)
			                                       from branches b where b.id = ba.branch_id)))
			                   from branch_access ba where ba.membership_id = m.id), '[]'::json) as branch_access
			from memberships m
			""";

	private final Db db;

	public StaffRepository(Db db) {
		this.db = db;
	}

	public List<RoleRow> findRoles(String token, UUID businessId) {
		return db.list(db.user(token), RoleRow.class, "select id, name, permissions from roles where business_id = ?",
				businessId);
	}

	public List<StaffMembershipRow> findStaffMemberships(String token, UUID businessId) {
		return db.list(db.user(token), StaffMembershipRow.class,
				STAFF_MEMBERSHIP_SELECT + " where m.business_id = ? and m.deleted_at is null order by m.created_at",
				businessId);
	}

	public Optional<StaffMembershipRow> findMembershipById(String token, UUID businessId, UUID membershipId) {
		return db.one(db.user(token), StaffMembershipRow.class,
				STAFF_MEMBERSHIP_SELECT + " where m.id = ? and m.business_id = ? and m.deleted_at is null", membershipId,
				businessId);
	}

	public Optional<StaffMembershipRow> findMembershipByUser(String token, UUID businessId, UUID userId) {
		return db.one(db.user(token), StaffMembershipRow.class,
				STAFF_MEMBERSHIP_SELECT + " where m.business_id = ? and m.user_id = ? limit 1", businessId, userId);
	}

	public Optional<RegisteredUserRow> findRegisteredUserByEmail(String normalizedEmail) {
		if (!db.isEnabled()) {
			throw new IllegalStateException("DB_PASSWORD (kết nối JDBC) chưa được cấu hình để tra cứu tài khoản theo email.");
		}
		return db.one(db.service(), RegisteredUserRow.class,
				"select id, email, full_name from users where email = ? and deleted_at is null limit 1", normalizedEmail);
	}

	public UUID upsertStaffMembership(String token, UUID businessId, UUID membershipId, UUID userId, UUID roleId,
			String status, String staffCode, List<UUID> branchIds, boolean replaceBranches) {
		return db.value(db.user(token), UUID.class, """
				select to_json(upsert_staff_membership(p_business_id => ?, p_membership_id => ?::uuid, p_user_id => ?,
				               p_role_id => ?, p_status => ?, p_staff_code => ?, p_branch_ids => ?::uuid[],
				               p_replace_branches => ?))::text
				""", businessId, membershipId, userId, roleId, status, staffCode,
				branchIds == null ? List.of() : branchIds, replaceBranches);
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
