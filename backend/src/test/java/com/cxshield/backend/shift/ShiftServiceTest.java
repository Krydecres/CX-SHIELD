package com.cxshield.backend.shift;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.common.BranchAccessGuard;
import com.cxshield.backend.shift.ShiftRepository.ShiftRow;
import com.cxshield.backend.shift.ShiftService.ShiftRequest;
import com.cxshield.backend.shift.ShiftService.ShiftResponse;

class ShiftServiceTest {

	private static final String TOKEN = "t";
	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final UUID branchId = UUID.randomUUID();

	private AccountRepository accounts;
	private ShiftRepository repository;
	private ShiftService service;
	private final List<ShiftRow> stored = new ArrayList<>();

	@BeforeEach
	void setUp() {
		accounts = mock(AccountRepository.class);
		repository = mock(ShiftRepository.class);
		service = new ShiftService(new BranchAccessGuard(accounts), repository, null);
		role("OWNER");
		when(accounts.findBranches(TOKEN, businessId)).thenReturn(
				List.of(new BranchRow(branchId, businessId, "CN01", "Q1", null, null, "ACTIVE", null)));
		when(repository.findByBranch(branchId)).thenReturn(stored);
		when(repository.insert(anyMap())).thenAnswer(inv -> {
			Map<String, Object> v = inv.getArgument(0);
			return Optional.of(new ShiftRow(UUID.randomUUID(), branchId, (String) v.get("name"),
					(String) v.get("start_time"), (String) v.get("end_time"), null, null));
		});
	}

	private void role(String role) {
		when(accounts.findActiveMemberships(TOKEN, userId))
			.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role), null)));
	}

	@Test
	void createsOvernightShiftWithNormalizedTimes() {
		ShiftResponse saved = service.create(TOKEN, userId, businessId, branchId, new ShiftRequest(" Ca đêm ", "22:00", "6:00"));

		assertThat(saved.name()).isEqualTo("Ca đêm");
		assertThat(saved.endTime()).isEqualTo("06:00");
		assertThat(saved.overnight()).isTrue();
		@SuppressWarnings("unchecked")
		ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
		verify(repository).insert(captor.capture());
		assertThat(captor.getValue()).containsEntry("branch_id", branchId).containsEntry("start_time", "22:00");
	}

	@Test
	void rejectsOverlapDuplicateNameAndBadTimes() {
		stored.add(new ShiftRow(UUID.randomUUID(), branchId, "Ca sáng", "06:00", "14:00", null, null));

		assertThatThrownBy(() -> service.create(TOKEN, userId, businessId, branchId, new ShiftRequest("Ca trưa", "12:00", "18:00")))
			.isInstanceOf(ApiException.class).hasMessageContaining("chồng giờ");
		assertThatThrownBy(() -> service.create(TOKEN, userId, businessId, branchId, new ShiftRequest("ca SÁNG", "14:00", "18:00")))
			.isInstanceOf(ApiException.class).hasMessageContaining("đã có ca");
		assertThatThrownBy(() -> service.create(TOKEN, userId, businessId, branchId, new ShiftRequest("Ca x", "9h", "18:00")))
			.isInstanceOf(ApiException.class).hasMessageContaining("HH:mm");
		assertThatThrownBy(() -> service.create(TOKEN, userId, businessId, branchId, new ShiftRequest("Ca x", "18:00", "18:00")))
			.isInstanceOf(ApiException.class).hasMessageContaining("trùng nhau");
		assertThatThrownBy(() -> service.create(TOKEN, userId, businessId, branchId, new ShiftRequest(" ", "18:00", "20:00")))
			.isInstanceOf(ApiException.class).hasMessageContaining("Tên ca");
		verify(repository, never()).insert(anyMap());
	}

	@Test
	void updateIgnoresItselfWhenCheckingOverlap() {
		UUID id = UUID.randomUUID();
		ShiftRow existing = new ShiftRow(id, branchId, "Ca sáng", "06:00", "14:00", null, null);
		stored.add(existing);
		when(repository.findById(branchId, id)).thenReturn(Optional.of(existing));

		service.update(TOKEN, userId, businessId, branchId, id, new ShiftRequest("Ca sáng", "07:00", "15:00"));

		verify(repository).update(eq(branchId), eq(id), anyMap());
	}

	@Test
	void staffCanListButNotWrite() {
		role("STAFF");

		assertThat(service.list(TOKEN, userId, businessId, branchId)).isEmpty();
		assertThatThrownBy(() -> service.create(TOKEN, userId, businessId, branchId, new ShiftRequest("Ca", "06:00", "10:00")))
			.isInstanceOf(ApiException.class).hasMessageContaining("Chỉ Chủ cơ sở");
		assertThatThrownBy(() -> service.delete(TOKEN, userId, businessId, branchId, UUID.randomUUID()))
			.isInstanceOf(ApiException.class);
		verify(repository, never()).delete(any(), any());
	}

	@Test
	void otherBranchOrUnknownShiftIsNotFound() {
		UUID foreign = UUID.randomUUID();
		assertThatThrownBy(() -> service.list(TOKEN, userId, businessId, foreign))
			.isInstanceOf(ApiException.class).hasMessageContaining("chi nhánh");
		assertThatThrownBy(() -> service.delete(TOKEN, userId, businessId, branchId, UUID.randomUUID()))
			.isInstanceOf(ApiException.class).hasMessageContaining("Không tìm thấy ca");
	}

}
