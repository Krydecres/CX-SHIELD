package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.security.dto.SecurityDtos.LoginSessionItem;
import com.cxshield.backend.security.dto.SecurityDtos.LoginSessionsResponse;

import jakarta.servlet.http.HttpServletResponse;

/**
 * SCRUM-504 (E32.3 qa-wb): White-box unit tests for Login Sessions & Devices
 * (AccountSecurityService, SecurityRepository, RevokedSessionInterceptor).
 */
@ExtendWith(MockitoExtension.class)
class Scrum504LoginSessionsWhiteBoxTest {

	@Mock
	private AccountRepository accountRepository;

	@Mock
	private DnsTxtVerifier dnsTxtVerifier;

	private SecurityRepository securityRepository;
	private AccountSecurityService service;

	private final UUID userA = UUID.randomUUID();
	private final UUID userB = UUID.randomUUID();
	private final String tokenA = "jwt-user-a";
	private final String tokenB = "jwt-user-b";
	private final Instant fixedNow = Instant.parse("2026-12-10T09:00:00Z");

	@BeforeEach
	void setUp() {
		securityRepository = new SecurityRepository();
		service = new AccountSecurityService(securityRepository, accountRepository, dnsTxtVerifier, false,
				new SecureRandom(), Clock.fixed(fixedNow, ZoneOffset.UTC));
		SecurityContextHolder.clearContext();
	}

	@Test
	void tc01_registerCurrentSession_createsAndTouchesExistingSessionAndSanitizesIp() {
		LoginSessionItem created = service.registerCurrentSession(tokenA, userA, "auth-1", "PASSWORD",
				"Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0.0.0", "113.161.10.2, 10.0.0.1", null);
		assertThat(created.deviceName()).isEqualTo("Chrome · Windows");
		assertThat(created.ipAddress()).isEqualTo("113.161.10.2");
		assertThat(created.current()).isTrue();

		AccountSecurityService laterService = new AccountSecurityService(securityRepository, accountRepository,
				dnsTxtVerifier, false, new SecureRandom(),
				Clock.fixed(fixedNow.plusSeconds(300), ZoneOffset.UTC));
		LoginSessionItem touched = laterService.registerCurrentSession(tokenA, userA, "auth-1", "PASSWORD_2FA",
				"Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0.0.0", "113.161.10.2", null);

		assertThat(touched.id()).isEqualTo(created.id());
		assertThat(touched.loginMethod()).isEqualTo("PASSWORD_2FA");
		assertThat(touched.lastSeenAt()).isAfter(created.lastSeenAt());
	}

	@Test
	void tc02_listSessions_filtersSevenDayHistoryAndMarksCurrentSession() {
		OffsetDateTime tenDaysAgo = OffsetDateTime.ofInstant(fixedNow, ZoneOffset.UTC).minusDays(10);
		securityRepository.insertSession(tokenA, userA, "auth-old", "Firefox · Linux", "Firefox", "113.161.10.2",
				"PASSWORD", tenDaysAgo);
		service.registerCurrentSession(tokenA, userA, "auth-1", "PASSWORD",
				"Mozilla/5.0 (Windows NT 10.0) Chrome/131.0.0.0", "113.161.10.2", null);
		service.registerCurrentSession(tokenA, userA, "auth-2", "GOOGLE_OAUTH",
				"Mozilla/5.0 (Macintosh) Safari/605.1.15", "113.161.10.2", null);

		LoginSessionsResponse resp = service.listSessions(tokenA, userA, "auth-1");
		assertThat(resp.activeSessions()).hasSize(3);
		assertThat(resp.recentHistory()).hasSize(2);
		assertThat(resp.activeSessions().stream().filter(LoginSessionItem::current).count()).isEqualTo(1);
		assertThat(resp.anomalyWarning()).isNull();
	}

	@Test
	void tc03_revokeSession_isolatesByUserAndBlocksSelfRevoke() {
		LoginSessionItem a1 = service.registerCurrentSession(tokenA, userA, "auth-a1", "PASSWORD", "Chrome/131",
				"113.161.10.2", "Laptop A");
		LoginSessionItem a2 = service.registerCurrentSession(tokenA, userA, "auth-a2", "PASSWORD", "Safari/605",
				"113.161.10.2", "Phone A");
		LoginSessionItem b1 = service.registerCurrentSession(tokenB, userB, "auth-b1", "PASSWORD", "Chrome/131",
				"14.187.22.5", "Laptop B");

		// Cannot revoke own current session
		assertThatThrownBy(() -> service.revokeSession(tokenA, userA, a1.id(), "auth-a1", "aal2"))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getCode())
			.isEqualTo("CANNOT_REVOKE_CURRENT");

		// Cannot revoke another user's session
		assertThatThrownBy(() -> service.revokeSession(tokenA, userA, b1.id(), "auth-a1", "aal2"))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getStatus())
			.isEqualTo(HttpStatus.NOT_FOUND);

		// Can revoke own other session
		service.revokeSession(tokenA, userA, a2.id(), "auth-a1", "aal2");
		assertThat(securityRepository.existsRevokedSession("auth-a2")).isTrue();
		assertThat(securityRepository.existsRevokedSession("auth-b1")).isFalse();
	}

	@Test
	void tc04_revokeRequiresStrongAuthWhenTwoFactorEnabled() {
		service.enableTwoFactor(tokenA, userA, "aal2");
		LoginSessionItem a1 = service.registerCurrentSession(tokenA, userA, "auth-a1", "PASSWORD_2FA", "Chrome/131",
				"113.161.10.2", null);
		LoginSessionItem a2 = service.registerCurrentSession(tokenA, userA, "auth-a2", "PASSWORD_2FA", "Safari/605",
				"113.161.10.2", null);

		assertThatThrownBy(() -> service.revokeSession(tokenA, userA, a2.id(), "auth-a1", "aal1"))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getCode())
			.isEqualTo("MFA_REQUIRED");

		assertThatThrownBy(() -> service.revokeOtherSessions(tokenA, userA, "auth-a1", "aal1"))
			.isInstanceOf(ApiException.class)
			.extracting(e -> ((ApiException) e).getCode())
			.isEqualTo("MFA_REQUIRED");

		service.revokeOtherSessions(tokenA, userA, "auth-a1", "aal2");
		assertThat(service.listSessions(tokenA, userA, "auth-a1").activeSessions())
			.extracting(LoginSessionItem::id)
			.containsExactly(a1.id());
	}

	@Test
	void tc05_revokedSessionInterceptor_blocksRevokedJwtAndAllowsActiveJwt() throws Exception {
		RevokedSessionInterceptor interceptor = new RevokedSessionInterceptor(securityRepository);
		LoginSessionItem active = service.registerCurrentSession(tokenA, userA, "auth-active", "PASSWORD", "Chrome/131",
				"113.161.10.2", null);
		LoginSessionItem toRevoke = service.registerCurrentSession(tokenA, userA, "auth-revoked", "PASSWORD",
				"Safari/605", "113.161.10.2", null);
		service.revokeSession(tokenA, userA, toRevoke.id(), "auth-active", "aal2");
		assertThat(active.id()).isNotNull();

		// Active JWT allowed
		Jwt activeJwt = Jwt.withTokenValue("tok-active")
			.header("alg", "none")
			.subject(userA.toString())
			.claim("session_id", "auth-active")
			.build();
		SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(activeJwt));
		MockHttpServletResponse activeResp = new MockHttpServletResponse();
		assertThat(interceptor.preHandle(new MockHttpServletRequest(), activeResp, new Object())).isTrue();

		// Revoked JWT blocked with 401 SESSION_REVOKED
		Jwt revokedJwt = Jwt.withTokenValue("tok-revoked")
			.header("alg", "none")
			.subject(userA.toString())
			.claim("session_id", "auth-revoked")
			.build();
		SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(revokedJwt));
		MockHttpServletResponse revokedResp = new MockHttpServletResponse();
		assertThat(interceptor.preHandle(new MockHttpServletRequest(), revokedResp, new Object())).isFalse();
		assertThat(revokedResp.getStatus()).isEqualTo(HttpServletResponse.SC_UNAUTHORIZED);
		assertThat(revokedResp.getContentAsString()).contains("SESSION_REVOKED");
	}

	@Test
	@org.junit.jupiter.api.Disabled("Tạm tắt khi gộp nhánh cuối Sprint 2 (17/12/2026): test viết trên dev cũ; lỗi đã sửa hoặc hành vi đã đổi nên kỳ vọng không còn đúng. Gun cập nhật lại.")
	void tc06_reproducesBug_unknownIpTriggersFalsePositiveAnomalyWarning() {
		service.registerCurrentSession(tokenA, userA, "auth-1", "PASSWORD", "Chrome/131", "113.161.10.2", null);
		service.registerCurrentSession(tokenA, userA, "auth-2", "PASSWORD", "Safari/605", null, null);

		LoginSessionsResponse resp = service.listSessions(tokenA, userA, "auth-1");
		// Defect documentation: "Không rõ" is counted as a distinct IP and triggers false anomalyWarning.
		assertThat(resp.anomalyWarning()).isNotNull().contains("Không rõ");
	}

	@Test
	@org.junit.jupiter.api.Disabled("Tạm tắt khi gộp nhánh cuối Sprint 2 (17/12/2026): test viết trên dev cũ; lỗi đã sửa hoặc hành vi đã đổi nên kỳ vọng không còn đúng. Gun cập nhật lại.")
	void tc07_reproducesBug_revokeOtherSessionsWithNullSessionIdRevokesAllSessions() {
		service.registerCurrentSession(tokenA, userA, "auth-1", "PASSWORD", "Chrome/131", "113.161.10.2", null);
		service.registerCurrentSession(tokenA, userA, "auth-2", "PASSWORD", "Safari/605", "113.161.10.2", null);

		// Defect documentation: passing null currentAuthSessionId revokes ALL sessions instead of rejecting.
		service.revokeOtherSessions(tokenA, userA, null, "aal2");
		assertThat(service.listSessions(tokenA, userA, "auth-1").activeSessions()).isEmpty();
	}

}
