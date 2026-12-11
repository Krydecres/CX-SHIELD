package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.servlet.HandlerMapping;

import com.cxshield.backend.entity.Branch;
import com.cxshield.backend.platform.TenantAdminRepository;
import com.cxshield.backend.platform.TenantAdminRepository.BusinessRow;
import com.cxshield.backend.repository.BranchRepository;

/**
 * SCRUM-580 — cơ sở bị tạm khoá phải chặn cả API chỉ có chi nhánh trên path, không chỉ
 * API có {@code businessId}.
 */
class BusinessStatusInterceptorTest {

	private final UUID businessId = UUID.randomUUID();

	private final UUID branchId = UUID.randomUUID();

	@AfterEach
	void clearContext() {
		SecurityContextHolder.clearContext();
	}

	private void authenticate() {
		Jwt jwt = Jwt.withTokenValue("token")
			.header("alg", "none")
			.subject(UUID.randomUUID().toString())
			.build();
		SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
	}

	private MockHttpServletRequest requestWithBusiness() {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE,
				Map.of("businessId", businessId.toString()));
		return request;
	}

	private MockHttpServletRequest requestWithBranch() {
		MockHttpServletRequest request = new MockHttpServletRequest("GET",
				"/api/v1/branches/" + branchId + "/complaints");
		request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE,
				Map.of("branchId", branchId.toString()));
		return request;
	}

	private TenantAdminRepository tenantWithStatus(String status) {
		TenantAdminRepository repository = mock(TenantAdminRepository.class);
		when(repository.findBusiness(businessId)).thenReturn(Optional
			.of(new BusinessRow(businessId, "Brand", "Brand", "F&B", null, status, OffsetDateTime.now())));
		return repository;
	}

	private BranchRepository branchOf(UUID ownerBusinessId) {
		BranchRepository repository = mock(BranchRepository.class);
		Branch branch = new Branch();
		branch.setId(branchId);
		branch.setBusinessId(ownerBusinessId);
		when(repository.findById(branchId)).thenReturn(Optional.of(branch));
		return repository;
	}

	@Test
	void suspendedBusinessIsBlocked() throws Exception {
		authenticate();

		MockHttpServletResponse response = new MockHttpServletResponse();
		boolean allowed = new BusinessStatusInterceptor(tenantWithStatus("SUSPENDED"), mock(BranchRepository.class))
			.preHandle(requestWithBusiness(), response, new Object());

		assertThat(allowed).isFalse();
		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getContentAsString()).contains("BUSINESS_SUSPENDED");
	}

	@Test
	void activeBusinessIsAllowed() throws Exception {
		authenticate();

		MockHttpServletResponse response = new MockHttpServletResponse();
		boolean allowed = new BusinessStatusInterceptor(tenantWithStatus("ACTIVE"), mock(BranchRepository.class))
			.preHandle(requestWithBusiness(), response, new Object());

		assertThat(allowed).isTrue();
		assertThat(response.getStatus()).isEqualTo(200);
	}

	@Test
	void requestWithoutBusinessIdIsAllowed() throws Exception {
		authenticate();

		MockHttpServletResponse response = new MockHttpServletResponse();
		boolean allowed = new BusinessStatusInterceptor(mock(TenantAdminRepository.class), mock(BranchRepository.class))
			.preHandle(new MockHttpServletRequest(), response, new Object());

		assertThat(allowed).isTrue();
	}

	// ---- SCRUM-580: API theo chi nhánh ----

	@Test
	@DisplayName("chi nhánh của cơ sở bị tạm khoá thì bị chặn")
	void branchOfSuspendedBusinessIsBlocked() throws Exception {
		authenticate();

		MockHttpServletResponse response = new MockHttpServletResponse();
		boolean allowed = new BusinessStatusInterceptor(tenantWithStatus("SUSPENDED"), branchOf(businessId))
			.preHandle(requestWithBranch(), response, new Object());

		assertThat(allowed).isFalse();
		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getContentAsString()).contains("BUSINESS_SUSPENDED");
	}

	@Test
	@DisplayName("chi nhánh của cơ sở đang hoạt động thì cho qua")
	void branchOfActiveBusinessIsAllowed() throws Exception {
		authenticate();

		MockHttpServletResponse response = new MockHttpServletResponse();
		boolean allowed = new BusinessStatusInterceptor(tenantWithStatus("ACTIVE"), branchOf(businessId))
			.preHandle(requestWithBranch(), response, new Object());

		assertThat(allowed).isTrue();
		assertThat(response.getStatus()).isEqualTo(200);
	}

	@Test
	@DisplayName("chi nhánh không tồn tại thì cho qua để tầng sau trả 404")
	void unknownBranchIsAllowed() throws Exception {
		TenantAdminRepository tenant = mock(TenantAdminRepository.class);
		BranchRepository branches = mock(BranchRepository.class);
		when(branches.findById(any())).thenReturn(Optional.empty());
		authenticate();

		boolean allowed = new BusinessStatusInterceptor(tenant, branches)
			.preHandle(requestWithBranch(), new MockHttpServletResponse(), new Object());

		assertThat(allowed).isTrue();
		verify(tenant, never()).findBusiness(any());
	}

	@Test
	@DisplayName("branchId không phải UUID thì bỏ qua, không ném lỗi")
	void malformedBranchIdIsAllowed() throws Exception {
		TenantAdminRepository tenant = mock(TenantAdminRepository.class);
		BranchRepository branches = mock(BranchRepository.class);
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/branches/not-a-uuid/complaints");
		request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("branchId", "not-a-uuid"));
		authenticate();

		boolean allowed = new BusinessStatusInterceptor(tenant, branches)
			.preHandle(request, new MockHttpServletResponse(), new Object());

		assertThat(allowed).isTrue();
		verify(branches, never()).findById(any());
	}

	@Test
	@DisplayName("có cả businessId lẫn branchId thì dùng businessId, không tra chi nhánh")
	void businessIdWinsOverBranchId() throws Exception {
		TenantAdminRepository tenant = tenantWithStatus("SUSPENDED");
		BranchRepository branches = mock(BranchRepository.class);
		MockHttpServletRequest request = new MockHttpServletRequest("GET",
				"/api/v1/businesses/" + businessId + "/branches/" + branchId + "/api-keys");
		request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE,
				Map.of("businessId", businessId.toString(), "branchId", branchId.toString()));
		authenticate();

		boolean allowed = new BusinessStatusInterceptor(tenant, branches)
			.preHandle(request, new MockHttpServletResponse(), new Object());

		assertThat(allowed).isFalse();
		verify(branches, never()).findById(any());
	}

	@Test
	@DisplayName("lỗi tra cứu chi nhánh không biến thành 403 hàng loạt")
	void branchLookupFailureFailsOpen() throws Exception {
		TenantAdminRepository tenant = mock(TenantAdminRepository.class);
		BranchRepository branches = mock(BranchRepository.class);
		when(branches.findById(any())).thenThrow(new IllegalStateException("Supabase down"));
		authenticate();

		boolean allowed = new BusinessStatusInterceptor(tenant, branches)
			.preHandle(requestWithBranch(), new MockHttpServletResponse(), new Object());

		assertThat(allowed).isTrue();
	}

}
