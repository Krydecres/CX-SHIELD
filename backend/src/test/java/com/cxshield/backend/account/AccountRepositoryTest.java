package com.cxshield.backend.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.account.AccountRepository.UserRow;
import com.cxshield.backend.db.Db;
import com.cxshield.backend.platform.SupportAccessRepository;
import com.cxshield.backend.platform.TenantAdminRepository;

class AccountRepositoryTest {

	private static final String TOKEN = "token";
	private static final UUID ID = UUID.randomUUID();
	private static final Db.Session USER = new Db.Session("authenticated", "{}");

	private Db db;
	private AccountRepository repository;

	@BeforeEach
	void setUp() {
		db = mock(Db.class);
		when(db.user(TOKEN)).thenReturn(USER);
		repository = new AccountRepository(db);
	}

	@Test
	void findsOnlyActiveMembershipsOfUser() {
		repository.findActiveMemberships(TOKEN, ID);

		verify(db).list(eq(USER), eq(MembershipRow.class),
				contains("where m.user_id = ? and m.status = 'ACTIVE' and m.deleted_at is null"), eq(ID));
	}

	@Test
	void findsBranchesThatAreNotDeleted() {
		repository.findBranches(TOKEN, ID);

		verify(db).list(eq(USER), eq(BranchRow.class), contains("where business_id = ? and deleted_at is null"),
				eq(ID));
	}

	@Test
	void findUserIsEmptyWhenNoRow() {
		when(db.one(eq(USER), eq(UserRow.class), anyString(), any())).thenReturn(Optional.empty());

		assertThat(repository.findUser(TOKEN, ID)).isEmpty();
	}

	@Test
	void createsBusinessThroughOnboardingFunction() {
		when(db.value(eq(USER), eq(UUID.class), anyString(), any(), any(), any(), any(), any())).thenReturn(ID);

		UUID businessId = repository.createBusinessWithOwner(TOKEN, "Maison", "maison-ab12", "Bán lẻ", null, "#1E40AF");

		assertThat(businessId).isEqualTo(ID);
		verify(db).value(eq(USER), eq(UUID.class),
				contains("create_business_onboarding(p_brand_name => ?, p_public_slug => ?, p_industry => ?"),
				eq("Maison"), eq("maison-ab12"), eq("Bán lẻ"), eq(null), eq("#1E40AF"));
	}

	@Test
	@SuppressWarnings("unchecked")
	void createsBranchWithoutReadingItBack() {
		UUID businessId = UUID.randomUUID();
		repository.createBranch(TOKEN, ID, businessId, "CN01", "Maison Q1", null);

		ArgumentCaptor<Map<String, Object>> body = ArgumentCaptor.forClass(Map.class);
		verify(db).insert(eq(USER), eq("branches"), body.capture());
		assertThat(body.getValue()).containsEntry("id", ID)
			.containsEntry("business_id", businessId)
			.containsEntry("code", "CN01");
	}

	@Test
	@SuppressWarnings("unchecked")
	void createsBranchWithAddressAndStatus() {
		UUID businessId = UUID.randomUUID();
		repository.createBranch(TOKEN, ID, businessId, "CN02", "Maison Q3", "10 Võ Văn Tần, Q3", "0901234567", "ACTIVE");

		ArgumentCaptor<Map<String, Object>> body = ArgumentCaptor.forClass(Map.class);
		verify(db).insert(eq(USER), eq("branches"), body.capture());
		assertThat(body.getValue()).containsEntry("id", ID)
			.containsEntry("business_id", businessId)
			.containsEntry("code", "CN02")
			.containsEntry("name", "Maison Q3")
			.containsEntry("address", "10 Võ Văn Tần, Q3")
			.containsEntry("hotline", "0901234567")
			.containsEntry("status", "ACTIVE");
	}

	@Test
	void updatesBranchFilteringNonDeletedRow() {
		BranchRow updated = new BranchRow(ID, UUID.randomUUID(), "CN02", "Maison Q3", "10 Võ Văn Tần", "0901234567",
				"INACTIVE", null);
		Map<String, Object> changes = Map.of("name", "Maison Q3");
		when(db.updateColumnsReturning(USER, BranchRow.class, "branches", changes, "id = ? and deleted_at is null", ID))
			.thenReturn(List.of(updated));

		Optional<BranchRow> result = repository.updateBranch(TOKEN, ID, changes);

		assertThat(result).contains(updated);
	}

	@Test
	void updateBusinessFailsWhenNoRowChanged() {
		when(db.updateColumnsReturning(eq(USER), eq(BusinessRow.class), eq("businesses"), anyMap(), anyString(), any()))
			.thenReturn(List.of());

		assertThatThrownBy(() -> repository.updateBusinessProfile(TOKEN, ID, Map.of("logo_url", "x")))
			.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void roleNameIsNullWithoutRole() {
		assertThat(new MembershipRow(ID, ID, "ACTIVE", null, null).roleName()).isNull();
		assertThat(new MembershipRow(ID, ID, "ACTIVE", new RoleRef("OWNER"), null).roleName()).isEqualTo("OWNER");
	}

	@Test
	void activeSupportGrantAddsTemporarySupportMembership() {
		UUID businessId = UUID.randomUUID();
		SupportAccessRepository supportAccess = mock(SupportAccessRepository.class);
		TenantAdminRepository tenants = mock(TenantAdminRepository.class);
		when(supportAccess.findActiveByAdmin(eq(ID), any())).thenReturn(List.of(new SupportAccessRepository.GrantRow(
				UUID.randomUUID(), ID, businessId, null, "Hỗ trợ in QR", OffsetDateTime.now().minusMinutes(5),
				OffsetDateTime.now().plusMinutes(30), null)));
		when(tenants.findBusiness(businessId))
			.thenReturn(Optional.of(new TenantAdminRepository.BusinessRow(businessId, "Maison", "Maison Coffee",
					"F&B", "0901234567", "ACTIVE", null)));
		AccountRepository withSupport = new AccountRepository(db, supportAccess, tenants);

		List<MembershipRow> memberships = withSupport.findActiveMemberships(TOKEN, ID);

		assertThat(memberships).hasSize(1);
		MembershipRow support = memberships.getFirst();
		assertThat(support.businessId()).isEqualTo(businessId);
		assertThat(support.roleName()).isEqualTo(SupportAccessRepository.SUPPORT_ROLE);
		// Vai trò SUPPORT không phải OWNER/BRANCH_MANAGER nên mọi thao tác ghi vẫn bị chặn.
		assertThat(support.roleName()).isNotIn("OWNER", "BRANCH_MANAGER");
	}

	@Test
	void expiredSupportGrantDoesNotAddMembership() {
		SupportAccessRepository supportAccess = mock(SupportAccessRepository.class);
		TenantAdminRepository tenants = mock(TenantAdminRepository.class);
		when(supportAccess.findActiveByAdmin(eq(ID), any())).thenReturn(List.of());
		AccountRepository withSupport = new AccountRepository(db, supportAccess, tenants);

		assertThat(withSupport.findActiveMemberships(TOKEN, ID)).isEmpty();
	}

}
