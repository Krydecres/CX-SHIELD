package com.cxshield.backend.segment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BranchRow;
import com.cxshield.backend.common.ApiException;

/**
 * SCRUM-374: [E9.2] Kiểm thử mã nguồn danh sách khách hàng phân nhóm D4-09 (qa-wb).
 * Story cha: SCRUM-147 | Task code: SCRUM-280.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CustomerSegmentE92SourceTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private CustomerSegmentService segmentService;

	@Test
	@DisplayName("TC-01: Chặn GET /api/v1/customer-segments và /{id}/complaints khi không có JWT (HTTP 401)")
	void rejectsUnauthenticatedSegmentRequests() throws Exception {
		UUID segId = UUID.randomUUID();
		mockMvc.perform(get("/api/v1/customer-segments"))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/customer-segments/{segmentId}/complaints", segId))
			.andExpect(status().isUnauthorized());

		verify(segmentService, never()).listSegments(any(), any(), any(), any(), anyInt(), anyInt());
	}

	@Test
	@DisplayName("TC-02: Chặn thiếu branchId (400 BRANCH_ID_REQUIRED) và chi nhánh không có quyền (403 FORBIDDEN)")
	void enforcesBranchIdAndBranchAccess() {
		AccountRepository accountRepo = mock(AccountRepository.class);
		CustomerSegmentRepository segmentRepo = mock(CustomerSegmentRepository.class);
		CustomerSegmentService realService = new CustomerSegmentService(accountRepo, segmentRepo);

		assertThatThrownBy(() -> realService.listSegments("t", null, null, null, 0, 20))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(ex.getCode()).isEqualTo("BRANCH_ID_REQUIRED");
			});

		UUID branchId = UUID.randomUUID();
		when(accountRepo.findBranch("t", branchId)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> realService.listSegments("t", branchId, null, null, 0, 20))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	@DisplayName("TC-03: Tái hiện lỗi tràn số nguyên safePage * safeSize khi page = Integer.MAX_VALUE gây IndexOutOfBoundsException")
	void detectsPaginationIntegerOverflowOnHugePage() {
		UUID businessId = UUID.randomUUID();
		UUID branchId = UUID.randomUUID();
		AccountRepository accountRepo = mock(AccountRepository.class);
		CustomerSegmentRepository segmentRepo = mock(CustomerSegmentRepository.class);
		when(accountRepo.findBranch("t", branchId))
			.thenReturn(Optional.of(new BranchRow(branchId, businessId, "CN01", "Quận 1", null, null, "ACTIVE", null)));
		when(segmentRepo.findBySegment(businessId, branchId, null)).thenReturn(List.of());

		// Da fix SCRUM-558: page=Integer.MAX_VALUE khong con tran so gay IndexOutOfBoundsException
		CustomerSegmentService realService = new CustomerSegmentService(accountRepo, segmentRepo);
		var result = realService.listSegments("t", branchId, null, null, Integer.MAX_VALUE, 20);
		assertThat(result.items()).isEmpty();
	}

}
