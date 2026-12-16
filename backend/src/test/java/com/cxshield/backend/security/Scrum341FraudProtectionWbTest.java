package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.security.SecurityFraudDtos.BlockIpRequest;
import com.cxshield.backend.security.SecurityFraudDtos.UpdateRateLimitRequest;
import com.cxshield.backend.security.SecurityFraudRepository.BlockedIpRow;
import com.cxshield.backend.security.SecurityFraudRepository.RateLimitConfigRow;

/**
 * QA White-Box Test Suite — SCRUM-341 (E19.1: Gioi han tan suat & chan IP).
 * Da retest va xac minh sua xong 2 bug SCRUM-614 (High) va SCRUM-615 (Medium) tren dev@e4e0112.
 */
class Scrum341FraudProtectionWbTest {

	private static final Instant NOW = Instant.parse("2026-12-16T05:00:00Z");
	private static final String TOKEN = "qa-token";
	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID BIZ_A = UUID.randomUUID();
	private static final UUID BIZ_B = UUID.randomUUID();

	private AccountRepository accountRepository;
	private SecurityFraudRepository fraudRepository;
	private SecurityFraudService service;
	private RateLimitIpBlockFilter filter;

	@BeforeEach
	void setUp() {
		accountRepository = mock(AccountRepository.class);
		fraudRepository = mock(SecurityFraudRepository.class);
		when(fraudRepository.isEnabled()).thenReturn(true);
		service = new SecurityFraudService(accountRepository, fraudRepository, Clock.fixed(NOW, ZoneOffset.UTC));
		filter = new RateLimitIpBlockFilter(service, new ClientIpResolver(false));
	}

	private void stubRole(UUID businessId, String role) {
		when(accountRepository.findActiveMemberships(TOKEN, USER_ID)).thenReturn(List.of(
				new MembershipRow(UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role),
						new BusinessRow(businessId, "QA Biz", "QA Brand", "F&B", "0909000111", null, "#1E40AF"))));
	}

	@Test
	void tc01_ownerCanUpdateRateLimitsAndListSettings() {
		stubRole(BIZ_A, "OWNER");
		when(fraudRepository.findConfigs()).thenReturn(List.of(
				new RateLimitConfigRow(UUID.randomUUID(), BIZ_A, SecurityFraudService.PUBLIC_PATTERN, 30, true),
				new RateLimitConfigRow(UUID.randomUUID(), BIZ_A, SecurityFraudService.FEEDBACKS_PATTERN, 15, true)));

		var updated = service.updateRateLimitSettings(TOKEN, USER_ID, BIZ_A, new UpdateRateLimitRequest(30, 15));

		assertThat(updated.publicRequestsPerMinute()).isEqualTo(30);
		assertThat(updated.feedbackRequestsPerMinute()).isEqualTo(15);
		verify(fraudRepository).upsertConfig(BIZ_A, SecurityFraudService.PUBLIC_PATTERN, 30);
		verify(fraudRepository).upsertConfig(BIZ_A, SecurityFraudService.FEEDBACKS_PATTERN, 15);
	}

	@Test
	void tc02_staffAndManagerRejectedFromFraudConfigAndIpBlock() {
		for (String role : List.of("STAFF", "MANAGER")) {
			stubRole(BIZ_A, role);
			assertThatThrownBy(() -> service.getRateLimitSettings(TOKEN, USER_ID, BIZ_A))
				.isInstanceOfSatisfying(ApiException.class,
						ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
			assertThatThrownBy(() -> service.blockIp(TOKEN, USER_ID, BIZ_A, new BlockIpRequest("198.51.100.5", "spam", 24)))
				.isInstanceOfSatisfying(ApiException.class,
						ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
		}
		verify(fraudRepository, never()).insertBlock(any());
	}

	@Test
	void tc03_crossTenantOwnerRejectedFromAnotherBusiness() {
		stubRole(BIZ_A, "OWNER");
		assertThatThrownBy(() -> service.listBlockedIps(TOKEN, USER_ID, BIZ_B))
			.isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
	}

	@Test
	void tc04_blankOrMalformedIpRejectedAndMissingBlockReturns404() {
		stubRole(BIZ_A, "ADMIN");
		assertThatThrownBy(() -> service.blockIp(TOKEN, USER_ID, BIZ_A, new BlockIpRequest("   ", "test", 1)))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

		// Retest SCRUM-615: chuoi rac khong phai IPv4/IPv6 bi tu choi 400 INVALID_IP_ADDRESS
		assertThatThrownBy(() -> service.blockIp(TOKEN, USER_ID, BIZ_A, new BlockIpRequest("not-an-ip-abc", "test", 1)))
			.isInstanceOfSatisfying(ApiException.class, ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
				assertThat(ex.getCode()).isEqualTo("INVALID_IP_ADDRESS");
			});

		UUID missingId = UUID.randomUUID();
		when(fraudRepository.deleteBlock(missingId, BIZ_A)).thenReturn(false);
		assertThatThrownBy(() -> service.unblockIp(TOKEN, USER_ID, BIZ_A, missingId))
			.isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
	}

	@Test
	void tc05_filterBlocksListedIpOnSurveyQrAndExactFeedbacksEndpoint() throws Exception {
		String blockedIp = "203.0.113.55";
		when(fraudRepository.findBusinessIdByQrCode("MC-BAN846")).thenReturn(BIZ_A);
		when(fraudRepository.findActiveBlocks()).thenReturn(List.of(new BlockedIpRow(
				UUID.randomUUID(), BIZ_A, blockedIp, "flood",
				OffsetDateTime.ofInstant(NOW.plusSeconds(3600), ZoneOffset.UTC),
				OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC))));
		when(fraudRepository.findConfigs()).thenReturn(List.of());

		MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/surveys/qr/MC-BAN846");
		req.setRemoteAddr(blockedIp);
		MockHttpServletResponse res = new MockHttpServletResponse();
		AtomicBoolean chained = new AtomicBoolean(false);
		filter.doFilter(req, res, (r, s) -> chained.set(true));

		assertThat(chained.get()).isFalse();
		assertThat(res.getStatus()).isEqualTo(403);
		assertThat(res.getContentAsString()).contains("IP_BLOCKED");
	}

	@Test
	void tc06_expiredBlockNoLongerBlocksIp() {
		String expiredIp = "198.51.100.77";
		when(fraudRepository.findActiveBlocks()).thenReturn(List.of(new BlockedIpRow(
				UUID.randomUUID(), BIZ_A, expiredIp, "old",
				OffsetDateTime.ofInstant(NOW.minusSeconds(60), ZoneOffset.UTC),
				OffsetDateTime.ofInstant(NOW.minusSeconds(3600), ZoneOffset.UTC))));

		assertThat(service.isBlocked(expiredIp, BIZ_A)).isFalse();
	}

	@Test
	void tc07_verifyScrum614Fixed_filterCoversSurveysAndExactFeedbacksRoot() {
		assertThat(filter.shouldNotFilter(new MockHttpServletRequest("GET", "/api/v1/surveys/qr/MC-BAN846"))).isFalse();
		assertThat(filter.shouldNotFilter(new MockHttpServletRequest("POST", "/api/v1/surveys/rate"))).isFalse();
		assertThat(filter.shouldNotFilter(new MockHttpServletRequest("POST", "/api/v1/feedbacks"))).isFalse();
		assertThat(filter.shouldNotFilter(new MockHttpServletRequest("POST", "/api/v1/public/rewards/claim"))).isFalse();
		assertThat(filter.shouldNotFilter(new MockHttpServletRequest("OPTIONS", "/api/v1/surveys/qr/MC-BAN846"))).isTrue();
	}

	@Test
	void tc08_verifyScrum615Fixed_blockIsolatedPerBusinessTenant() {
		String ip = "198.51.100.99";
		when(fraudRepository.findActiveBlocks()).thenReturn(List.of(new BlockedIpRow(
				UUID.randomUUID(), BIZ_A, ip, "tenant A block", null,
				OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC))));

		assertThat(service.isBlocked(ip, BIZ_A)).isTrue();
		assertThat(service.isBlocked(ip, BIZ_B)).isFalse();
	}

}
