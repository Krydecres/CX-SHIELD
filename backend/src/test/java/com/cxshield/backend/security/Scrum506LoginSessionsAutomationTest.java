package com.cxshield.backend.security;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.common.GlobalExceptionHandler;
import com.cxshield.backend.security.dto.SecurityDtos.LoginSessionItem;

/**
 * SCRUM-506 (E32.3 qa-auto): End-to-end controller automation tests for
 * D6-03 Login Sessions & Devices endpoints.
 */
@ExtendWith(MockitoExtension.class)
class Scrum506LoginSessionsAutomationTest {

	@Mock
	private AccountRepository accountRepository;

	@Mock
	private DnsTxtVerifier dnsTxtVerifier;

	@Mock
	private PasswordPolicyService passwordPolicyService;

	@Mock
	private AccountRecoveryService accountRecoveryService;

	@Mock
	private PasswordChangeService passwordChangeService;

	private SecurityRepository securityRepository;
	private AccountSecurityService securityService;
	private MockMvc mockMvc;

	private final UUID userId = UUID.randomUUID();
	private Jwt currentJwt;

	@BeforeEach
	void setUp() {
		securityRepository = new SecurityRepository();
		securityService = new AccountSecurityService(securityRepository, accountRepository, dnsTxtVerifier, false,
				new SecureRandom(), Clock.fixed(Instant.parse("2026-12-10T09:00:00Z"), ZoneOffset.UTC));
		currentJwt = buildJwt(userId, "auth-sess-1", true, true);
		AccountSecurityController controller = new AccountSecurityController(securityService, passwordPolicyService,
				accountRecoveryService, passwordChangeService, new ClientIpResolver(true));
		mockMvc = MockMvcBuilders.standaloneSetup(controller)
			.setControllerAdvice(new GlobalExceptionHandler())
			.setCustomArgumentResolvers(new HandlerMethodArgumentResolver() {
				@Override
				public boolean supportsParameter(MethodParameter parameter) {
					return Jwt.class.isAssignableFrom(parameter.getParameterType());
				}

				@Override
				public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
						NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
					return currentJwt;
				}
			})
			.build();
	}

	private static Jwt buildJwt(UUID uid, String sessionId, boolean oauth, boolean totp) {
		List<Map<String, Object>> amr = oauth && totp
				? List.of(Map.of("method", "oauth"), Map.of("method", "totp"))
				: List.of(Map.of("method", "password"));
		return Jwt.withTokenValue("test-token-" + sessionId)
			.header("alg", "none")
			.subject(uid.toString())
			.claim("email", "owner@demo.vn")
			.claim("session_id", sessionId)
			.claim("aal", totp ? "aal2" : "aal1")
			.claim("amr", amr)
			.build();
	}

	@Test
	void tc01_registerCurrentSession_returnsDeviceIpAndDerivedMethod() throws Exception {
		mockMvc.perform(post("/api/v1/security/sessions/current")
			.header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0.0.0")
			.header("X-Forwarded-For", "113.161.10.2")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.deviceName").value("Chrome · Windows"))
			.andExpect(jsonPath("$.ipAddress").value("113.161.10.2"))
			.andExpect(jsonPath("$.loginMethod").value("GOOGLE_OAUTH_2FA"))
			.andExpect(jsonPath("$.current").value(true));
	}

	@Test
	void tc02_listSessions_returnsActiveHistoryAndAnomalyWarning() throws Exception {
		securityService.registerCurrentSession("tok", userId, "auth-sess-1", "GOOGLE_OAUTH_2FA",
				"Mozilla/5.0 (Windows NT 10.0) Chrome/131.0.0.0", "113.161.10.2", null);
		securityService.registerCurrentSession("tok", userId, "auth-sess-2", "PASSWORD",
				"Mozilla/5.0 (iPhone; CPU iPhone OS 17_0) Safari/604.1", "14.187.22.5", null);

		mockMvc.perform(get("/api/v1/security/sessions"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.activeSessions", hasSize(2)))
			.andExpect(jsonPath("$.recentHistory", hasSize(2)))
			.andExpect(jsonPath("$.anomalyWarning", containsString("113.161.10.2")))
			.andExpect(jsonPath("$.anomalyWarning", containsString("14.187.22.5")));
	}

	@Test
	void tc03_revokeSingleAndOtherSessions_enforcesSelfRevokeGuard() throws Exception {
		LoginSessionItem s1 = securityService.registerCurrentSession("tok", userId, "auth-sess-1", "PASSWORD_2FA",
				"Chrome/131", "113.161.10.2", "Laptop");
		LoginSessionItem s2 = securityService.registerCurrentSession("tok", userId, "auth-sess-2", "PASSWORD",
				"Safari/605", "14.187.22.5", "iPhone");
		securityService.registerCurrentSession("tok", userId, "auth-sess-3", "PASSWORD", "Firefox/130", "14.187.22.9",
				"Linux PC");

		// Self revoke -> 400 CANNOT_REVOKE_CURRENT
		mockMvc.perform(delete("/api/v1/security/sessions/" + s1.id()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("CANNOT_REVOKE_CURRENT"));

		// Revoke single foreign device -> 204
		mockMvc.perform(delete("/api/v1/security/sessions/" + s2.id()))
			.andExpect(status().isNoContent());

		// Revoke remaining foreign devices -> 204, leaving only current session
		mockMvc.perform(post("/api/v1/security/sessions/revoke-others"))
			.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/v1/security/sessions"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.activeSessions", hasSize(1)))
			.andExpect(jsonPath("$.activeSessions[0].id").value(s1.id().toString()))
			.andExpect(jsonPath("$.activeSessions[0].current").value(true));
	}

}
