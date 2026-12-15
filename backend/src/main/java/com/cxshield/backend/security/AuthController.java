package com.cxshield.backend.security;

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

@RestController("localAuthController")
@RequestMapping("/api/v1/auth")
public class AuthController {

	private final AppUserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtService jwtService;

	public AuthController(
			AppUserRepository userRepository,
			PasswordEncoder passwordEncoder,
			JwtService jwtService) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.jwtService = jwtService;
	}

	public record RegisterRequest(String email, String password, String fullName) {}

	public record LoginRequest(String email, String password) {}

	public record GoogleLoginRequest(String idToken, String accessToken) {}

	public record AuthResponse(String accessToken, String tokenType, UUID userId, String email, String fullName, String role) {}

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
	public ResponseEntity<AuthResponse> googleLogin(@RequestBody GoogleLoginRequest request) {
		Map<String, Object> userInfo;
		if (request.idToken() != null && !request.idToken().isBlank()) {
			@SuppressWarnings("unchecked")
			Map<String, Object> tokenInfo = org.springframework.web.client.RestClient.create().get()
					.uri("https://oauth2.googleapis.com/tokeninfo?id_token={idToken}", request.idToken())
					.retrieve()
					.body(Map.class);
			if (tokenInfo == null || tokenInfo.get("email") == null) {
				throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google token không hợp lệ");
			}
			userInfo = tokenInfo;
		} else if (request.accessToken() != null && !request.accessToken().isBlank()) {
			@SuppressWarnings("unchecked")
			Map<String, Object> info = org.springframework.web.client.RestClient.create().get()
					.uri("https://www.googleapis.com/oauth2/v3/userinfo")
					.header("Authorization", "Bearer " + request.accessToken())
					.retrieve()
					.body(Map.class);
			if (info == null || info.get("email") == null) {
				throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google accessToken không hợp lệ");
			}
			userInfo = info;
		} else {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Thiếu Google idToken hoặc accessToken");
		}
		String email = String.valueOf(userInfo.get("email"));
		String fullName = userInfo.get("name") != null ? String.valueOf(userInfo.get("name")) : null;
		AppUser user = userRepository.findByEmail(email)
				.orElseGet(() -> userRepository.createGoogleUser(email, fullName));
		String token = jwtService.generateToken(user);
		return ResponseEntity.ok(new AuthResponse(token, "Bearer", user.id(), user.email(), user.fullName(), user.role()));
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

