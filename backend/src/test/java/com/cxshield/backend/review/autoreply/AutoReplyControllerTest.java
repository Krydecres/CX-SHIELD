package com.cxshield.backend.review.autoreply;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.auth.AuthUserRepository.AuthUserRow;
import com.cxshield.backend.auth.JwtTokenService;
import com.cxshield.backend.platform.TenantAdminRepository;
import com.cxshield.backend.review.autoreply.AutoReplyRepository.TemplateRow;
import com.cxshield.backend.security.AccountSecurityService;
import com.cxshield.backend.security.SecurityRepository;

/**
 * SCRUM-644 / SCRUM-292 (E12.3): Kiểm chứng xác thực JWT thật (do JwtTokenService phát hành giống
 * POST /api/v1/public/auth/login) trên cả hai endpoint /auto-reply-rules và /auto-reply-rules/templates.
 */
@SpringBootTest(properties = "JWT_SECRET=cxshield-local-dev-jwt-secret-key-please-change-in-production-32bytes")
@AutoConfigureMockMvc
class AutoReplyControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtTokenService jwtTokenService;

	@MockitoBean
	private AccountRepository accountRepository;

	@MockitoBean
	private AutoReplyRepository autoReplyRepository;

	@MockitoBean
	private AccountSecurityService accountSecurityService;

	@MockitoBean
	private SecurityRepository securityRepository;

	@MockitoBean
	private TenantAdminRepository tenantAdminRepository;

	@BeforeEach
	void setUpInterceptors() {
		when(securityRepository.existsRevokedSession(any())).thenReturn(false);
		when(accountSecurityService.isSsoSatisfied(any(), any(), any(), any())).thenReturn(true);
		when(accountSecurityService.isTwoFactorSatisfied(any(), any())).thenReturn(true);
		when(tenantAdminRepository.findBusiness(any())).thenReturn(Optional.empty());
	}

	@Test
	void templatesEndpointAcceptsValidBackendLoginJwtAndReturnsActiveTemplates() throws Exception {
		UUID userId = UUID.randomUUID();
		UUID businessId = UUID.randomUUID();
		UUID tplId = UUID.randomUUID();

		String token = jwtTokenService.issue(
				new AuthUserRow(userId, "qa.e12@example.test", "hash", null, null, null, Map.of(),
						Map.of("full_name", "QA")),
				UUID.randomUUID())
			.accessToken();

		when(accountRepository.findActiveMemberships(token, userId)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef("OWNER"), null)));
		when(autoReplyRepository.findActiveTemplates(businessId)).thenReturn(List.of(
				new TemplateRow(tplId, null, "Cảm ơn bạn đã đánh giá 5 sao!", "THANK_YOU")));

		mockMvc.perform(get("/api/v1/businesses/{businessId}/auto-reply-rules", businessId)
				.header("Authorization", "Bearer " + token))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.enabled").value(false));

		mockMvc.perform(get("/api/v1/businesses/{businessId}/auto-reply-rules/templates", businessId)
				.header("Authorization", "Bearer " + token))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data[0].id").value(tplId.toString()))
			.andExpect(jsonPath("$.data[0].usage").value("THANK_YOU"));
	}

	@Test
	void templatesEndpointRejectsMissingTokenWith401AndNonMemberWith403() throws Exception {
		UUID userId = UUID.randomUUID();
		UUID businessId = UUID.randomUUID();

		mockMvc.perform(get("/api/v1/businesses/{businessId}/auto-reply-rules/templates", businessId))
			.andExpect(status().isUnauthorized());

		String token = jwtTokenService.issue(
				new AuthUserRow(userId, "outsider@example.test", "hash", null, null, null, Map.of(), Map.of()),
				UUID.randomUUID())
			.accessToken();
		when(accountRepository.findActiveMemberships(token, userId)).thenReturn(List.of());

		mockMvc.perform(get("/api/v1/businesses/{businessId}/auto-reply-rules/templates", businessId)
				.header("Authorization", "Bearer " + token))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("BUSINESS_FORBIDDEN"));
	}
}
