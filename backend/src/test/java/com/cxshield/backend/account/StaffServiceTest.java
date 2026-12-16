package com.cxshield.backend.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.account.StaffRepository.BranchAccessRef;
import com.cxshield.backend.account.StaffRepository.BranchSummaryRef;
import com.cxshield.backend.account.StaffRepository.RegisteredUserRow;
import com.cxshield.backend.account.StaffRepository.RoleRow;
import com.cxshield.backend.account.StaffRepository.StaffMembershipRow;
import com.cxshield.backend.account.dto.AccountDtos.AddStaffRequest;
import com.cxshield.backend.account.dto.AccountDtos.RoleResponse;
import com.cxshield.backend.account.dto.AccountDtos.StaffMemberResponse;
import com.cxshield.backend.account.dto.AccountDtos.UpdateStaffRequest;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.db.DatabaseException;

class StaffServiceTest {

	private static final String TOKEN = "jwt-token";
	private static final UUID OWNER_USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID MEMBER_USER_ID = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
	private static final UUID TARGET_USER_ID = UUID.fromString("cccccccc-cccc-cccc-cccc-cccccccccccc");
	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID OTHER_BUSINESS_ID = UUID.fromString("99999999-9999-9999-9999-999999999999");
	private static final UUID BRANCH_1 = UUID.fromString("22222222-2222-2222-2222-222222222222");
	private static final UUID BRANCH_2 = UUID.fromString("33333333-3333-3333-3333-333333333333");
	private static final UUID OTHER_BRANCH = UUID.fromString("44444444-4444-4444-4444-444444444444");
	private static final UUID ROLE_OWNER_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");
	private static final UUID ROLE_MANAGER_ID = UUID.fromString("66666666-6666-6666-6666-666666666666");
	private static final UUID OWNER_MEMBERSHIP_ID = UUID.fromString("77777777-7777-7777-7777-777777777777");
	private static final UUID TARGET_MEMBERSHIP_ID = UUID.fromString("88888888-8888-8888-8888-888888888888");

	private AccountRepository accountRepository;
	private StaffRepository staffRepository;
	private AuditLogService auditLogService;
	private StaffService staffService;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		staffRepository = mock(StaffRepository.class);
		auditLogService = mock(AuditLogService.class);
		staffService = new StaffService(accountRepository, staffRepository, auditLogService);
	}

	@ParameterizedTest
	@ValueSource(strings = { "OWNER", "BRANCH_MANAGER", "SHIFT_MANAGER", "CS_STAFF", "CASHIER", "SERVER" })
	void listRolesAndListStaffAllowAllActiveRolesInSameBusiness(String roleName) {
		when(accountRepository.findActiveMemberships(TOKEN, MEMBER_USER_ID))
			.thenReturn(List.of(membership(BUSINESS_ID, roleName)));
		when(staffRepository.findRoles(TOKEN, BUSINESS_ID)).thenReturn(List.of(
				new RoleRow(UUID.randomUUID(), "SERVER", List.of("qr.view")),
				new RoleRow(ROLE_OWNER_ID, "OWNER", List.of("*")),
				new RoleRow(ROLE_MANAGER_ID, "BRANCH_MANAGER", List.of("branch.view", "branch.edit"))));
		when(staffRepository.findStaffMemberships(TOKEN, BUSINESS_ID)).thenReturn(List.of(
				staffRow(OWNER_MEMBERSHIP_ID, OWNER_USER_ID, "owner@example.com", "Chu Co So", null, "OWNER",
						ROLE_OWNER_ID, "ACTIVE", List.of())));

		List<RoleResponse> roles = staffService.listRoles(TOKEN, MEMBER_USER_ID, BUSINESS_ID);
		List<StaffMemberResponse> staff = staffService.listStaff(TOKEN, MEMBER_USER_ID, BUSINESS_ID);

		assertThat(roles).extracting(RoleResponse::name).containsExactly("OWNER", "BRANCH_MANAGER", "SERVER");
		assertThat(staff).hasSize(1);
	}

	@Test
	void listStaffAndRolesRejectUserFromDifferentBusiness() {
		when(accountRepository.findActiveMemberships(TOKEN, MEMBER_USER_ID))
			.thenReturn(List.of(membership(OTHER_BUSINESS_ID, "OWNER")));

		assertThatThrownBy(() -> staffService.listRoles(TOKEN, MEMBER_USER_ID, BUSINESS_ID))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
		assertThatThrownBy(() -> staffService.listStaff(TOKEN, MEMBER_USER_ID, BUSINESS_ID))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@ParameterizedTest
	@ValueSource(strings = { "BRANCH_MANAGER", "SHIFT_MANAGER", "CS_STAFF", "CASHIER", "SERVER" })
	void addAndUpdateStaffRejectNonOwnerRoles(String roleName) {
		when(accountRepository.findActiveMemberships(TOKEN, MEMBER_USER_ID))
			.thenReturn(List.of(membership(BUSINESS_ID, roleName)));

		assertThatThrownBy(() -> staffService.addStaff(TOKEN, MEMBER_USER_ID, BUSINESS_ID,
				new AddStaffRequest("staff@example.com", "CS_STAFF", List.of(BRANCH_1), null)))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

		assertThatThrownBy(() -> staffService.updateStaff(TOKEN, MEMBER_USER_ID, BUSINESS_ID, TARGET_MEMBERSHIP_ID,
				new UpdateStaffRequest("CS_STAFF", "INACTIVE", List.of(), null)))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

		verify(staffRepository, never()).upsertStaffMembership(any(), any(), any(), any(), any(), any(), any(), any(),
				anyBoolean());
	}

	@Test
	void inviteStaffCreatesPendingInvitationForUnregisteredEmail() {
		stubOwnerAndSetup();
		when(staffRepository.findRegisteredUserByEmail("invitee@example.com")).thenReturn(Optional.empty());
		UUID invitationId = UUID.randomUUID();
		when(staffRepository.savePendingInvitation(eq(BUSINESS_ID), eq("invitee@example.com"), eq(ROLE_MANAGER_ID),
				eq(List.of(BRANCH_1)), eq("NV09"), eq(OWNER_USER_ID)))
			.thenReturn(new StaffRepository.StaffInvitationRow(
					invitationId, BUSINESS_ID, "invitee@example.com", ROLE_MANAGER_ID,
					List.of(BRANCH_1), "NV09", "PENDING", OWNER_USER_ID,
					OffsetDateTime.now(), null, "BRANCH_MANAGER"));

		var res = staffService.inviteStaff(TOKEN, OWNER_USER_ID, BUSINESS_ID,
				new AddStaffRequest("Invitee@Example.com", "BRANCH_MANAGER", List.of(BRANCH_1), "NV09"));

		assertThat(res.id()).isEqualTo(invitationId);
		assertThat(res.email()).isEqualTo("invitee@example.com");
		assertThat(res.status()).isEqualTo("PENDING");
		assertThat(res.role()).isEqualTo("BRANCH_MANAGER");
		verify(auditLogService).record(eq(BUSINESS_ID), eq(OWNER_USER_ID), eq("OWNER"), eq("CREATE"),
				eq("STAFF_INVITATION"), eq(invitationId.toString()), isNull(), isNull(), any(), any());
	}

	@Test
	void addStaffRejectsUnregisteredEmail() {
		stubOwnerAndSetup();
		when(staffRepository.findRegisteredUserByEmail("missing@example.com")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> staffService.addStaff(TOKEN, OWNER_USER_ID, BUSINESS_ID,
				new AddStaffRequest("Missing@Example.com ", "BRANCH_MANAGER", List.of(BRANCH_1), null)))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> {
				ApiException apiEx = (ApiException) ex;
				assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
				assertThat(apiEx.getCode()).isEqualTo("USER_NOT_FOUND");
			});
	}

	@Test
	void addStaffRejectsDuplicateActiveMembership() {
		stubOwnerAndSetup();
		when(staffRepository.findRegisteredUserByEmail("staff@example.com"))
			.thenReturn(Optional.of(new RegisteredUserRow(TARGET_USER_ID, "staff@example.com", "Nguyen Van A")));
		when(staffRepository.findMembershipByUser(TOKEN, BUSINESS_ID, TARGET_USER_ID)).thenReturn(Optional.of(
				staffRow(TARGET_MEMBERSHIP_ID, TARGET_USER_ID, "staff@example.com", "Nguyen Van A", "NV01",
						"BRANCH_MANAGER", ROLE_MANAGER_ID, "ACTIVE", List.of(BRANCH_1))));

		assertThatThrownBy(() -> staffService.addStaff(TOKEN, OWNER_USER_ID, BUSINESS_ID,
				new AddStaffRequest("staff@example.com", "BRANCH_MANAGER", List.of(BRANCH_1), null)))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> {
				ApiException apiEx = (ApiException) ex;
				assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.CONFLICT);
				assertThat(apiEx.getCode()).isEqualTo("STAFF_ALREADY_EXISTS");
			});
	}

	@Test
	void addStaffRejectsNonOwnerWithoutBranches() {
		stubOwnerAndSetup();

		assertThatThrownBy(() -> staffService.addStaff(TOKEN, OWNER_USER_ID, BUSINESS_ID,
				new AddStaffRequest("staff@example.com", "BRANCH_MANAGER", List.of(), null)))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> {
				ApiException apiEx = (ApiException) ex;
				assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(apiEx.getCode()).isEqualTo("BRANCH_REQUIRED");
			});
	}

	@Test
	void addStaffRejectsBranchOutsideBusiness() {
		stubOwnerAndSetup();

		assertThatThrownBy(() -> staffService.addStaff(TOKEN, OWNER_USER_ID, BUSINESS_ID,
				new AddStaffRequest("staff@example.com", "BRANCH_MANAGER", List.of(OTHER_BRANCH), null)))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> {
				ApiException apiEx = (ApiException) ex;
				assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(apiEx.getCode()).isEqualTo("INVALID_BRANCH");
			});
	}

	@Test
	void addStaffCreatesMembershipAndMultipleBranchAccessAtomically() {
		stubOwnerAndSetup();
		when(staffRepository.findRegisteredUserByEmail("staff@example.com"))
			.thenReturn(Optional.of(new RegisteredUserRow(TARGET_USER_ID, "staff@example.com", "Nguyen Van A")));
		when(staffRepository.findMembershipByUser(TOKEN, BUSINESS_ID, TARGET_USER_ID)).thenReturn(Optional.empty());
		when(staffRepository.upsertStaffMembership(TOKEN, BUSINESS_ID, null, TARGET_USER_ID, ROLE_MANAGER_ID, "ACTIVE",
				"NV01", List.of(BRANCH_1, BRANCH_2), true))
			.thenReturn(TARGET_MEMBERSHIP_ID);
		when(staffRepository.findMembershipById(TOKEN, BUSINESS_ID, TARGET_MEMBERSHIP_ID))
			.thenReturn(Optional.of(staffRow(TARGET_MEMBERSHIP_ID, TARGET_USER_ID, "staff@example.com", "Nguyen Van A",
					"NV01", "BRANCH_MANAGER", ROLE_MANAGER_ID, "ACTIVE", List.of(BRANCH_1, BRANCH_2))));

		StaffMemberResponse created = staffService.addStaff(TOKEN, OWNER_USER_ID, BUSINESS_ID,
				new AddStaffRequest(" Staff@Example.com ", "BRANCH_MANAGER", List.of(BRANCH_1, BRANCH_2, BRANCH_1),
						" NV01 "));

		assertThat(created.email()).isEqualTo("staff@example.com");
		assertThat(created.role()).isEqualTo("BRANCH_MANAGER");
		assertThat(created.status()).isEqualTo("ACTIVE");
		assertThat(created.branchIds()).containsExactly(BRANCH_1, BRANCH_2);
		verify(staffRepository).upsertStaffMembership(eq(TOKEN), eq(BUSINESS_ID), isNull(), eq(TARGET_USER_ID),
				eq(ROLE_MANAGER_ID), eq("ACTIVE"), eq("NV01"), eq(List.of(BRANCH_1, BRANCH_2)), eq(true));
	}

	@Test
	void addStaffReactivatesInactiveMembershipAtomically() {
		stubOwnerAndSetup();
		when(staffRepository.findRegisteredUserByEmail("staff@example.com"))
			.thenReturn(Optional.of(new RegisteredUserRow(TARGET_USER_ID, "staff@example.com", "Nguyen Van A")));
		StaffMembershipRow inactiveExisting = staffRow(TARGET_MEMBERSHIP_ID, TARGET_USER_ID, "staff@example.com",
				"Nguyen Van A", "NV01", "BRANCH_MANAGER", ROLE_MANAGER_ID, "INACTIVE", List.of(BRANCH_1));
		when(staffRepository.findMembershipByUser(TOKEN, BUSINESS_ID, TARGET_USER_ID))
			.thenReturn(Optional.of(inactiveExisting));
		when(staffRepository.upsertStaffMembership(TOKEN, BUSINESS_ID, TARGET_MEMBERSHIP_ID, TARGET_USER_ID,
				ROLE_MANAGER_ID, "ACTIVE", "NV02", List.of(BRANCH_2), true))
			.thenReturn(TARGET_MEMBERSHIP_ID);
		when(staffRepository.findMembershipById(TOKEN, BUSINESS_ID, TARGET_MEMBERSHIP_ID))
			.thenReturn(Optional.of(staffRow(TARGET_MEMBERSHIP_ID, TARGET_USER_ID, "staff@example.com", "Nguyen Van A",
					"NV02", "BRANCH_MANAGER", ROLE_MANAGER_ID, "ACTIVE", List.of(BRANCH_2))));

		StaffMemberResponse reactivated = staffService.addStaff(TOKEN, OWNER_USER_ID, BUSINESS_ID,
				new AddStaffRequest("staff@example.com", "BRANCH_MANAGER", List.of(BRANCH_2), "NV02"));

		assertThat(reactivated.status()).isEqualTo("ACTIVE");
		assertThat(reactivated.branchIds()).containsExactly(BRANCH_2);
		verify(staffRepository).upsertStaffMembership(TOKEN, BUSINESS_ID, TARGET_MEMBERSHIP_ID, TARGET_USER_ID,
				ROLE_MANAGER_ID, "ACTIVE", "NV02", List.of(BRANCH_2), true);
	}

	@Test
	void updateStaffRejectsDeactivatingLastOwner() {
		stubOwnerAndSetup();
		StaffMembershipRow onlyOwner = staffRow(OWNER_MEMBERSHIP_ID, OWNER_USER_ID, "owner@example.com", "Chu Co So",
				null, "OWNER", ROLE_OWNER_ID, "ACTIVE", List.of());
		when(staffRepository.findMembershipById(TOKEN, BUSINESS_ID, OWNER_MEMBERSHIP_ID))
			.thenReturn(Optional.of(onlyOwner));
		when(staffRepository.findStaffMemberships(TOKEN, BUSINESS_ID)).thenReturn(List.of(onlyOwner));

		assertThatThrownBy(() -> staffService.updateStaff(TOKEN, OWNER_USER_ID, BUSINESS_ID, OWNER_MEMBERSHIP_ID,
				new UpdateStaffRequest("OWNER", "INACTIVE", List.of(), null)))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> {
				ApiException apiEx = (ApiException) ex;
				assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.CONFLICT);
				assertThat(apiEx.getCode()).isEqualTo("LAST_OWNER_REQUIRED");
			});
	}

	@Test
	void updateStaffPreservesBranchAccessWhenSettingInactive() {
		stubOwnerAndSetup();
		StaffMembershipRow activeManager = staffRow(TARGET_MEMBERSHIP_ID, TARGET_USER_ID, "staff@example.com",
				"Nguyen Van A", "NV01", "BRANCH_MANAGER", ROLE_MANAGER_ID, "ACTIVE", List.of(BRANCH_1));
		StaffMembershipRow inactiveManager = staffRow(TARGET_MEMBERSHIP_ID, TARGET_USER_ID, "staff@example.com",
				"Nguyen Van A", "NV01", "BRANCH_MANAGER", ROLE_MANAGER_ID, "INACTIVE", List.of(BRANCH_1));
		when(staffRepository.findMembershipById(TOKEN, BUSINESS_ID, TARGET_MEMBERSHIP_ID))
			.thenReturn(Optional.of(activeManager))
			.thenReturn(Optional.of(inactiveManager));
		when(staffRepository.upsertStaffMembership(TOKEN, BUSINESS_ID, TARGET_MEMBERSHIP_ID, TARGET_USER_ID,
				ROLE_MANAGER_ID, "INACTIVE", "NV01", List.of(), false))
			.thenReturn(TARGET_MEMBERSHIP_ID);

		StaffMemberResponse updated = staffService.updateStaff(TOKEN, OWNER_USER_ID, BUSINESS_ID, TARGET_MEMBERSHIP_ID,
				new UpdateStaffRequest("BRANCH_MANAGER", "INACTIVE", List.of(), null));

		assertThat(updated.status()).isEqualTo("INACTIVE");
		assertThat(updated.branchIds()).containsExactly(BRANCH_1);
		verify(staffRepository).upsertStaffMembership(TOKEN, BUSINESS_ID, TARGET_MEMBERSHIP_ID, TARGET_USER_ID,
				ROLE_MANAGER_ID, "INACTIVE", "NV01", List.of(), false);
	}

	@Test
	void updateStaffMapsDatabaseLastOwnerExceptionToConflict() {
		stubOwnerAndSetup();
		StaffMembershipRow owner1 = staffRow(OWNER_MEMBERSHIP_ID, OWNER_USER_ID, "owner1@example.com", "Owner 1", null,
				"OWNER", ROLE_OWNER_ID, "ACTIVE", List.of());
		StaffMembershipRow owner2 = staffRow(TARGET_MEMBERSHIP_ID, TARGET_USER_ID, "owner2@example.com", "Owner 2", null,
				"OWNER", ROLE_OWNER_ID, "ACTIVE", List.of());
		when(staffRepository.findMembershipById(TOKEN, BUSINESS_ID, OWNER_MEMBERSHIP_ID)).thenReturn(Optional.of(owner1));
		when(staffRepository.findStaffMemberships(TOKEN, BUSINESS_ID)).thenReturn(List.of(owner1, owner2));
		when(staffRepository.upsertStaffMembership(TOKEN, BUSINESS_ID, OWNER_MEMBERSHIP_ID, OWNER_USER_ID,
				ROLE_MANAGER_ID, "ACTIVE", null, List.of(BRANCH_1), true))
			.thenThrow(new DatabaseException(400, "P0001", "LAST_OWNER_REQUIRED: Không thể vô hiệu hóa."));

		assertThatThrownBy(() -> staffService.updateStaff(TOKEN, OWNER_USER_ID, BUSINESS_ID, OWNER_MEMBERSHIP_ID,
				new UpdateStaffRequest("BRANCH_MANAGER", "ACTIVE", List.of(BRANCH_1), null)))
			.isInstanceOf(ApiException.class)
			.satisfies(ex -> {
				ApiException apiEx = (ApiException) ex;
				assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.CONFLICT);
				assertThat(apiEx.getCode()).isEqualTo("LAST_OWNER_REQUIRED");
			});
	}

	private void stubOwnerAndSetup() {
		when(accountRepository.findActiveMemberships(TOKEN, OWNER_USER_ID))
			.thenReturn(List.of(membership(BUSINESS_ID, "OWNER")));
		when(staffRepository.findRoles(TOKEN, BUSINESS_ID)).thenReturn(List.of(
				new RoleRow(ROLE_OWNER_ID, "OWNER", List.of("*")),
				new RoleRow(ROLE_MANAGER_ID, "BRANCH_MANAGER", List.of("branch.view", "branch.edit"))));
		when(accountRepository.findBranches(TOKEN, BUSINESS_ID)).thenReturn(List.of(
				new BranchRow(BRANCH_1, BUSINESS_ID, "CN01", "Chi nhánh 1", null, null, "ACTIVE", OffsetDateTime.now()),
				new BranchRow(BRANCH_2, BUSINESS_ID, "CN02", "Chi nhánh 2", null, null, "ACTIVE", OffsetDateTime.now())));
	}

	private static MembershipRow membership(UUID businessId, String roleName) {
		return new MembershipRow(OWNER_MEMBERSHIP_ID, businessId, "ACTIVE", new RoleRef(roleName),
				new BusinessRow(businessId, "Brand", "Brand", "F&B", null, null, null));
	}

	private static StaffMembershipRow staffRow(UUID membershipId, UUID userId, String email, String fullName,
			String staffCode, String roleName, UUID roleId, String status, List<UUID> branchIds) {
		List<BranchAccessRef> access = branchIds.stream()
			.map(id -> new BranchAccessRef(id, new BranchSummaryRef(id, "Branch " + id, null)))
			.toList();
		return new StaffMembershipRow(membershipId, userId, BUSINESS_ID, roleId, staffCode, status, null,
				new RoleRef(roleName), new RegisteredUserRow(userId, email, fullName), access);
	}

}
