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
	private final MfaService mfaService;

	public AuthController(AuthService authService, MfaService mfaService) {
		this.authService = authService;
		this.mfaService = mfaService;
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

	/** E32.1: lấy mã QR để bật 2FA cho phiên email/mật khẩu. */
	@PostMapping("/auth/mfa/enroll")
	public MfaService.Enrollment enrollMfa(@AuthenticationPrincipal Jwt jwt) {
		return mfaService.enroll(jwt);
	}

	/** E32.1: nhập mã 6 số hoặc mã dự phòng, nhận lại token đã qua bước 2FA. */
	@PostMapping("/auth/mfa/verify")
	public TokenResponse verifyMfa(@AuthenticationPrincipal Jwt jwt, @RequestBody MfaVerifyRequest request) {
		return TokenResponse.of(mfaService.verify(jwt, request.code(), request.recoveryCode()));
	}

	public record MfaVerifyRequest(String code, String recoveryCode) {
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
