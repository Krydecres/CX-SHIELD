package com.cxshield.backend.platform;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.entity.Branch;
import com.cxshield.backend.repository.BranchRepository;
import com.cxshield.backend.security.AccountRecoveryService;
import com.cxshield.backend.security.AccountSecurityService;
import com.cxshield.backend.security.PasswordChangeService;
import com.cxshield.backend.security.PasswordPolicyService;
import com.cxshield.backend.support.PlatformAdminRepository;

/**
 * SCRUM-588 — khoá hành vi phân quyền ở tầng HTTP cho các controller vận hành nền tảng
 * và đổi mật khẩu: thiếu token là 401, không phải PLATFORM_ADMIN là 403, dữ liệu sai là 400.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PlatformControllersSecurityTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private TenantAdminService tenantAdminService;

	@MockitoBean
	private FeatureFlagService featureFlagService;

	@MockitoBean
	private SupportAccessService supportAccessService;

	@MockitoBean
	private SaasMetricsService saasMetricsService;

	@MockitoBean
	private AccountSecurityService accountSecurityService;

	@MockitoBean
	private PasswordPolicyService passwordPolicyService;

	@MockitoBean
	private PasswordChangeService passwordChangeService;

	@MockitoBean
	private AccountRecoveryService accountRecoveryService;

	@MockitoBean
	private PlatformAdminRepository platformAdminRepository;

	@MockitoBean
	private TenantAdminRepository tenantAdminRepository;

	@MockitoBean
	private BranchRepository branchRepository;

	private static final UUID TENANT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

	/**
	 * Hai interceptor chạy trước controller: SSO (order 1) và 2FA (order 2). Nếu để mặc định,
	 * mock trả false nên mọi request đều bị 403 vì lý do khác — test sẽ "pass" mà không hề
	 * kiểm tra tầng phân quyền thật. Cho qua mặc định, test nào cần chặn thì tự stub lại.
	 */
	@BeforeEach
	void assumePolicySatisfied() {
		lenient().when(accountSecurityService.isSsoSatisfied(any(), any(), any(), any())).thenReturn(true);
		lenient().when(accountSecurityService.isTwoFactorSatisfied(any(), any())).thenReturn(true);
	}

	@Test
	@DisplayName("D6-10: chưa đăng nhập không xem được danh sách cơ sở")
	void tenantsRequiresAuthentication() throws Exception {
		mockMvc.perform(get("/api/v1/platform/tenants")).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("D6-12: chưa đăng nhập không xem được cờ tính năng")
	void flagsRequiresAuthentication() throws Exception {
		mockMvc.perform(get("/api/v1/platform/feature-flags")).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("D6-12: chưa đăng nhập không mở được phiên hỗ trợ")
	void supportAccessRequiresAuthentication() throws Exception {
		mockMvc.perform(get("/api/v1/platform/support-access")).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("D6-10: tài khoản không phải PLATFORM_ADMIN nhận 403")
	void nonPlatformAdminGets403() throws Exception {
		when(tenantAdminService.list(any(), any(), any()))
			.thenThrow(new ApiException(HttpStatus.FORBIDDEN, "PLATFORM_ADMIN_REQUIRED",
					"Chỉ nhân sự vận hành nền tảng mới được xem danh sách cơ sở."));

		mockMvc
			.perform(get("/api/v1/platform/tenants").with(jwt().jwt(token -> token.subject(TENANT_ID.toString()))))
			.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("D6-12: tài khoản không phải PLATFORM_ADMIN nhận 403 khi sửa cờ")
	void nonPlatformAdminCannotTouchFlags() throws Exception {
		when(featureFlagService.list(any()))
			.thenThrow(new ApiException(HttpStatus.FORBIDDEN, "PLATFORM_ADMIN_REQUIRED",
					"Chỉ nhân sự vận hành nền tảng mới được quản lý cờ tính năng."));

		mockMvc
			.perform(get("/api/v1/platform/feature-flags").with(jwt().jwt(token -> token.subject(TENANT_ID.toString()))))
			.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("D6-01: xác thực mật khẩu hiện tại với body rỗng trả 400, không gọi nghiệp vụ")
	void verifyPasswordRejectsEmptyBody() throws Exception {
		mockMvc
			.perform(post("/api/v1/security/password/verify").with(jwt())
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
			.andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("D6-01: xác thực mật khẩu hiện tại khi chưa đăng nhập trả 401")
	void verifyPasswordRequiresAuthentication() throws Exception {
		mockMvc
			.perform(post("/api/v1/security/password/verify").contentType(MediaType.APPLICATION_JSON)
				.content("{\"password\":\"abc\"}"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("D6-12: không phải PLATFORM_ADMIN thì không mở được phiên hỗ trợ")
	void nonPlatformAdminCannotOpenSupportSession() throws Exception {
		when(supportAccessService.list(any(), any()))
			.thenThrow(new ApiException(HttpStatus.FORBIDDEN, "PLATFORM_ADMIN_REQUIRED",
					"Chỉ nhân sự vận hành nền tảng mới được mở phiên hỗ trợ."));

		mockMvc
			.perform(get("/api/v1/platform/support-access").with(jwt().jwt(token -> token.subject(TENANT_ID.toString()))))
			.andExpect(status().isForbidden());
	}

	// ---- D6-01 / AccountSecurityController (SCRUM-534) ----

	@Test
	@DisplayName("D6-03: chưa đăng nhập không xem được danh sách phiên")
	void sessionsRequireAuthentication() throws Exception {
		mockMvc.perform(get("/api/v1/security/sessions")).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("D6-03: chưa đăng nhập không thu hồi được phiên khác")
	void revokeOthersRequiresAuthentication() throws Exception {
		mockMvc.perform(post("/api/v1/security/sessions/revoke-others")).andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("D6-03: thu hồi phiên khác khi thiếu 2FA trả 403 MFA_REQUIRED")
	void revokeOthersWithoutStrongAuthIsForbidden() throws Exception {
		doThrow(new ApiException(HttpStatus.FORBIDDEN, "MFA_REQUIRED",
				"Vui lòng xác thực 2FA trước khi thực hiện thao tác bảo mật này."))
			.when(accountSecurityService)
			.revokeOtherSessions(any(), any(), any(), any());

		mockMvc
			.perform(post("/api/v1/security/sessions/revoke-others")
				.with(jwt().jwt(token -> token.subject(TENANT_ID.toString()))))
			.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("SCRUM-590: thu hồi phiên khác khi JWT thiếu session_id trả 400")
	void revokeOthersWithoutSessionIdIsBadRequest() throws Exception {
		doThrow(new ApiException(HttpStatus.BAD_REQUEST, "MISSING_SESSION_ID",
				"Không xác định được phiên đang dùng nên không thể thu hồi các phiên khác."))
			.when(accountSecurityService)
			.revokeOtherSessions(any(), any(), any(), any());

		mockMvc
			.perform(post("/api/v1/security/sessions/revoke-others")
				.with(jwt().jwt(token -> token.subject(TENANT_ID.toString()))))
			.andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("D6-02: chưa đăng nhập không xem được chính sách SSO của cơ sở")
	void ssoDomainsRequireAuthentication() throws Exception {
		mockMvc.perform(get("/api/v1/businesses/" + TENANT_ID + "/security/sso-domains"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("D6-02: không phải OWNER thì không bật được enforce SSO")
	void nonOwnerCannotEnforceSso() throws Exception {
		doThrow(new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
				"Chỉ chủ cơ sở mới được thay đổi chính sách bảo mật doanh nghiệp."))
			.when(accountSecurityService)
			.updateSsoEnforce(any(), any(), any(), any(), anyBoolean());

		mockMvc
			.perform(put("/api/v1/businesses/" + TENANT_ID + "/security/sso-enforce")
				.with(jwt().jwt(token -> token.subject(TENANT_ID.toString())))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"enforceSso\":true}"))
			.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("SCRUM-582: tài khoản bật 2FA nhưng phiên AAL1 bị interceptor chặn trước controller")
	void aal1SessionIsBlockedByMfaInterceptor() throws Exception {
		when(accountSecurityService.isTwoFactorSatisfied(any(), any())).thenReturn(false);

		mockMvc
			.perform(get("/api/v1/security/sessions").with(jwt().jwt(token -> token.subject(TENANT_ID.toString()))))
			.andExpect(status().isForbidden())
			.andExpect(content().string(containsString("trước khi tiếp tục")));
	}

	// ---- SCRUM-580: cơ sở tạm khoá phải chặn cả API chỉ có branchId trên path ----

	@Test
	@DisplayName("SCRUM-580: API /branches/{id}/complaints của cơ sở tạm khoá trả 403")
	void suspendedBusinessBlocksBranchScopedApi() throws Exception {
		UUID branchId = UUID.fromString("44444444-4444-4444-4444-444444444444");
		when(branchRepository.findById(branchId)).thenReturn(Optional.of(branchOf(branchId, TENANT_ID)));
		when(tenantAdminRepository.findBusiness(TENANT_ID)).thenReturn(Optional.of(suspendedBusiness()));

		mockMvc
			.perform(get("/api/v1/branches/" + branchId + "/complaints")
				.with(jwt().jwt(token -> token.subject(TENANT_ID.toString()))))
			.andExpect(status().isForbidden())
			.andExpect(content().string(containsString("BUSINESS_SUSPENDED")));
	}

	private static Branch branchOf(UUID branchId, UUID ownerBusinessId) {
		Branch branch = new Branch();
		branch.setId(branchId);
		branch.setBusinessId(ownerBusinessId);
		return branch;
	}

	private static TenantAdminRepository.BusinessRow suspendedBusiness() {
		return new TenantAdminRepository.BusinessRow(TENANT_ID, "Krydecres", "Krydecres Stores", "F&B", null,
				"SUSPENDED", OffsetDateTime.now());
	}

}
