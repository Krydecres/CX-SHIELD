package com.cxshield.backend.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.security.SecurityFraudRepository.BlockedIpRow;
import com.cxshield.backend.security.SecurityFraudRepository.RateLimitConfigRow;

import jakarta.servlet.FilterChain;

/**
 * SCRUM-166 (E19.1): RateLimitIpBlockFilter chặn IP bị khóa (403 IP_BLOCKED),
 * giới hạn request/phút (429 RATE_LIMIT_EXCEEDED + Retry-After), fail-open khi
 * CSDL chưa cấu hình, và precedence cấu hình theo business trong service.
 */
class RateLimitIpBlockFilterTest {

	private static final String IP = "203.0.113.10";
	private static final UUID BUSINESS_ID = UUID.fromString("a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11");
	private static final Instant NOW = Instant.parse("2026-11-08T03:00:00Z");

	private SecurityFraudRepository repository;
	private SecurityFraudService service;
	private RateLimitIpBlockFilter filter;

	@BeforeEach
	void setUp() {
		repository = mock(SecurityFraudRepository.class);
		AccountRepository accounts = mock(AccountRepository.class);
		Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
		service = new SecurityFraudService(accounts, repository, clock);
		filter = new RateLimitIpBlockFilter(service, new ClientIpResolver(false));
	}

	private MockHttpServletRequest request(String path) {
		MockHttpServletRequest req = new MockHttpServletRequest("POST", path);
		req.setRemoteAddr(IP);
		return req;
	}

	private FilterChain countingChain(AtomicInteger counter) {
		return (req, res) -> counter.incrementAndGet();
	}

	@Test
	@DisplayName("SCRUM-166: IP nằm trong danh sách chặn nhận 403 IP_BLOCKED và không đi tiếp chain")
	void blockedIpReturns403() throws Exception {
		when(repository.isEnabled()).thenReturn(true);
		when(repository.findActiveBlocks()).thenReturn(List.of(new BlockedIpRow(
				UUID.randomUUID(), BUSINESS_ID, IP, "Spam",
				OffsetDateTime.ofInstant(NOW.plusSeconds(3600), ZoneOffset.UTC),
				OffsetDateTime.ofInstant(NOW.minusSeconds(60), ZoneOffset.UTC))));
		when(repository.findConfigs()).thenReturn(List.of());

		MockHttpServletResponse res = new MockHttpServletResponse();
		AtomicInteger chain = new AtomicInteger();
		filter.doFilter(request("/api/v1/public/rewards/claim"), res, countingChain(chain));

		assertEquals(403, res.getStatus());
		assertTrue(res.getContentAsString().contains("IP_BLOCKED"), res.getContentAsString());
		assertEquals(0, chain.get());
	}

	@Test
	@DisplayName("SCRUM-166: vượt hạn mức 2 request/phút nhận 429 RATE_LIMIT_EXCEEDED kèm Retry-After")
	void rateLimitExceededReturns429() throws Exception {
		when(repository.isEnabled()).thenReturn(true);
		when(repository.findActiveBlocks()).thenReturn(List.of());
		when(repository.findConfigs()).thenReturn(List.of(new RateLimitConfigRow(
				UUID.randomUUID(), null, SecurityFraudService.PUBLIC_PATTERN, 2, true)));

		AtomicInteger chain = new AtomicInteger();
		for (int i = 0; i < 2; i++) {
			MockHttpServletResponse okRes = new MockHttpServletResponse();
			filter.doFilter(request("/api/v1/public/rewards/claim"), okRes, countingChain(chain));
			assertEquals(200, okRes.getStatus());
		}
		assertEquals(2, chain.get());

		MockHttpServletResponse res = new MockHttpServletResponse();
		filter.doFilter(request("/api/v1/public/rewards/claim"), res, countingChain(chain));
		assertEquals(429, res.getStatus());
		assertTrue(res.getContentAsString().contains("RATE_LIMIT_EXCEEDED"), res.getContentAsString());
		assertTrue(res.getHeader("Retry-After") != null, "phải có header Retry-After");
		assertEquals(2, chain.get(), "request bị chặn không được đi tiếp chain");
	}

	@Test
	@DisplayName("SCRUM-166: DB chưa cấu hình (disabled) thì fail-open, request đi qua chain")
	void disabledDbPassesThrough() throws Exception {
		when(repository.isEnabled()).thenReturn(false);

		MockHttpServletResponse res = new MockHttpServletResponse();
		AtomicInteger chain = new AtomicInteger();
		for (int i = 0; i < 5; i++) {
			filter.doFilter(request("/api/v1/public/rewards/claim"), new MockHttpServletResponse(),
					countingChain(chain));
		}
		assertEquals(5, chain.get());
		assertEquals(200, res.getStatus());
	}

	@Test
	@DisplayName("SCRUM-166: resolveRateLimit ưu tiên cấu hình theo businessId hơn cấu hình toàn cục")
	void businessConfigTakesPrecedenceOverGlobal() {
		when(repository.isEnabled()).thenReturn(true);
		when(repository.findConfigs()).thenReturn(List.of(
				new RateLimitConfigRow(UUID.randomUUID(), null, SecurityFraudService.PUBLIC_PATTERN, 60, true),
				new RateLimitConfigRow(UUID.randomUUID(), BUSINESS_ID, SecurityFraudService.PUBLIC_PATTERN, 5, true)));

		SecurityFraudService.EffectiveRateLimit forBusiness =
				service.resolveRateLimit("/api/v1/public/rewards/claim", BUSINESS_ID);
		assertTrue(forBusiness.enabled());
		assertEquals(5, forBusiness.requestsPerMinute());

		SecurityFraudService.EffectiveRateLimit global =
				service.resolveRateLimit("/api/v1/public/rewards/claim", null);
		assertEquals(60, global.requestsPerMinute());
	}

	@Test
	@DisplayName("SCRUM-166: đường dẫn ngoài /public và /feedbacks không bị filter can thiệp")
	void nonPublicPathPassesThrough() throws Exception {
		when(repository.isEnabled()).thenReturn(true);
		when(repository.findActiveBlocks()).thenReturn(List.of(new BlockedIpRow(
				UUID.randomUUID(), BUSINESS_ID, IP, "Spam", null, null)));

		MockHttpServletResponse res = new MockHttpServletResponse();
		AtomicInteger chain = new AtomicInteger();
		filter.doFilter(request("/api/v1/businesses/" + BUSINESS_ID + "/rewards"), res, countingChain(chain));

		assertEquals(200, res.getStatus());
		assertEquals(1, chain.get());
	}
}
