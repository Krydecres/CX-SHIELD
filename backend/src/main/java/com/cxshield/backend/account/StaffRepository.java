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

	public boolean isDbEnabled() {
		return db.isEnabled();
	}

	public List<StaffInvitationRow> findPendingInvitations(UUID businessId) {
		if (!db.isEnabled()) {
			return List.of();
		}
		return db.list(db.service(), StaffInvitationRow.class, """
				select i.id, i.business_id, i.email, i.role_id, i.branch_ids, i.staff_code, i.status,
				       i.invited_by, i.created_at, i.accepted_at,
				       (select r.name from roles r where r.id = i.role_id) as role_name
				from staff_invitations i
				where i.business_id = ? and i.status = 'PENDING'
				order by i.created_at desc
				""", businessId);
	}

	public StaffInvitationRow savePendingInvitation(UUID businessId, String normalizedEmail, UUID roleId,
			List<UUID> branchIds, String staffCode, UUID invitedBy) {
		Optional<StaffInvitationRow> existing = db.one(db.service(), StaffInvitationRow.class, """
				select i.id, i.business_id, i.email, i.role_id, i.branch_ids, i.staff_code, i.status,
				       i.invited_by, i.created_at, i.accepted_at,
				       (select r.name from roles r where r.id = i.role_id) as role_name
				from staff_invitations i
				where i.business_id = ? and lower(i.email) = lower(?) and i.status = 'PENDING'
				limit 1
				""", businessId, normalizedEmail);
		List<UUID> safeBranches = branchIds == null ? List.of() : branchIds;
		if (existing.isPresent()) {
			Map<String, Object> values = new LinkedHashMap<>();
			values.put("role_id", roleId);
			values.put("branch_ids", safeBranches);
			values.put("staff_code", staffCode);
			values.put("invited_by", invitedBy);
			db.updateColumns(db.service(), "staff_invitations", values, "id = ?", existing.get().id());
		}
		else {
			Map<String, Object> body = new LinkedHashMap<>();
			body.put("business_id", businessId);
			body.put("email", normalizedEmail);
			body.put("role_id", roleId);
			body.put("branch_ids", safeBranches);
			body.put("staff_code", staffCode);
			body.put("status", "PENDING");
			body.put("invited_by", invitedBy);
			db.insert(db.service(), "staff_invitations", body);
		}
		return db.one(db.service(), StaffInvitationRow.class, """
				select i.id, i.business_id, i.email, i.role_id, i.branch_ids, i.staff_code, i.status,
				       i.invited_by, i.created_at, i.accepted_at,
				       (select r.name from roles r where r.id = i.role_id) as role_name
				from staff_invitations i
				where i.business_id = ? and lower(i.email) = lower(?) and i.status = 'PENDING'
				limit 1
				""", businessId, normalizedEmail).orElseThrow();
	}

	public boolean cancelPendingInvitation(UUID businessId, UUID invitationId) {
		int updated = db.update(db.service(), """
				update staff_invitations set status = 'CANCELLED'
				where id = ? and business_id = ? and status = 'PENDING'
				""", invitationId, businessId);
		return updated > 0;
	}

	public List<StaffInvitationRow> findPendingInvitationsByEmail(String normalizedEmail) {
		if (!db.isEnabled()) {
			return List.of();
		}
		return db.list(db.service(), StaffInvitationRow.class, """
				select i.id, i.business_id, i.email, i.role_id, i.branch_ids, i.staff_code, i.status,
				       i.invited_by, i.created_at, i.accepted_at,
				       (select r.name from roles r where r.id = i.role_id) as role_name
				from staff_invitations i
				where lower(i.email) = lower(?) and i.status = 'PENDING'
				order by i.created_at asc
				""", normalizedEmail);
	}

	public void acceptPendingInvitationForUser(StaffInvitationRow invitation, UUID userId) {
		Optional<StaffMembershipRow> existing = db.one(db.service(), StaffMembershipRow.class,
				STAFF_MEMBERSHIP_SELECT + " where m.business_id = ? and m.user_id = ? limit 1",
				invitation.businessId(), userId);
		UUID membershipId;
		if (existing.isPresent()) {
			membershipId = existing.get().id();
			Map<String, Object> update = new LinkedHashMap<>();
			update.put("role_id", invitation.roleId());
			update.put("status", "ACTIVE");
			update.put("deleted_at", null);
			if (invitation.staffCode() != null) {
				update.put("staff_code", invitation.staffCode());
			}
			db.updateColumns(db.service(), "memberships", update, "id = ?", membershipId);
			db.update(db.service(), "delete from branch_access where membership_id = ?", membershipId);
		}
		else {
			Map<String, Object> insert = new LinkedHashMap<>();
			insert.put("business_id", invitation.businessId());
			insert.put("user_id", userId);
			insert.put("role_id", invitation.roleId());
			insert.put("status", "ACTIVE");
			if (invitation.staffCode() != null) {
				insert.put("staff_code", invitation.staffCode());
			}
			UUID createdId = db.one(db.service(), IdRef.class, """
					insert into memberships (business_id, user_id, role_id, status, staff_code)
					values (?, ?, ?, 'ACTIVE', ?)
					returning id
					""", invitation.businessId(), userId, invitation.roleId(), invitation.staffCode())
				.map(IdRef::id)
				.orElseThrow();
			membershipId = createdId;
		}
		if (invitation.branchIds() != null) {
			for (UUID branchId : invitation.branchIds()) {
				if (branchId != null) {
					db.update(db.service(), """
							insert into branch_access (membership_id, branch_id)
							values (?, ?) on conflict do nothing
							""", membershipId, branchId);
				}
			}
		}
		db.update(db.service(), """
				update staff_invitations set status = 'ACCEPTED', accepted_at = now()
				where id = ? and status = 'PENDING'
				""", invitation.id());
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

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record StaffInvitationRow(
			UUID id,
			@JsonProperty("business_id") UUID businessId,
			String email,
			@JsonProperty("role_id") UUID roleId,
			@JsonProperty("branch_ids") List<UUID> branchIds,
			@JsonProperty("staff_code") String staffCode,
			String status,
			@JsonProperty("invited_by") UUID invitedBy,
			@JsonProperty("created_at") OffsetDateTime createdAt,
			@JsonProperty("accepted_at") OffsetDateTime acceptedAt,
			@JsonProperty("role_name") String roleName) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record IdRef(UUID id) {
	}

}
