package com.cxshield.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;

import com.cxshield.backend.auth.AuthUserRepository.AuthUserRow;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.db.DatabaseException;

class AuthServiceTest {

	private static final String SECRET = "0123456789abcdef0123456789abcdef-test-secret";
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-11T10:00:00Z"), ZoneOffset.UTC);
	private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder(4);
	private static final UUID USER_ID = UUID.randomUUID();

	private AuthUserRepository users;
	private JwtTokenService tokens;
	private AuthService service;

	@BeforeEach
	void setUp() {
		users = mock(AuthUserRepository.class);
		when(users.isEnabled()).thenReturn(true);
		tokens = new JwtTokenService(SECRET, Duration.ofHours(1), Duration.ofDays(30), Clock.systemUTC());
		service = new AuthService(users, tokens, ENCODER, CLOCK);
	}

	private static AuthUserRow user(String rawPassword, OffsetDateTime confirmedAt, OffsetDateTime bannedUntil) {
		return new AuthUserRow(USER_ID, "owner@example.com", rawPassword == null ? null : ENCODER.encode(rawPassword),
				confirmedAt, bannedUntil, null, Map.of("provider", "email", "role", "PLATFORM_ADMIN"),
				Map.of("full_name", "Chủ cơ sở"));
	}

	@Test
	void loginWithCorrectPasswordIssuesBackendJwtUsableForRls() {
		when(users.findByEmail("owner@example.com"))
			.thenReturn(Optional.of(user("MatKhau123", OffsetDateTime.now(CLOCK), null)));

		JwtTokenService.Tokens issued = service.login("  Owner@Example.com ", "MatKhau123");

		Jwt jwt = tokens.accessDecoder().decode(issued.accessToken());
		assertThat(jwt.getSubject()).isEqualTo(USER_ID.toString());
		assertThat(jwt.getClaimAsString("role")).isEqualTo("authenticated");
		assertThat(jwt.getAudience()).contains("authenticated");
		assertThat(jwt.getClaimAsString("email")).isEqualTo("owner@example.com");
		assertThat(jwt.getClaimAsString("session_id")).isNotBlank();
		assertThat(jwt.getClaimAsMap("app_metadata")).containsEntry("role", "PLATFORM_ADMIN");
		verify(users).touchLastSignIn(USER_ID);
	}

	@Test
	void wrongPasswordUnknownEmailAndGoogleOnlyAccountGetSameError() {
		when(users.findByEmail("owner@example.com"))
			.thenReturn(Optional.of(user("MatKhau123", OffsetDateTime.now(CLOCK), null)));
		when(users.findByEmail("google@example.com")).thenReturn(Optional.of(user(null, OffsetDateTime.now(CLOCK), null)));

		for (String[] attempt : new String[][] { { "owner@example.com", "SaiMatKhau1" },
				{ "nobody@example.com", "MatKhau123" }, { "google@example.com", "MatKhau123" } }) {
			assertThatThrownBy(() -> service.login(attempt[0], attempt[1])).isInstanceOfSatisfying(ApiException.class,
					ex -> assertThat(ex.getCode()).isEqualTo("INVALID_CREDENTIALS"));
		}
		verify(users, never()).touchLastSignIn(any());
	}

	@Test
	void bannedOrUnconfirmedAccountCannotLogIn() {
		when(users.findByEmail("owner@example.com"))
			.thenReturn(Optional.of(user("MatKhau123", OffsetDateTime.now(CLOCK), OffsetDateTime.now(CLOCK).plusDays(1))));
		assertThatThrownBy(() -> service.login("owner@example.com", "MatKhau123"))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("ACCOUNT_LOCKED"));

		when(users.findByEmail("owner@example.com")).thenReturn(Optional.of(user("MatKhau123", null, null)));
		assertThatThrownBy(() -> service.login("owner@example.com", "MatKhau123"))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("EMAIL_NOT_CONFIRMED"));
	}

	@Test
	void tooManyFailedLoginsAreThrottled() {
		when(users.findByEmail("owner@example.com"))
			.thenReturn(Optional.of(user("MatKhau123", OffsetDateTime.now(CLOCK), null)));
		for (int i = 0; i < AuthService.MAX_FAILED_LOGINS; i++) {
			assertThatThrownBy(() -> service.login("owner@example.com", "SaiMatKhau1")).isInstanceOf(ApiException.class);
		}

		assertThatThrownBy(() -> service.login("owner@example.com", "MatKhau123"))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("TOO_MANY_ATTEMPTS"));
	}

	@Test
	void registerCreatesBcryptAccountAndLogsIn() {
		when(users.findByEmail("new@example.com")).thenReturn(Optional.empty());
		when(users.findById(any())).thenReturn(Optional.of(user("MatKhauMoi123", OffsetDateTime.now(CLOCK), null)));

		JwtTokenService.Tokens issued = service.register("New@Example.com", "MatKhauMoi123", "Nguyễn Văn A");

		assertThat(issued.accessToken()).isNotBlank();
		verify(users).create(any(), eq("new@example.com"),
				org.mockito.ArgumentMatchers.argThat(hash -> ENCODER.matches("MatKhauMoi123", hash)), anyMap());
	}

	@Test
	void registerRejectsExistingEmailWeakPasswordAndBadEmail() {
		when(users.findByEmail("owner@example.com"))
			.thenReturn(Optional.of(user("MatKhau123", OffsetDateTime.now(CLOCK), null)));

		assertThatThrownBy(() -> service.register("owner@example.com", "MatKhauMoi123", null))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("EMAIL_EXISTS"));
		assertThatThrownBy(() -> service.register("x@example.com", "yeu", null)).isInstanceOf(ApiException.class);
		assertThatThrownBy(() -> service.register("khong-phai-email", "MatKhauMoi123", null))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("INVALID_EMAIL"));
	}

	@Test
	void registerRaceOnUniqueEmailBecomesConflict() {
		when(users.findByEmail("new@example.com")).thenReturn(Optional.empty());
		org.mockito.Mockito.doThrow(new DatabaseException(409, "23505", "duplicate"))
			.when(users)
			.create(any(), anyString(), anyString(), anyMap());

		assertThatThrownBy(() -> service.register("new@example.com", "MatKhauMoi123", null))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("EMAIL_EXISTS"));
	}

	@Test
	void refreshKeepsSessionAndRejectsRevokedOrAccessTokens() {
		when(users.findByEmail("owner@example.com"))
			.thenReturn(Optional.of(user("MatKhau123", OffsetDateTime.now(CLOCK), null)));
		when(users.findById(USER_ID)).thenReturn(Optional.of(user("MatKhau123", OffsetDateTime.now(CLOCK), null)));
		JwtTokenService.Tokens first = service.login("owner@example.com", "MatKhau123");
		String sessionId = tokens.accessDecoder().decode(first.accessToken()).getClaimAsString("session_id");

		JwtTokenService.Tokens renewed = service.refresh(first.refreshToken());
		assertThat(tokens.accessDecoder().decode(renewed.accessToken()).getClaimAsString("session_id")).isEqualTo(sessionId);

		// Access token không được dùng thay refresh token.
		assertThatThrownBy(() -> service.refresh(first.accessToken())).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("INVALID_REFRESH_TOKEN"));

		when(users.isSessionRevoked(sessionId)).thenReturn(true);
		assertThatThrownBy(() -> service.refresh(first.refreshToken())).isInstanceOfSatisfying(ApiException.class,
				ex -> assertThat(ex.getCode()).isEqualTo("SESSION_REVOKED"));
	}

	@Test
	void refreshTokenIsNotAcceptedAsAccessToken() {
		when(users.findByEmail("owner@example.com"))
			.thenReturn(Optional.of(user("MatKhau123", OffsetDateTime.now(CLOCK), null)));
		JwtTokenService.Tokens issued = service.login("owner@example.com", "MatKhau123");

		assertThatThrownBy(() -> tokens.accessDecoder().decode(issued.refreshToken()))
			.isInstanceOf(org.springframework.security.oauth2.jwt.JwtException.class);
	}

	@Test
	void logoutRevokesSessionAndPasswordHelpersUseBcrypt() {
		service.logout(USER_ID, "s-1");
		verify(users).revokeSession(USER_ID, "s-1");

		when(users.findByEmail("owner@example.com"))
			.thenReturn(Optional.of(user("MatKhau123", OffsetDateTime.now(CLOCK), null)));
		assertThat(service.verifyPassword("owner@example.com", "MatKhau123")).isTrue();
		assertThat(service.verifyPassword("owner@example.com", "SaiMatKhau1")).isFalse();
		assertThat(service.verifyPassword(null, "x")).isFalse();

		service.updatePassword(USER_ID, "MatKhauMoi123");
		verify(users).updatePassword(eq(USER_ID),
				org.mockito.ArgumentMatchers.argThat(hash -> ENCODER.matches("MatKhauMoi123", hash)));
	}

	@Test
	void failsClearlyWithoutDatabaseConfig() {
		when(users.isEnabled()).thenReturn(false);

		assertThatThrownBy(() -> service.login("owner@example.com", "MatKhau123"))
			.isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo("AUTH_NOT_CONFIGURED"));
		assertThat(service.isEnabled()).isFalse();
	}

	@Test
	void shortSecretIsRejected() {
		assertThatThrownBy(() -> new JwtTokenService("ngan", Duration.ofHours(1), Duration.ofDays(1), CLOCK))
			.isInstanceOf(IllegalStateException.class);
		assertThat(new JwtTokenService("", Duration.ofHours(1), Duration.ofDays(1), CLOCK).accessDecoder()).isNotNull();
	}

}
