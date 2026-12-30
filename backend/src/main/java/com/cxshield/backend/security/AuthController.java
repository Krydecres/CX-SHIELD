package com.cxshield.backend.security;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.cxshield.backend.auth.AuthUserRepository;
import com.cxshield.backend.auth.JwtTokenService;

@RestController("localAuthController")
@RequestMapping("/api/v1/auth")
public class AuthController {

	private final AppUserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtService jwtService;
	private final JwtTokenService tokens;
	private final AuthUserRepository authUsers;
	private final GoogleTokenVerifier googleTokens;

	public AuthController(
			AppUserRepository userRepository,
			PasswordEncoder passwordEncoder,
			JwtService jwtService,
			JwtTokenService tokens,
			AuthUserRepository authUsers,
			GoogleTokenVerifier googleTokens) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.jwtService = jwtService;
		this.tokens = tokens;
		this.authUsers = authUsers;
		this.googleTokens = googleTokens;
	}

	public record RegisterRequest(String email, String password, String fullName) {}

	public record LoginRequest(String email, String password) {}

	public record GoogleLoginRequest(String idToken, String accessToken) {}

	public record AuthResponse(String accessToken, String tokenType, UUID userId, String email, String fullName, String role) {}

	/** Có refreshToken và expiresAt để app tự làm mới phiên như đăng nhập email. */
	public record GoogleAuthResponse(String accessToken, String refreshToken, String tokenType, long expiresIn,
			Instant expiresAt, UUID userId, String email, String fullName, String role) {}

	@PostMapping("/register")
	public ResponseEntity<AuthResponse> register(@RequestBody RegisterRequest request) {
		if (request.email() == null || request.email().isBlank() || request.password() == null || request.password().length() < 6) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email không hợp lệ hoặc mật khẩu dưới 6 ký tự");
		}
		if (userRepository.existsByEmail(request.email())) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Email đã tồn tại");
		}
		String hash = passwordEncoder.encode(request.password());
		AppUser user = userRepository.create(request.email(), hash, request.fullName(), "USER");
		String token = jwtService.generateToken(user);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(new AuthResponse(token, "Bearer", user.id(), user.email(), user.fullName(), user.role()));
	}

	@PostMapping("/login")
	public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest request) {
		if (request.email() == null || request.password() == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thiếu email hoặc mật khẩu");
		}
		AppUser user = userRepository.findByEmail(request.email())
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sai email hoặc mật khẩu"));
		if (!user.active() || !passwordEncoder.matches(request.password(), user.passwordHash())) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sai email hoặc mật khẩu");
		}
		String token = jwtService.generateToken(user);
		return ResponseEntity.ok(new AuthResponse(token, "Bearer", user.id(), user.email(), user.fullName(), user.role()));
	}

	@PostMapping("/google")
	public ResponseEntity<GoogleAuthResponse> googleLogin(@RequestBody GoogleLoginRequest request) {
		GoogleTokenVerifier.GoogleUser google = googleTokens.verify(request.idToken(), request.accessToken());
		AppUser user = userRepository.findByEmail(google.email())
				.orElseGet(() -> userRepository.createGoogleUser(google.email(), google.name()));
		// Cấp token cùng loại với đăng nhập email: làm mới được, thu hồi được và vẫn phải qua 2FA nếu đã bật.
		JwtTokenService.Tokens issued = tokens.issue(authUsers.findById(user.id()).orElseThrow(),
				UUID.randomUUID(), "aal1", JwtTokenService.METHOD_GOOGLE);
		return ResponseEntity.ok(new GoogleAuthResponse(issued.accessToken(), issued.refreshToken(), "Bearer",
				issued.expiresIn(), issued.expiresAt(), user.id(), user.email(), user.fullName(), user.role()));
	}

	@GetMapping("/me")
	public ResponseEntity<Map<String, Object>> me(@AuthenticationPrincipal Jwt jwt) {
		if (jwt == null) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Chưa đăng nhập");
		}
		UUID userId = UUID.fromString(jwt.getSubject());
		AppUser user = userRepository.findById(userId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tài khoản"));
		return ResponseEntity.ok(Map.of(
				"id", user.id(),
				"email", user.email(),
				"fullName", user.fullName() != null ? user.fullName() : "",
				"role", user.role()));
	}
}

