package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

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

	private MockHttpServletRequest jsonPost(String uri, String remoteAddr, String body) {
		MockHttpServletRequest request = request("POST", uri, remoteAddr);
		request.setContent(body.getBytes(StandardCharsets.UTF_8));
		request.setContentType("application/json");
		return request;
	}

	private static BlockedIpRow block(UUID businessId, String ip) {
		return new BlockedIpRow(UUID.randomUUID(), businessId, ip, "spam", null,
				OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
	}

	private FilterChain chainFlag(AtomicBoolean called) {
		return (req, res) -> called.set(true);
	}

	@Test
	void blockedIpGets403AndChainNotCalled() throws Exception {
		setUpService(true);
		// SCRUM-615: bản ghi chặn toàn cục (business_id null) áp dụng cho mọi cơ sở.
		when(repository.findActiveBlocks()).thenReturn(List.of(new BlockedIpRow(
				UUID.randomUUID(), null, BLOCKED_IP, "spam",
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
	void nonTargetAdminPathIsNotFiltered() throws Exception {
		setUpService(true);
		when(repository.findActiveBlocks()).thenReturn(List.of(block(null, BLOCKED_IP)));

		MockHttpServletResponse response = new MockHttpServletResponse();
		AtomicBoolean chained = new AtomicBoolean(false);
		// Path quản trị (đã xác thực) không thuộc phạm vi công khai được bảo vệ.
		filter.doFilter(request("POST",
				"/api/v1/businesses/" + UUID.randomUUID() + "/security/fraud/blocked-ips", BLOCKED_IP),
				response, chainFlag(chained));

		assertThat(chained.get()).isTrue();
		assertThat(response.getStatus()).isEqualTo(200);
	}

	// ------------------------------------------------------------------
	// SCRUM-614: surveys/feedbacks không được lọt khỏi bộ lọc.
	// ------------------------------------------------------------------

	@Test
	void blockedIpCannotScanQrOfOwnBusinessButCanScanOtherBusiness() throws Exception {
		setUpService(true);
		UUID businessA = UUID.randomUUID();
		UUID businessB = UUID.randomUUID();
		when(repository.findActiveBlocks()).thenReturn(List.of(block(businessA, BLOCKED_IP)));
		when(repository.findConfigs()).thenReturn(List.of());
		when(repository.findBusinessIdByQrCode("QR-A")).thenReturn(businessA);
		when(repository.findBusinessIdByQrCode("QR-B")).thenReturn(businessB);

		MockHttpServletResponse blockedResponse = new MockHttpServletResponse();
		AtomicBoolean blockedChained = new AtomicBoolean(false);
		filter.doFilter(request("GET", "/api/v1/surveys/qr/QR-A", BLOCKED_IP), blockedResponse,
				chainFlag(blockedChained));
		assertThat(blockedChained.get()).isFalse();
		assertThat(blockedResponse.getStatus()).isEqualTo(403);
		assertThat(blockedResponse.getContentAsString()).contains("IP_BLOCKED");

		MockHttpServletResponse allowedResponse = new MockHttpServletResponse();
		AtomicBoolean allowedChained = new AtomicBoolean(false);
		filter.doFilter(request("GET", "/api/v1/surveys/qr/QR-B", BLOCKED_IP), allowedResponse,
				chainFlag(allowedChained));
		assertThat(allowedChained.get()).isTrue();
		assertThat(allowedResponse.getStatus()).isEqualTo(200);
	}

	@Test
	void globalBlockAppliesToQrOfEveryBusiness() throws Exception {
		setUpService(true);
		when(repository.findActiveBlocks()).thenReturn(List.of(block(null, BLOCKED_IP)));
		when(repository.findConfigs()).thenReturn(List.of());
		when(repository.findBusinessIdByQrCode("QR-A")).thenReturn(UUID.randomUUID());
		when(repository.findBusinessIdByQrCode("QR-B")).thenReturn(UUID.randomUUID());

		for (String uri : List.of("/api/v1/surveys/qr/QR-A", "/api/v1/surveys/qr/QR-B")) {
			MockHttpServletResponse response = new MockHttpServletResponse();
			AtomicBoolean chained = new AtomicBoolean(false);
			filter.doFilter(request("GET", uri, BLOCKED_IP), response, chainFlag(chained));
			assertThat(chained.get()).isFalse();
			assertThat(response.getStatus()).isEqualTo(403);
		}
	}

	@Test
	void blockedIpCannotSubmitRatingForSessionOfBlockedBusiness() throws Exception {
		setUpService(true);
		UUID businessA = UUID.randomUUID();
		UUID sessionA = UUID.randomUUID();
		when(repository.findActiveBlocks()).thenReturn(List.of(block(businessA, BLOCKED_IP)));
		when(repository.findConfigs()).thenReturn(List.of());
		when(repository.findBusinessIdBySessionId(sessionA)).thenReturn(businessA);
		String body = "{\"sessionId\":\"" + sessionA + "\",\"starRating\":1}";

		MockHttpServletResponse blockedResponse = new MockHttpServletResponse();
		AtomicBoolean blockedChained = new AtomicBoolean(false);
		filter.doFilter(jsonPost("/api/v1/surveys/rate", BLOCKED_IP, body), blockedResponse,
				chainFlag(blockedChained));
		assertThat(blockedChained.get()).isFalse();
		assertThat(blockedResponse.getStatus()).isEqualTo(403);
		assertThat(blockedResponse.getContentAsString()).contains("IP_BLOCKED");

		// IP sạch: request đi tiếp và controller phía sau vẫn đọc được toàn bộ body.
		MockHttpServletResponse allowedResponse = new MockHttpServletResponse();
		AtomicBoolean allowedChained = new AtomicBoolean(false);
		AtomicReference<String> seenBody = new AtomicReference<>();
		filter.doFilter(jsonPost("/api/v1/surveys/rate", CLEAR_IP, body), allowedResponse,
				(req, res) -> {
					allowedChained.set(true);
					seenBody.set(new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
				});
		assertThat(allowedChained.get()).isTrue();
		assertThat(allowedResponse.getStatus()).isEqualTo(200);
		assertThat(seenBody.get()).isEqualTo(body);
	}

	@Test
	void blockedIpCannotSubmitFeedbackWithOrWithoutTrailingSlash() throws Exception {
		setUpService(true);
		when(repository.findActiveBlocks()).thenReturn(List.of(block(null, BLOCKED_IP)));
		when(repository.findConfigs()).thenReturn(List.of());
		String body = "{\"responseId\":\"" + UUID.randomUUID() + "\",\"commentText\":\"Tệ\"}";

		for (String uri : List.of("/api/v1/feedbacks", "/api/v1/feedbacks/")) {
			MockHttpServletResponse response = new MockHttpServletResponse();
			AtomicBoolean chained = new AtomicBoolean(false);
			filter.doFilter(jsonPost(uri, BLOCKED_IP, body), response, chainFlag(chained));
			assertThat(chained.get()).as(uri).isFalse();
			assertThat(response.getStatus()).as(uri).isEqualTo(403);
			assertThat(response.getContentAsString()).contains("IP_BLOCKED");
		}
	}

	@Test
	void businessBlockScopesFeedbackByResponseBusiness() throws Exception {
		setUpService(true);
		UUID businessA = UUID.randomUUID();
		UUID businessB = UUID.randomUUID();
		UUID responseA = UUID.randomUUID();
		UUID responseB = UUID.randomUUID();
		when(repository.findActiveBlocks()).thenReturn(List.of(block(businessA, BLOCKED_IP)));
		when(repository.findConfigs()).thenReturn(List.of());
		when(repository.findBusinessIdByResponseId(responseA)).thenReturn(businessA);
		when(repository.findBusinessIdByResponseId(responseB)).thenReturn(businessB);

		MockHttpServletResponse blockedResponse = new MockHttpServletResponse();
		AtomicBoolean blockedChained = new AtomicBoolean(false);
		filter.doFilter(jsonPost("/api/v1/feedbacks", BLOCKED_IP,
				"{\"responseId\":\"" + responseA + "\",\"commentText\":\"x\"}"), blockedResponse,
				chainFlag(blockedChained));
		assertThat(blockedChained.get()).isFalse();
		assertThat(blockedResponse.getStatus()).isEqualTo(403);

		MockHttpServletResponse allowedResponse = new MockHttpServletResponse();
		AtomicBoolean allowedChained = new AtomicBoolean(false);
		filter.doFilter(jsonPost("/api/v1/feedbacks", BLOCKED_IP,
				"{\"responseId\":\"" + responseB + "\",\"commentText\":\"x\"}"), allowedResponse,
				chainFlag(allowedChained));
		assertThat(allowedChained.get()).isTrue();
		assertThat(allowedResponse.getStatus()).isEqualTo(200);
	}

	@Test
	void surveysRateLimitExceededGets429() throws Exception {
		setUpService(true);
		when(repository.findActiveBlocks()).thenReturn(List.of());
		when(repository.findConfigs()).thenReturn(List.of(new RateLimitConfigRow(
				UUID.randomUUID(), null, SecurityFraudService.SURVEYS_PATTERN, 1, true)));

		MockHttpServletResponse first = new MockHttpServletResponse();
		filter.doFilter(request("GET", "/api/v1/surveys/qr/QR-X", CLEAR_IP), first,
				chainFlag(new AtomicBoolean(false)));
		assertThat(first.getStatus()).isEqualTo(200);

		MockHttpServletResponse second = new MockHttpServletResponse();
		filter.doFilter(request("GET", "/api/v1/surveys/qr/QR-X", CLEAR_IP), second,
				chainFlag(new AtomicBoolean(false)));
		assertThat(second.getStatus()).isEqualTo(429);
		assertThat(second.getContentAsString()).contains("RATE_LIMIT_EXCEEDED");
		assertThat(second.getHeader("Retry-After")).isEqualTo("60");
	}

	@Test
	void optionsPreflightAndSwaggerAreNotFiltered() throws Exception {
		setUpService(true);
		when(repository.findActiveBlocks()).thenReturn(List.of(block(null, BLOCKED_IP)));

		MockHttpServletResponse preflight = new MockHttpServletResponse();
		AtomicBoolean preflightChained = new AtomicBoolean(false);
		filter.doFilter(request("OPTIONS", "/api/v1/surveys/qr/QR-A", BLOCKED_IP), preflight,
				chainFlag(preflightChained));
		assertThat(preflightChained.get()).isTrue();
		assertThat(preflight.getStatus()).isEqualTo(200);

		MockHttpServletResponse swagger = new MockHttpServletResponse();
		AtomicBoolean swaggerChained = new AtomicBoolean(false);
		filter.doFilter(request("GET", "/swagger-ui/index.html", BLOCKED_IP), swagger,
				chainFlag(swaggerChained));
		assertThat(swaggerChained.get()).isTrue();
		assertThat(swagger.getStatus()).isEqualTo(200);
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
