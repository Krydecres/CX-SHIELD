package com.cxshield.backend.account;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.account.dto.AccountDtos.BranchResponse;
import com.cxshield.backend.account.dto.AccountDtos.SaveBranchRequest;
import com.cxshield.backend.common.ApiException;

@SpringBootTest
@AutoConfigureMockMvc
class BranchControllerSecurityTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID BRANCH_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AccountService accountService;

	@MockitoBean
	private BranchService branchService;

	@Test
	void rejectsUnauthenticatedBranchRequests() throws Exception {
		mockMvc.perform(get("/api/v1/businesses/{businessId}/branches", BUSINESS_ID))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/businesses/{businessId}/branches", BUSINESS_ID)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"code\":\"CN02\",\"name\":\"Q3\"}"))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(put("/api/v1/businesses/{businessId}/branches/{branchId}", BUSINESS_ID, BRANCH_ID)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"code\":\"CN02\",\"name\":\"Q3\"}"))
			.andExpect(status().isUnauthorized());

		verify(accountService, never()).getBranches(any(), any(), any());
		verify(branchService, never()).createBranch(any(), any(), any(), any());
		verify(branchService, never()).updateBranch(any(), any(), any(), any(), any());
	}

	@Test
	void listsMultipleBranchesForBusiness() throws Exception {
		when(accountService.getBranches(any(), eq(USER_ID), eq(BUSINESS_ID))).thenReturn(List.of(
				new BranchResponse(BRANCH_ID, BUSINESS_ID, "CN01", "Chi nhánh Q1", "123 Đồng Khởi", "02838221122",
						"ACTIVE"),
				new BranchResponse(UUID.randomUUID(), BUSINESS_ID, "CN02", "Chi nhánh Q3", "10 Võ Văn Tần",
						"0901234567", "INACTIVE")));

		mockMvc.perform(get("/api/v1/businesses/{businessId}/branches", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString()))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[0].code").value("CN01"))
			.andExpect(jsonPath("$[1].code").value("CN02"))
			.andExpect(jsonPath("$[1].status").value("INACTIVE"));
	}

	@Test
	void createsBranchReturns201() throws Exception {
		SaveBranchRequest expectedReq = new SaveBranchRequest("CN02", "Chi nhánh Q3", "10 Võ Văn Tần", "0901234567",
				"ACTIVE");
		when(branchService.createBranch(any(), eq(USER_ID), eq(BUSINESS_ID), eq(expectedReq))).thenReturn(
				new BranchResponse(BRANCH_ID, BUSINESS_ID, "CN02", "Chi nhánh Q3", "10 Võ Văn Tần", "0901234567",
						"ACTIVE"));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/branches", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"code":"CN02","name":"Chi nhánh Q3","address":"10 Võ Văn Tần","hotline":"0901234567","status":"ACTIVE"}
						"""))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").value(BRANCH_ID.toString()))
			.andExpect(jsonPath("$.code").value("CN02"))
			.andExpect(jsonPath("$.name").value("Chi nhánh Q3"))
			.andExpect(jsonPath("$.address").value("10 Võ Văn Tần"))
			.andExpect(jsonPath("$.hotline").value("0901234567"))
			.andExpect(jsonPath("$.status").value("ACTIVE"));
	}

	@Test
	void updatesBranchReturns200() throws Exception {
		SaveBranchRequest expectedReq = new SaveBranchRequest("CN02", "Chi nhánh Q3 mới", "20 Lê Lợi", "0901234567",
				"INACTIVE");
		when(branchService.updateBranch(any(), eq(USER_ID), eq(BUSINESS_ID), eq(BRANCH_ID), eq(expectedReq))).thenReturn(
				new BranchResponse(BRANCH_ID, BUSINESS_ID, "CN02", "Chi nhánh Q3 mới", "20 Lê Lợi", "0901234567",
						"INACTIVE"));

		mockMvc.perform(put("/api/v1/businesses/{businessId}/branches/{branchId}", BUSINESS_ID, BRANCH_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"code":"CN02","name":"Chi nhánh Q3 mới","address":"20 Lê Lợi","hotline":"0901234567","status":"INACTIVE"}
						"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Chi nhánh Q3 mới"))
			.andExpect(jsonPath("$.status").value("INACTIVE"));
	}

	@Test
	void validatesInvalidPayloadBeforeCallingService() throws Exception {
		mockMvc.perform(post("/api/v1/businesses/{businessId}/branches", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"code":" ","name":"","hotline":"123","status":"BAD"}
						"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
			.andExpect(jsonPath("$.fieldErrors.code").exists())
			.andExpect(jsonPath("$.fieldErrors.name").exists())
			.andExpect(jsonPath("$.fieldErrors.hotline").exists())
			.andExpect(jsonPath("$.fieldErrors.status").exists());

		verify(branchService, never()).createBranch(any(), any(), any(), any());
	}

	@Test
	void returnsConflictWhenDuplicateBranchCode() throws Exception {
		when(branchService.createBranch(any(), eq(USER_ID), eq(BUSINESS_ID), any()))
			.thenThrow(ApiException.conflict("DUPLICATE_BRANCH_CODE", "Mã chi nhánh \"CN01\" đã tồn tại trong cơ sở."));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/branches", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"code\":\"CN01\",\"name\":\"Chi nhánh Q1\"}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("DUPLICATE_BRANCH_CODE"));
	}

	@Test
	void returnsForbiddenWhenRoleNotAllowed() throws Exception {
		when(branchService.updateBranch(any(), eq(USER_ID), eq(BUSINESS_ID), eq(BRANCH_ID), any()))
			.thenThrow(ApiException.forbidden("Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được chỉnh sửa thông tin chi nhánh."));

		mockMvc.perform(put("/api/v1/businesses/{businessId}/branches/{branchId}", BUSINESS_ID, BRANCH_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"code\":\"CN01\",\"name\":\"Chi nhánh Q1\"}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

}
