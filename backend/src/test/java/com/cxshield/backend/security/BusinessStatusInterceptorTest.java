package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.servlet.HandlerMapping;

import com.cxshield.backend.platform.TenantAdminRepository;
import com.cxshield.backend.platform.TenantAdminRepository.BusinessRow;

class BusinessStatusInterceptorTest {

	private final UUID businessId = UUID.randomUUID();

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

	@Test
	void suspendedBusinessIsBlocked() throws Exception {
		TenantAdminRepository repository = mock(TenantAdminRepository.class);
		when(repository.findBusiness(businessId))
			.thenReturn(Optional.of(new BusinessRow(businessId, "Brand", "Brand", "F&B", null, "SUSPENDED",
					OffsetDateTime.now())));
		authenticate();

		MockHttpServletResponse response = new MockHttpServletResponse();
		boolean allowed = new BusinessStatusInterceptor(repository)
			.preHandle(requestWithBusiness(), response, new Object());

		assertThat(allowed).isFalse();
		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getContentAsString()).contains("BUSINESS_SUSPENDED");
	}

	@Test
	void activeBusinessIsAllowed() throws Exception {
		TenantAdminRepository repository = mock(TenantAdminRepository.class);
		when(repository.findBusiness(businessId))
			.thenReturn(Optional.of(new BusinessRow(businessId, "Brand", "Brand", "F&B", null, "ACTIVE",
					OffsetDateTime.now())));
		authenticate();

		MockHttpServletResponse response = new MockHttpServletResponse();
		boolean allowed = new BusinessStatusInterceptor(repository)
			.preHandle(requestWithBusiness(), response, new Object());

		assertThat(allowed).isTrue();
		assertThat(response.getStatus()).isEqualTo(200);
	}

	@Test
	void requestWithoutBusinessIdIsAllowed() throws Exception {
		TenantAdminRepository repository = mock(TenantAdminRepository.class);
		authenticate();

		MockHttpServletResponse response = new MockHttpServletResponse();
		boolean allowed = new BusinessStatusInterceptor(repository)
			.preHandle(new MockHttpServletRequest(), response, new Object());

		assertThat(allowed).isTrue();
	}
}
