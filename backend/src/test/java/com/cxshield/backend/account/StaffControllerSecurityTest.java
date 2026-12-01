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

import com.cxshield.backend.account.dto.AccountDtos.RoleResponse;
import com.cxshield.backend.account.dto.AccountDtos.StaffMemberResponse;
import com.cxshield.backend.common.ApiException;

@SpringBootTest
@AutoConfigureMockMvc
class StaffControllerSecurityTest {

	private static final UUID USER_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
	private static final UUID BUSINESS_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
	private static final UUID MEMBERSHIP_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
	private static final UUID BRANCH_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private StaffService staffService;

	@Test
	void rejectsUnauthenticatedStaffAndRoleRequests() throws Exception {
		mockMvc.perform(get("/api/v1/businesses/{businessId}/roles", BUSINESS_ID))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/v1/businesses/{businessId}/staff", BUSINESS_ID))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/v1/businesses/{businessId}/staff", BUSINESS_ID)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"staff@example.com\",\"role\":\"BRANCH_MANAGER\"}"))
			.andExpect(status().isUnauthorized());
		mockMvc.perform(put("/api/v1/businesses/{businessId}/staff/{membershipId}", BUSINESS_ID, MEMBERSHIP_ID)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"role\":\"BRANCH_MANAGER\",\"status\":\"INACTIVE\"}"))
			.andExpect(status().isUnauthorized());

		verify(staffService, never()).listRoles(any(), any(), any());
		verify(staffService, never()).listStaff(any(), any(), any());
		verify(staffService, never()).addStaff(any(), any(), any(), any());
		verify(staffService, never()).updateStaff(any(), any(), any(), any(), any());
	}

	@Test
	void listsRolesAndStaffWithJwt() throws Exception {
		when(staffService.listRoles(any(), eq(USER_ID), eq(BUSINESS_ID))).thenReturn(List.of(
				new RoleResponse(UUID.randomUUID(), "OWNER", List.of("*")),
				new RoleResponse(UUID.randomUUID(), "BRANCH_MANAGER", List.of("branch.view", "branch.edit"))));
		when(staffService.listStaff(any(), eq(USER_ID), eq(BUSINESS_ID))).thenReturn(List.of(
				new StaffMemberResponse(MEMBERSHIP_ID, USER_ID, "owner@example.com", "Chu Co So", null, "OWNER",
						"ACTIVE", List.of(), List.of())));

		mockMvc.perform(get("/api/v1/businesses/{businessId}/roles", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString()))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[0].name").value("OWNER"));

		mockMvc.perform(get("/api/v1/businesses/{businessId}/staff", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString()))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].email").value("owner@example.com"))
			.andExpect(jsonPath("$[0].status").value("ACTIVE"));
	}

	@Test
	void validatesAddAndUpdateStaffRequests() throws Exception {
		mockMvc.perform(post("/api/v1/businesses/{businessId}/staff", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"not-an-email\",\"role\":\"BRANCH_MANAGER\"}"))
			.andExpect(status().isBadRequest());

		mockMvc.perform(put("/api/v1/businesses/{businessId}/staff/{membershipId}", BUSINESS_ID, MEMBERSHIP_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"role\":\"BRANCH_MANAGER\",\"status\":\"INVITED\"}"))
			.andExpect(status().isBadRequest());

		verify(staffService, never()).addStaff(any(), any(), any(), any());
		verify(staffService, never()).updateStaff(any(), any(), any(), any(), any());
	}

	@Test
	void createsAndUpdatesStaffAndMapsForbiddenOrConflict() throws Exception {
		when(staffService.addStaff(any(), eq(USER_ID), eq(BUSINESS_ID), any())).thenReturn(
				new StaffMemberResponse(MEMBERSHIP_ID, UUID.randomUUID(), "staff@example.com", "Nguyen Van A", "NV01",
						"BRANCH_MANAGER", "ACTIVE", List.of(BRANCH_ID), List.of("Chi nhánh Q1")));
		when(staffService.updateStaff(any(), eq(USER_ID), eq(BUSINESS_ID), eq(MEMBERSHIP_ID), any()))
			.thenThrow(ApiException.conflict("LAST_OWNER_REQUIRED",
					"Không thể vô hiệu hóa hoặc hạ quyền Chủ cơ sở cuối cùng."));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/staff", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"staff@example.com\",\"role\":\"BRANCH_MANAGER\",\"branchIds\":[\"" + BRANCH_ID
						+ "\"],\"staffCode\":\"NV01\"}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.email").value("staff@example.com"))
			.andExpect(jsonPath("$.branchIds[0]").value(BRANCH_ID.toString()));

		mockMvc.perform(put("/api/v1/businesses/{businessId}/staff/{membershipId}", BUSINESS_ID, MEMBERSHIP_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"role\":\"OWNER\",\"status\":\"INACTIVE\"}"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("LAST_OWNER_REQUIRED"));

		when(staffService.addStaff(any(), eq(USER_ID), eq(BUSINESS_ID), any()))
			.thenThrow(ApiException.forbidden("Chỉ Chủ cơ sở được phép quản lý nhân sự và phân quyền."));

		mockMvc.perform(post("/api/v1/businesses/{businessId}/staff", BUSINESS_ID)
				.with(jwt().jwt(t -> t.subject(USER_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"staff@example.com\",\"role\":\"BRANCH_MANAGER\",\"branchIds\":[\"" + BRANCH_ID
						+ "\"]}"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

}
