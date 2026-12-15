package com.cxshield.backend.account;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;

import com.cxshield.backend.db.Db;
import com.cxshield.backend.platform.SupportAccessRepository;
import com.cxshield.backend.platform.TenantAdminRepository;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Truy cập các bảng lõi của phân hệ 3: users, memberships, businesses, branches.
 */
@Repository
public class AccountRepository {

	private static final String BRANCH_SELECT = "select id, business_id, code, name, address, hotline, status, created_at "
			+ "from branches";

	private final Db db;

	/** Phiên hỗ trợ đang mở (D6-12) — null ở test cũ. */
	private final SupportAccessRepository supportAccess;

	/** Đọc thông tin cơ sở bằng service role vì nhân sự vận hành không phải thành viên. */
	private final TenantAdminRepository tenantRepository;

	public AccountRepository(Db db) {
		this(db, null, null);
	}

	@Autowired
	public AccountRepository(Db db,
			@Autowired(required = false) SupportAccessRepository supportAccess,
			@Autowired(required = false) TenantAdminRepository tenantRepository) {
		this.db = db;
		this.supportAccess = supportAccess;
		this.tenantRepository = tenantRepository;
	}

	public Optional<UserRow> findUser(String token, UUID userId) {
		return db.one(db.user(token), UserRow.class, "select id, email, full_name, auth_provider from users where id = ?",
				userId);
	}

	public List<MembershipRow> findActiveMemberships(String token, UUID userId) {
		List<MembershipRow> memberships = new ArrayList<>(db.list(db.user(token), MembershipRow.class, """
				select m.id, m.business_id, m.status,
				       (select json_build_object('name', r.name) from roles r where r.id = m.role_id) as roles,
				       (select json_build_object('id', b.id, 'brand_name', b.brand_name, 'display_name', b.display_name,
				               'industry', b.industry, 'phone', b.phone, 'logo_url', b.logo_url,
				               'primary_color', b.primary_color)
				          from businesses b where b.id = m.business_id) as businesses
				from memberships m
				where m.user_id = ? and m.status = 'ACTIVE' and m.deleted_at is null
				order by m.created_at
				""", userId));
		memberships.addAll(supportMemberships(userId, memberships));
		return memberships;
	}

	/**
	 * D6-12 — nhân sự vận hành đang có phiên hỗ trợ còn hiệu lực được coi là thành
	 * viên tạm thời của cơ sở với vai trò {@code SUPPORT}: đọc được dữ liệu, nhưng
	 * không phải OWNER/BRANCH_MANAGER nên không ghi được. Phiên hết hạn thì quyền
	 * tự mất vì mỗi lần gọi đều truy vấn lại {@code support_access_grants}.
	 */
	private List<MembershipRow> supportMemberships(UUID userId, List<MembershipRow> existing) {
		if (supportAccess == null || tenantRepository == null) {
			return List.of();
		}
		List<MembershipRow> extra = new ArrayList<>();
		for (SupportAccessRepository.GrantRow grant : supportAccess.findActiveByAdmin(userId,
				OffsetDateTime.now())) {
			boolean alreadyMember = existing.stream()
				.anyMatch(membership -> grant.businessId().equals(membership.businessId()));
			if (alreadyMember) {
				continue;
			}
			tenantRepository.findBusiness(grant.businessId())
				.ifPresent(business -> extra.add(new MembershipRow(grant.id(), business.id(), "ACTIVE",
						new RoleRef(SupportAccessRepository.SUPPORT_ROLE),
						new BusinessRow(business.id(), business.brandName(), business.displayName(),
								business.industry(), business.phone(), null, null))));
		}
		return extra;
	}

	public UUID createBusinessWithOwner(String token, String brandName, String publicSlug, String industry, String phone,
			String primaryColor) {
		return db.value(db.user(token), UUID.class, """
				select to_json(create_business_onboarding(p_brand_name => ?, p_public_slug => ?, p_industry => ?,
				                                          p_phone => ?, p_primary_color => ?))::text
				""", brandName, publicSlug, industry, phone, primaryColor);
	}

	public BusinessRow updateBusinessProfile(String token, UUID businessId, Map<String, Object> changes) {
		return db.updateColumnsReturning(db.user(token), BusinessRow.class, "businesses", changes, "id = ?", businessId)
			.stream()
			.findFirst()
			.orElseThrow(() -> new IllegalStateException("Không cập nhật được cơ sở " + businessId));
	}

	public List<BranchRow> findBranches(String token, UUID businessId) {
		return db.list(db.user(token), BranchRow.class,
				BRANCH_SELECT + " where business_id = ? and deleted_at is null order by created_at", businessId);
	}

	public Optional<BranchRow> findBranch(String token, UUID branchId) {
		return db.one(db.user(token), BranchRow.class, BRANCH_SELECT + " where id = ? and deleted_at is null", branchId);
	}

	public void createBranch(String token, UUID branchId, UUID businessId, String code, String name, String hotline) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", branchId);
		body.put("business_id", businessId);
		body.put("code", code);
		body.put("name", name);
		body.put("hotline", hotline);
		db.insert(db.user(token), "branches", body);
	}

	public void createBranch(String token, UUID branchId, UUID businessId, String code, String name, String address,
			String hotline, String status) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("id", branchId);
		body.put("business_id", businessId);
		body.put("code", code);
		body.put("name", name);
		body.put("address", address);
		body.put("hotline", hotline);
		body.put("status", status);
		db.insert(db.user(token), "branches", body);
	}

	public Optional<BranchRow> updateBranch(String token, UUID branchId, Map<String, Object> changes) {
		return db.updateColumnsReturning(db.user(token), BranchRow.class, "branches", changes,
				"id = ? and deleted_at is null", branchId)
			.stream()
			.findFirst();
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record UserRow(UUID id, String email, @JsonProperty("full_name") String fullName,
			@JsonProperty("auth_provider") String authProvider) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record MembershipRow(UUID id, @JsonProperty("business_id") UUID businessId, String status, RoleRef roles,
			BusinessRow businesses) {

		public String roleName() {
			return roles == null ? null : roles.name();
		}

	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record RoleRef(String name) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BusinessRow(UUID id, @JsonProperty("brand_name") String brandName,
			@JsonProperty("display_name") String displayName, String industry, String phone,
			@JsonProperty("logo_url") String logoUrl, @JsonProperty("primary_color") String primaryColor) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BranchRow(UUID id, @JsonProperty("business_id") UUID businessId, String code, String name,
			String address, String hotline, String status, @JsonProperty("created_at") OffsetDateTime createdAt) {
	}

}
