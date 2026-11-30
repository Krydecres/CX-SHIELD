package com.cxshield.backend.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import com.cxshield.backend.account.dto.AccountDtos.BranchResponse;
import com.cxshield.backend.account.dto.AccountDtos.SaveBranchRequest;

class BranchControllerTest {

	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID BUSINESS_ID = UUID.randomUUID();
	private static final UUID BRANCH_ID = UUID.randomUUID();

	private BranchService branchService;
	private BranchController controller;
	private Jwt jwt;

	@BeforeEach
	void setUp() {
		branchService = mock(BranchService.class);
		controller = new BranchController(branchService);
		jwt = Jwt.withTokenValue("token").header("alg", "ES256").subject(USER_ID.toString()).build();
	}

	@Test
	void createPassesUserTokenAndBusinessId() {
		SaveBranchRequest request = new SaveBranchRequest("CN02", "Chi nhánh Q3", "10 Võ Văn Tần", "0901234567",
				"ACTIVE");
		BranchResponse expected = new BranchResponse(BRANCH_ID, BUSINESS_ID, "CN02", "Chi nhánh Q3", "10 Võ Văn Tần",
				"0901234567", "ACTIVE");
		when(branchService.createBranch("token", USER_ID, BUSINESS_ID, request)).thenReturn(expected);

		assertThat(controller.create(jwt, BUSINESS_ID, request)).isEqualTo(expected);
		verify(branchService).createBranch("token", USER_ID, BUSINESS_ID, request);
	}

	@Test
	void updatePassesUserTokenBusinessIdAndBranchId() {
		SaveBranchRequest request = new SaveBranchRequest("CN02", "Chi nhánh Q3", null, null, "INACTIVE");
		BranchResponse expected = new BranchResponse(BRANCH_ID, BUSINESS_ID, "CN02", "Chi nhánh Q3", null, null,
				"INACTIVE");
		when(branchService.updateBranch("token", USER_ID, BUSINESS_ID, BRANCH_ID, request)).thenReturn(expected);

		assertThat(controller.update(jwt, BUSINESS_ID, BRANCH_ID, request)).isEqualTo(expected);
		verify(branchService).updateBranch("token", USER_ID, BUSINESS_ID, BRANCH_ID, request);
	}

}
