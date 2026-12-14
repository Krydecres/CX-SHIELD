package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

class MfaEnforcementInterceptorTest {

	@AfterEach
	void clearContext() {
		SecurityContextHolder.clearContext();
	}

	private static Jwt jwt(String aal) {
		return Jwt.withTokenValue("token")
			.header("alg", "none")
			.subject(UUID.randomUUID().toString())
			.claim("aal", aal)
			.build();
	}

	private static void authenticate(Jwt jwt) {
		SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
	}

	@Test
	void aal1WithTwoFactorEnabledIsBlocked() throws Exception {
		AccountSecurityService service = mock(AccountSecurityService.class);
		when(service.isTwoFactorSatisfied(any(UUID.class), anyString())).thenReturn(false);
		authenticate(jwt("aal1"));

		MockHttpServletResponse response = new MockHttpServletResponse();
		boolean allowed = new MfaEnforcementInterceptor(service)
			.preHandle(new MockHttpServletRequest(), response, new Object());

		assertThat(allowed).isFalse();
		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getContentAsString()).contains("MFA_REQUIRED");
	}

	@Test
	void aal2IsAllowed() throws Exception {
		AccountSecurityService service = mock(AccountSecurityService.class);
		when(service.isTwoFactorSatisfied(any(UUID.class), anyString())).thenReturn(true);
		authenticate(jwt("aal2"));

		MockHttpServletResponse response = new MockHttpServletResponse();
		boolean allowed = new MfaEnforcementInterceptor(service)
			.preHandle(new MockHttpServletRequest(), response, new Object());

		assertThat(allowed).isTrue();
		assertThat(response.getStatus()).isEqualTo(200);
	}

	@Test
	void checkFailureIsFailClosed() throws Exception {
		AccountSecurityService service = mock(AccountSecurityService.class);
		when(service.isTwoFactorSatisfied(any(UUID.class), anyString()))
			.thenThrow(new IllegalStateException("db down"));
		authenticate(jwt("aal1"));

		MockHttpServletResponse response = new MockHttpServletResponse();
		boolean allowed = new MfaEnforcementInterceptor(service)
			.preHandle(new MockHttpServletRequest(), response, new Object());

		assertThat(allowed).isFalse();
		assertThat(response.getStatus()).isEqualTo(503);
		assertThat(response.getContentAsString()).contains("MFA_CHECK_UNAVAILABLE");
	}
}
