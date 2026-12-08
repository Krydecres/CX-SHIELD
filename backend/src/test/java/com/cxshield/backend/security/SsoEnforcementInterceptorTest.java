package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class SsoEnforcementInterceptorTest {

	@Mock
	private AccountSecurityService securityService;

	@Mock
	private Jwt jwt;

	private SsoEnforcementInterceptor interceptor;
	private MockHttpServletRequest request;
	private MockHttpServletResponse response;

	@BeforeEach
	void setUp() {
		interceptor = new SsoEnforcementInterceptor(securityService);
		request = new MockHttpServletRequest("GET", "/api/v1/businesses");
		response = new MockHttpServletResponse();
		when(jwt.getSubject()).thenReturn(UUID.randomUUID().toString());
		when(jwt.getTokenValue()).thenReturn("token");
		when(jwt.getClaimAsString("email")).thenReturn("staff@nhakhoa.vn");
		when(jwt.getClaim("app_metadata")).thenReturn(Map.of("provider", "email"));
		SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void blocksRequestWhenSsoPolicyIsNotSatisfied() throws Exception {
		when(securityService.isSsoSatisfied(any(), any(), eq("staff@nhakhoa.vn"), eq("email"))).thenReturn(false);

		boolean allowed = interceptor.preHandle(request, response, new Object());

		assertThat(allowed).isFalse();
		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getContentAsString()).contains("SSO_REQUIRED");
	}

	@Test
	void allowsRequestWhenSsoPolicyIsSatisfied() throws Exception {
		when(securityService.isSsoSatisfied(any(), any(), eq("staff@nhakhoa.vn"), eq("email"))).thenReturn(true);

		boolean allowed = interceptor.preHandle(request, response, new Object());

		assertThat(allowed).isTrue();
		assertThat(response.getStatus()).isEqualTo(200);
	}

}
