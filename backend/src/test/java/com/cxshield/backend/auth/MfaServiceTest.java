package com.cxshield.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import com.cxshield.backend.auth.AuthUserRepository.AuthUserRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.security.AccountSecurityService;
import com.cxshield.backend.security.dto.SecurityDtos.TwoFactorStatusResponse;
import com.cxshield.backend.security.dto.SecurityDtos.VerifyRecoveryCodeResponse;

/** E32.1: xác thực hai lớp cho phiên email/mật khẩu do backend cấp. */
class MfaServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-30T10:00:05Z");
	private static final UUID USER_ID = UUID.randomUUID();
	private static final UUID SESSION_ID = UUID.randomUUID();

	private JwtTokenService tokens;
	private AuthUserRepository users;
	private AccountSecurityService security;
	private MfaService service;
	private Jwt session;

	@BeforeEach
	void setUp() {
		tokens = new JwtTokenService("0123456789abcdef0123456789abcdef-test-secret", Duration.ofHours(1),
				Duration.ofDays(30), Clock.systemUTC());
		users = mock(AuthUserRepository.class);
		when(users.isEnabled()).thenReturn(true);
		AuthUserRow user = new AuthUserRow(USER_ID, "owner@example.com", null, OffsetDateTime.now(), null, null,
				Map.of(), Map.of());
		when(users.findById(USER_ID)).thenReturn(Optional.of(user));
		security = mock(AccountSecurityService.class);
		when(security.getTwoFactorStatus(anyString(), eq(USER_ID)))
			.thenReturn(new TwoFactorStatusResponse(false, "TOTP", 0, null, null));
		service = new MfaService(tokens, users, security, Clock.fixed(NOW, ZoneOffset.UTC));
		session = tokens.accessDecoder().decode(tokens.issue(user, SESSION_ID).accessToken());
	}

	private String currentCode() {
		return Totp.code(tokens.totpSecret(USER_ID), Totp.step(NOW));
	}

	@Test
	void totpMatchesRfc6238Vector() {
		byte[] secret = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
		assertThat(Totp.code(secret, Totp.step(Instant.ofEpochSecond(59)))).isEqualTo("287082");
		assertThat(Totp.code(secret, Totp.step(Instant.ofEpochSecond(1111111109)))).isEqualTo("081804");
		assertThat(Totp.base32(secret)).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
	}

	@Test
	void correctCodeUpgradesSameSessionAndRefreshKeepsLevel() {
		JwtTokenService.Tokens issued = service.verify(session, currentCode(), null);

		Jwt upgraded = tokens.accessDecoder().decode(issued.accessToken());
		assertThat(upgraded.getClaimAsString("aal")).isEqualTo("aal2");
		assertThat(upgraded.getClaimAsString("session_id")).isEqualTo(SESSION_ID.toString());

		JwtTokenService.Tokens refreshed = new AuthService(users, tokens).refresh(issued.refreshToken());
		assertThat(tokens.accessDecoder().decode(refreshed.accessToken()).getClaimAsString("aal")).isEqualTo("aal2");
	}

	/** E32.2: phiên Google phải còn là phiên Google sau 2FA và sau khi làm mới, nếu không "Bắt buộc dùng Google" sẽ chặn. */
	@Test
	void googleSessionKeepsLoginMethod() {
		Jwt google = tokens.accessDecoder()
			.decode(tokens.issue(users.findById(USER_ID).orElseThrow(), SESSION_ID, "aal1", JwtTokenService.METHOD_GOOGLE)
				.accessToken());

		JwtTokenService.Tokens issued = service.verify(google, currentCode(), null);
		JwtTokenService.Tokens refreshed = new AuthService(users, tokens).refresh(issued.refreshToken());

		assertThat(JwtTokenService.loginMethod(tokens.accessDecoder().decode(issued.accessToken()))).isEqualTo("oauth");
		assertThat(JwtTokenService.loginMethod(tokens.accessDecoder().decode(refreshed.accessToken())))
			.isEqualTo("oauth");
		assertThat(JwtTokenService.loginMethod(session)).isEqualTo("password");
	}

	@Test
	void usedCodeIsRejectedAndRepeatedFailuresAreLocked() {
		String code = currentCode();
		service.verify(session, code, null);
		for (int i = 0; i < MfaService.MAX_FAILED_CODES; i++) {
			assertThatThrownBy(() -> service.verify(session, code, null)).isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getCode()).isEqualTo("INVALID_MFA_CODE"));
		}
		assertThatThrownBy(() -> service.verify(session, "000000", null)).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("TOO_MANY_ATTEMPTS"));
	}

	@Test
	void recoveryCodeAlsoUpgradesSession() {
		when(security.verifyRecoveryCode(anyString(), any(), eq("ABCD-EFGH")))
			.thenReturn(new VerifyRecoveryCodeResponse(true, 7));

		Jwt upgraded = tokens.accessDecoder().decode(service.verify(session, null, "ABCD-EFGH").accessToken());

		assertThat(upgraded.getClaimAsString("aal")).isEqualTo("aal2");
	}

	@Test
	void secretIsNeverShownAgainAfterTwoFactorIsEnabled() {
		assertThat(service.enroll(session).uri()).startsWith("otpauth://totp/CX-SHIELD%3Aowner%40example.com?secret=");
		when(security.getTwoFactorStatus(anyString(), eq(USER_ID)))
			.thenReturn(new TwoFactorStatusResponse(true, "TOTP", 8, OffsetDateTime.now(), null));

		assertThatThrownBy(() -> service.enroll(session)).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("MFA_ALREADY_ENABLED"));
	}

}
