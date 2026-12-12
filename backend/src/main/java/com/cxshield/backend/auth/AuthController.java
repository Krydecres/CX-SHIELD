package com.cxshield.backend.auth;

import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Đăng nhập bằng email/mật khẩu do backend tự xử lý (JDBC + JWT). Đăng nhập Google vẫn qua Supabase Auth.
 */
@RestController
@RequestMapping("/api/v1")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	@PostMapping("/public/auth/login")
	public TokenResponse login(@RequestBody LoginRequest request) {
		return TokenResponse.of(authService.login(request.email(), request.password()));
	}

	@PostMapping("/public/auth/register")
	@ResponseStatus(HttpStatus.CREATED)
	public TokenResponse register(@RequestBody RegisterRequest request) {
		return TokenResponse.of(authService.register(request.email(), request.password(), request.fullName()));
	}

	@PostMapping("/public/auth/refresh")
	public TokenResponse refresh(@RequestBody RefreshRequest request) {
		return TokenResponse.of(authService.refresh(request.refreshToken()));
	}

	@PostMapping("/auth/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void logout(@AuthenticationPrincipal Jwt jwt) {
		authService.logout(UUID.fromString(jwt.getSubject()), jwt.getClaimAsString("session_id"));
	}

	public record LoginRequest(String email, String password) {
	}

	public record RegisterRequest(String email, String password, String fullName) {
	}

	public record RefreshRequest(String refreshToken) {
	}

	public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn,
			Instant expiresAt) {

		static TokenResponse of(JwtTokenService.Tokens tokens) {
			return new TokenResponse(tokens.accessToken(), tokens.refreshToken(), "bearer", tokens.expiresIn(),
					tokens.expiresAt());
		}

	}

}
