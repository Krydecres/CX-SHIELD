package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import jakarta.servlet.http.HttpServletRequest;

class ClientIpResolverTest {

	@Test
	void ignoresForwardedHeaderByDefault() {
		HttpServletRequest request = mock(HttpServletRequest.class);
		when(request.getRemoteAddr()).thenReturn("10.0.0.5");

		ClientIpResolver resolver = new ClientIpResolver(false);

		assertThat(resolver.resolve(request, "203.0.113.9, 10.0.0.1")).isEqualTo("10.0.0.5");
	}

	@Test
	void usesFirstForwardedAddressWhenProxyIsTrusted() {
		HttpServletRequest request = mock(HttpServletRequest.class);

		ClientIpResolver resolver = new ClientIpResolver(true);

		assertThat(resolver.resolve(request, "203.0.113.9, 10.0.0.1")).isEqualTo("203.0.113.9");
	}

	@Test
	void fallsBackToRemoteAddressWhenHeaderMissing() {
		HttpServletRequest request = mock(HttpServletRequest.class);
		when(request.getRemoteAddr()).thenReturn("127.0.0.1");

		ClientIpResolver resolver = new ClientIpResolver(true);

		assertThat(resolver.resolve(request, null)).isEqualTo("127.0.0.1");
	}

}
