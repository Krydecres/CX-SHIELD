package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;

/** Ma trận quyền theo vai trò ở mức API. */
class RoleAccessInterceptorTest {

	private static final UUID USER = UUID.randomUUID();
	private static final UUID BUSINESS = UUID.randomUUID();

	@AfterEach
	void clear() {
		SecurityContextHolder.clearContext();
	}

	@ParameterizedTest
	@CsvSource({ "CASHIER,/api/v1/branches/b1/complaints,403", "CASHIER,/api/v1/branches/b1/complaints/f1/logs,403",
			"SERVER,/api/v1/businesses/x/staff,403", "CASHIER,/api/v1/businesses/x/branches/b1/api-keys,403",
			"CS_STAFF,/api/v1/businesses/x/branches/b1/webhooks,403", "CS_STAFF,/api/v1/branches/b1/complaints,200",
			"BRANCH_MANAGER,/api/v1/businesses/x/branches/b1/api-keys,200", "OWNER,/api/v1/businesses/x/staff,200",
			"CASHIER,/api/v1/businesses/x/rewards,200" })
	void appliesRoleMatrix(String role, String path, int expected) throws Exception {
		AccountRepository accounts = mock(AccountRepository.class);
		when(accounts.findActiveMemberships(anyString(), eq(USER)))
			.thenReturn(List.of(new MembershipRow(UUID.randomUUID(), BUSINESS, "ACTIVE", new RoleRef(role), null)));
		BusinessStatusInterceptor resolver = mock(BusinessStatusInterceptor.class);
		when(resolver.resolveBusinessId(any())).thenReturn(BUSINESS);
		SecurityContextHolder.getContext()
			.setAuthentication(new JwtAuthenticationToken(
					Jwt.withTokenValue("t").header("alg", "none").subject(USER.toString()).build()));
		MockHttpServletResponse response = new MockHttpServletResponse();

		boolean allowed = new RoleAccessInterceptor(accounts, resolver)
			.preHandle(new MockHttpServletRequest("GET", path), response, new Object());

		assertThat(response.getStatus()).isEqualTo(expected);
		assertThat(allowed).isEqualTo(expected == 200);
	}

}
