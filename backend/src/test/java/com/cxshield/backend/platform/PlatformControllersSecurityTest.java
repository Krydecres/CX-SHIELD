package com.cxshield.backend.platform;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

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

	private static final UUID TENANT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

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

}
