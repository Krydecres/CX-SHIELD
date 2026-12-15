package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.security.SecurityFraudRepository.BlockedIpRow;
import com.cxshield.backend.security.SecurityFraudRepository.RateLimitConfigRow;

/** SCRUM-166: RateLimitIpBlockFilter chặn IP (403), giới hạn tần suất (429 + Retry-After), fail-open khi DB chưa cấu hình. */
class RateLimitIpBlockFilterTest {

	private static final Instant NOW = Instant.parse("2026-12-15T00:00:00Z");
	private static final String BLOCKED_IP = "203.0.113.9";
	private static final String CLEAR_IP = "198.51.100.23";

	private SecurityFraudRepository repository;
	private RateLimitIpBlockFilter filter;

	private void setUpService(boolean enabled) {
		repository = mock(SecurityFraudRepository.class);
		when(repository.isEnabled()).thenReturn(enabled);
		SecurityFraudService service = new SecurityFraudService(
				mock(AccountRepository.class), repository,
				Clock.fixed(NOW, ZoneOffset.UTC));
		filter = new RateLimitIpBlockFilter(service, new ClientIpResolver(false));
	}

	private MockHttpServletRequest request(String method, String uri, String remoteAddr) {
		MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
		request.setRemoteAddr(remoteAddr);
		return request;
	}

	private FilterChain chainFlag(AtomicBoolean called) {
		return (req, res) -> called.set(true);
	}

	@Test
	void blockedIpGets403AndChainNotCalled() throws Exception {
		setUpService(true);
		when(repository.findActiveBlocks()).thenReturn(List.of(new BlockedIpRow(
				UUID.randomUUID(), UUID.randomUUID(), BLOCKED_IP, "spam",
				OffsetDateTime.ofInstant(NOW.plusSeconds(3600), ZoneOffset.UTC),
				OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC))));
		when(repository.findConfigs()).thenReturn(List.of());

		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicBoolean chained = new AtomicBoolean(false);
		filter.doFilter(request("POST", "/api/v1/public/rewards/claim", BLOCKED_IP), response,
				chainFlag(chained));

		assertThat(chained.get()).isFalse();
		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getContentAsString()).contains("IP_BLOCKED");
	}

	@Test
	void exceedsPerMinuteLimitGets429WithRetryAfter() throws Exception {
		setUpService(true);
		when(repository.findActiveBlocks()).thenReturn(List.of());
		when(repository.findConfigs()).thenReturn(List.of(new RateLimitConfigRow(
				UUID.randomUUID(), null, SecurityFraudService.PUBLIC_PATTERN, 2, true)));

		AtomicBoolean chained = new AtomicBoolean(false);

		MockHttpServletResponse first = new MockHttpServletResponse();
		filter.doFilter(request("POST", "/api/v1/public/rewards/claim", CLEAR_IP), first,
				chainFlag(chained));
		assertThat(first.getStatus()).isEqualTo(200);

		MockHttpServletResponse second = new MockHttpServletResponse();
		filter.doFilter(request("POST", "/api/v1/public/rewards/claim", CLEAR_IP), second,
				chainFlag(chained));
		assertThat(second.getStatus()).isEqualTo(200);

		MockHttpServletResponse third = new MockHttpServletResponse();
		filter.doFilter(request("POST", "/api/v1/public/rewards/claim", CLEAR_IP), third,
				chainFlag(chained));

		assertThat(chained.get()).isTrue();
		assertThat(third.getStatus()).isEqualTo(429);
		assertThat(third.getContentAsString()).contains("RATE_LIMIT_EXCEEDED");
		assertThat(third.getHeader("Retry-After")).isEqualTo("60");
	}

	@Test
	void passesThroughWhenDatabaseDisabled() throws Exception {
		setUpService(false);

		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicBoolean chained = new AtomicBoolean(false);
		filter.doFilter(request("POST", "/api/v1/public/rewards/claim", BLOCKED_IP), response,
				chainFlag(chained));

		assertThat(chained.get()).isTrue();
		assertThat(response.getStatus()).isEqualTo(200);
	}

	@Test
	void failsOpenWhenRepositoryThrows() throws Exception {
		setUpService(true);
		when(repository.findActiveBlocks()).thenThrow(new RuntimeException("relation does not exist"));
		when(repository.findConfigs()).thenThrow(new RuntimeException("relation does not exist"));

		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicBoolean chained = new AtomicBoolean(false);
		filter.doFilter(request("POST", "/api/v1/feedbacks/voice-upload", CLEAR_IP), response,
				chainFlag(chained));

		assertThat(chained.get()).isTrue();
		assertThat(response.getStatus()).isEqualTo(200);
	}

	@Test
	void nonTargetPathIsNotFiltered() throws Exception {
		setUpService(true);
		when(repository.findActiveBlocks()).thenReturn(List.of(new BlockedIpRow(
				UUID.randomUUID(), null, BLOCKED_IP, "spam", null,
				OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC))));

		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicBoolean chained = new AtomicBoolean(false);
		filter.doFilter(request("POST", "/api/v1/surveys/rate", BLOCKED_IP), response,
				chainFlag(chained));

		assertThat(chained.get()).isTrue();
		assertThat(response.getStatus()).isEqualTo(200);
	}

	@Test
	void businessSpecificLimitTakesPrecedenceOverGlobal() {
		setUpService(true);
		UUID businessId = UUID.randomUUID();
		when(repository.findConfigs()).thenReturn(List.of(
				new RateLimitConfigRow(UUID.randomUUID(), null,
						SecurityFraudService.PUBLIC_PATTERN, 100, true),
				new RateLimitConfigRow(UUID.randomUUID(), businessId,
						SecurityFraudService.PUBLIC_PATTERN, 5, true)));

		SecurityFraudService service = new SecurityFraudService(
				mock(AccountRepository.class), repository, Clock.fixed(NOW, ZoneOffset.UTC));

		SecurityFraudService.EffectiveRateLimit forBusiness =
				service.resolveRateLimit("/api/v1/public/rewards/claim", businessId);
		assertThat(forBusiness.requestsPerMinute()).isEqualTo(5);
		assertThat(forBusiness.enabled()).isTrue();

		SecurityFraudService.EffectiveRateLimit global =
				service.resolveRateLimit("/api/v1/public/rewards/claim", UUID.randomUUID());
		assertThat(global.requestsPerMinute()).isEqualTo(100);

		assertThat(RateLimitIpBlockFilter.parseBusinessId(
				"/api/v1/businesses/" + businessId + "/security/fraud")).isEqualTo(businessId);
		assertThat(RateLimitIpBlockFilter.parseBusinessId("/api/v1/public/rewards/claim")).isNull();
	}
}
