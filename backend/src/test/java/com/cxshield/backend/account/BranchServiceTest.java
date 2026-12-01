package com.cxshield.backend.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.account.dto.AccountDtos.BranchResponse;
import com.cxshield.backend.account.dto.AccountDtos.SaveBranchRequest;
import com.cxshield.backend.audit.AuditLogService;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.supabase.SupabaseException;

class BranchServiceTest {

	private static final String TOKEN = "token";
	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID BRANCH_ID = UUID.randomUUID();

	private AccountRepository repository;
	private AuditLogService auditLogService;
	private BranchService service;

	@BeforeEach
	void setUp() {
		repository = mock(AccountRepository.class);
		auditLogService = mock(AuditLogService.class);
		service = new BranchService(repository, auditLogService);
	}

	@Test
	void ownerCreatesBranchWithNormalizedFieldsAndDefaultActiveStatus() {
		when(repository.findActiveMemberships(TOKEN, USER_ID)).thenReturn(List.of(membership(BUSINESS_ID, "OWNER")));
		when(repository.findBranch(eq(TOKEN), any(UUID.class))).thenAnswer(inv -> Optional.of(new BranchRow(
				inv.getArgument(1), BUSINESS_ID, "CN02", "Chi nhánh Quận 3", "10 Võ Văn Tần", "0901234567", "ACTIVE",
				null)));

		BranchResponse created = service.createBranch(TOKEN, USER_ID, BUSINESS_ID,
				new SaveBranchRequest(" cn02 ", " Chi nhánh Quận 3 ", " 10 Võ Văn Tần ", " 0901234567 ", null));

		assertThat(created.businessId()).isEqualTo(BUSINESS_ID);
		assertThat(created.code()).isEqualTo("CN02");
		assertThat(created.name()).isEqualTo("Chi nhánh Quận 3");
		assertThat(created.address()).isEqualTo("10 Võ Văn Tần");
		assertThat(created.hotline()).isEqualTo("0901234567");
		assertThat(created.status()).isEqualTo("ACTIVE");

		verify(repository).createBranch(eq(TOKEN), any(UUID.class), eq(BUSINESS_ID), eq("CN02"), eq("Chi nhánh Quận 3"),
				eq("10 Võ Văn Tần"), eq("0901234567"), eq("ACTIVE"));
	}

	@Test
	void createRejectsUserFromAnotherBusiness() {
		UUID otherBusiness = UUID.randomUUID();
		when(repository.findActiveMemberships(TOKEN, USER_ID)).thenReturn(List.of(membership(otherBusiness, "OWNER")));

		assertThatThrownBy(() -> service.createBranch(TOKEN, USER_ID, BUSINESS_ID,
				new SaveBranchRequest("CN02", "Chi nhánh Q3", null, null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
				assertThat(ex.getCode()).isEqualTo("BUSINESS_NOT_FOUND");
			});
		verify(repository, never()).createBranch(any(), any(), any(), any(), any(), any(), any(), any());
	}

	@Test
	void createRejectsNonOwnerMember() {
		when(repository.findActiveMemberships(TOKEN, USER_ID))
			.thenReturn(List.of(membership(BUSINESS_ID, "BRANCH_MANAGER")));

		assertThatThrownBy(() -> service.createBranch(TOKEN, USER_ID, BUSINESS_ID,
				new SaveBranchRequest("CN02", "Chi nhánh Q3", null, null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
				assertThat(ex.getCode()).isEqualTo("FORBIDDEN");
			});
		verify(repository, never()).createBranch(any(), any(), any(), any(), any(), any(), any(), any());
	}

	@Test
	void createMapsDuplicateCodeToConflict() {
		when(repository.findActiveMemberships(TOKEN, USER_ID)).thenReturn(List.of(membership(BUSINESS_ID, "OWNER")));
		doThrow(new SupabaseException(409, SupabaseException.UNIQUE_VIOLATION, "duplicate key"))
			.when(repository)
			.createBranch(any(), any(), any(), any(), any(), any(), any(), any());

		assertThatThrownBy(() -> service.createBranch(TOKEN, USER_ID, BUSINESS_ID,
				new SaveBranchRequest("CN01", "Chi nhánh Q1", null, null, null)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
				assertThat(ex.getCode()).isEqualTo("DUPLICATE_BRANCH_CODE");
			});
	}

	@Test
	void ownerUpdatesBranchIncludingClearingOptionalFields() {
		when(repository.findActiveMemberships(TOKEN, USER_ID)).thenReturn(List.of(membership(BUSINESS_ID, "OWNER")));
		when(repository.findBranch(TOKEN, BRANCH_ID)).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "CN01", "Cũ", "Địa chỉ cũ", "0901234567", "ACTIVE", null)));
		when(repository.updateBranch(eq(TOKEN), eq(BRANCH_ID), anyMap())).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "CN01-NEW", "Mới", null, null, "INACTIVE", null)));

		BranchResponse updated = service.updateBranch(TOKEN, USER_ID, BUSINESS_ID, BRANCH_ID,
				new SaveBranchRequest(" cn01-new ", " Mới ", "   ", "", "INACTIVE"));

		assertThat(updated.code()).isEqualTo("CN01-NEW");
		assertThat(updated.name()).isEqualTo("Mới");
		assertThat(updated.address()).isNull();
		assertThat(updated.hotline()).isNull();
		assertThat(updated.status()).isEqualTo("INACTIVE");

		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> changes = ArgumentCaptor.forClass(Map.class);
		verify(repository).updateBranch(eq(TOKEN), eq(BRANCH_ID), changes.capture());
		assertThat(changes.getValue()).containsEntry("code", "CN01-NEW")
			.containsEntry("name", "Mới")
			.containsEntry("address", null)
			.containsEntry("hotline", null)
			.containsEntry("status", "INACTIVE");
	}

	@Test
	void branchManagerCanUpdateAccessibleBranchAndPreserveExistingStatusWhenOmitted() {
		when(repository.findActiveMemberships(TOKEN, USER_ID))
			.thenReturn(List.of(membership(BUSINESS_ID, "BRANCH_MANAGER")));
		when(repository.findBranch(TOKEN, BRANCH_ID)).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "CN01", "Cũ", null, null, "INACTIVE", null)));
		when(repository.updateBranch(eq(TOKEN), eq(BRANCH_ID), anyMap())).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "CN01", "Mới", "12 Lê Lợi", null, "INACTIVE", null)));

		BranchResponse updated = service.updateBranch(TOKEN, USER_ID, BUSINESS_ID, BRANCH_ID,
				new SaveBranchRequest("CN01", "Mới", "12 Lê Lợi", null, null));

		assertThat(updated.status()).isEqualTo("INACTIVE");
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> changes = ArgumentCaptor.forClass(Map.class);
		verify(repository).updateBranch(eq(TOKEN), eq(BRANCH_ID), changes.capture());
		assertThat(changes.getValue()).containsEntry("status", "INACTIVE");
	}

	@Test
	void updateRejectsStaffRole() {
		when(repository.findActiveMemberships(TOKEN, USER_ID)).thenReturn(List.of(membership(BUSINESS_ID, "CS_STAFF")));

		assertThatThrownBy(() -> service.updateBranch(TOKEN, USER_ID, BUSINESS_ID, BRANCH_ID,
				new SaveBranchRequest("CN01", "Mới", null, null, "ACTIVE")))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
				assertThat(ex.getCode()).isEqualTo("FORBIDDEN");
			});
		verify(repository, never()).updateBranch(any(), any(), anyMap());
	}

	@Test
	void updateRejectsBranchBelongingToAnotherBusiness() {
		UUID otherBusiness = UUID.randomUUID();
		when(repository.findActiveMemberships(TOKEN, USER_ID)).thenReturn(List.of(membership(BUSINESS_ID, "OWNER")));
		when(repository.findBranch(TOKEN, BRANCH_ID)).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, otherBusiness, "CN01", "Chi nhánh khác", null, null, "ACTIVE", null)));

		assertThatThrownBy(() -> service.updateBranch(TOKEN, USER_ID, BUSINESS_ID, BRANCH_ID,
				new SaveBranchRequest("CN01", "Mới", null, null, "ACTIVE")))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
				assertThat(ex.getCode()).isEqualTo("BRANCH_NOT_FOUND");
			});
		verify(repository, never()).updateBranch(any(), any(), anyMap());
	}

	@Test
	void updateThrowsForbiddenWhenRlsDeniesPatch() {
		when(repository.findActiveMemberships(TOKEN, USER_ID)).thenReturn(List.of(membership(BUSINESS_ID, "OWNER")));
		when(repository.findBranch(TOKEN, BRANCH_ID)).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "CN01", "Cũ", null, null, "ACTIVE", null)));
		when(repository.updateBranch(eq(TOKEN), eq(BRANCH_ID), anyMap())).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.updateBranch(TOKEN, USER_ID, BUSINESS_ID, BRANCH_ID,
				new SaveBranchRequest("CN01", "Mới", null, null, "ACTIVE")))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
				assertThat(ex.getCode()).isEqualTo("FORBIDDEN");
			});
	}

	@Test
	void updateMapsDuplicateCodeToConflict() {
		when(repository.findActiveMemberships(TOKEN, USER_ID)).thenReturn(List.of(membership(BUSINESS_ID, "OWNER")));
		when(repository.findBranch(TOKEN, BRANCH_ID)).thenReturn(Optional.of(
				new BranchRow(BRANCH_ID, BUSINESS_ID, "CN01", "Cũ", null, null, "ACTIVE", null)));
		when(repository.updateBranch(eq(TOKEN), eq(BRANCH_ID), anyMap()))
			.thenThrow(new SupabaseException(409, SupabaseException.UNIQUE_VIOLATION, "duplicate key"));

		assertThatThrownBy(() -> service.updateBranch(TOKEN, USER_ID, BUSINESS_ID, BRANCH_ID,
				new SaveBranchRequest("CN02", "Mới", null, null, "ACTIVE")))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
				assertThat(ex.getCode()).isEqualTo("DUPLICATE_BRANCH_CODE");
			});
	}

	private static MembershipRow membership(UUID businessId, String role) {
		return new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role), null);
	}

}
