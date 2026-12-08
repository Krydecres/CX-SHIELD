package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class RevokedSessionInterceptorTest {

	@Mock
	private SecurityRepository securityRepository;

	@Mock
	private Jwt jwt;

	private RevokedSessionInterceptor interceptor;
	private MockHttpServletRequest request;
	private MockHttpServletResponse response;

	@BeforeEach
	void setUp() {
		interceptor = new RevokedSessionInterceptor(securityRepository);
		request = new MockHttpServletRequest("GET", "/api/v1/businesses");
		response = new MockHttpServletResponse();
		SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void blocksRequestWhenSessionWasRevoked() throws Exception {
		when(jwt.getClaimAsString("session_id")).thenReturn("session-123");
		when(securityRepository.existsRevokedSession("session-123")).thenReturn(true);

		boolean allowed = interceptor.preHandle(request, response, new Object());

		assertThat(allowed).isFalse();
		assertThat(response.getStatus()).isEqualTo(401);
		assertThat(response.getContentAsString()).contains("SESSION_REVOKED");
	}

	@Test
	void allowsRequestForActiveSession() throws Exception {
		when(jwt.getClaimAsString("session_id")).thenReturn("session-123");
		when(securityRepository.existsRevokedSession("session-123")).thenReturn(false);

		boolean allowed = interceptor.preHandle(request, response, new Object());

		assertThat(allowed).isTrue();
		assertThat(response.getStatus()).isEqualTo(200);
	}

	@Test
	void skipsTokenWithoutSessionId() throws Exception {
		when(jwt.getClaimAsString("session_id")).thenReturn(null);

		boolean allowed = interceptor.preHandle(request, response, new Object());

		assertThat(allowed).isTrue();
		assertThat(response.getStatus()).isEqualTo(200);
	}

}
