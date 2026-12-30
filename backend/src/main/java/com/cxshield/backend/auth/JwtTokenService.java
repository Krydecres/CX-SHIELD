package com.cxshield.backend.auth;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

/**
 * Backend tự ký JWT (HS256, khoá {@code JWT_SECRET}) cho người đăng nhập bằng email/mật khẩu.
 *
 * <p>Access token mang các claim giống JWT của Supabase Auth ({@code sub}, {@code role=authenticated},
 * {@code aud=authenticated}, {@code email}, {@code app_metadata}, {@code session_id}, {@code aal}) nên phần
 * còn lại của backend và các RLS policy ({@code auth.uid()}) dùng được ngay. Refresh token có audience riêng
 * để không dùng nhầm làm access token.
 */
@Component
public class JwtTokenService {

	public static final String ISSUER = "cx-shield-backend";

	static final String METHOD_PASSWORD = "password";

	/** Trùng tên Supabase dùng cho phiên Google để SsoClaims và nhật ký phiên nhận ra. */
	public static final String METHOD_GOOGLE = "oauth";

	static final String ACCESS_AUDIENCE = "authenticated";

	static final String REFRESH_AUDIENCE = "cx-shield-refresh";

	private static final Logger log = LoggerFactory.getLogger(JwtTokenService.class);

	private final SecretKey key;
	private final JwtEncoder encoder;
	private final JwtDecoder accessDecoder;
	private final JwtDecoder refreshDecoder;
	private final Duration accessTtl;
	private final Duration refreshTtl;
	private final Clock clock;

	@Autowired
	public JwtTokenService(@Value("${cxshield.auth.jwt-secret:}") String secret,
			@Value("${cxshield.auth.access-token-minutes:60}") long accessMinutes,
			@Value("${cxshield.auth.refresh-token-days:30}") long refreshDays) {
		this(secret, Duration.ofMinutes(accessMinutes), Duration.ofDays(refreshDays), Clock.systemUTC());
	}

	JwtTokenService(String secret, Duration accessTtl, Duration refreshTtl, Clock clock) {
		this.key = new SecretKeySpec(secretBytes(secret), "HmacSHA256");
		this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
		this.accessDecoder = decoder(ACCESS_AUDIENCE);
		this.refreshDecoder = decoder(REFRESH_AUDIENCE);
		this.accessTtl = accessTtl;
		this.refreshTtl = refreshTtl;
		this.clock = clock;
	}

	/** Cặp token cấp cho một phiên đăng nhập. */
	public record Tokens(String accessToken, String refreshToken, long expiresIn, Instant expiresAt) {
	}

	public Tokens issue(AuthUserRepository.AuthUserRow user, UUID sessionId) {
		return issue(user, sessionId, "aal1", METHOD_PASSWORD);
	}

	/**
	 * {@code aal} là mức xác thực của phiên ({@code aal2} khi đã qua bước 2FA), {@code method} là cách đăng nhập.
	 * Cả hai được giữ nguyên khi làm mới token. Chính sách "Bắt buộc dùng Google" (E32.2) dựa vào {@code method}.
	 */
	public Tokens issue(AuthUserRepository.AuthUserRow user, UUID sessionId, String aal, String method) {
		Instant now = clock.instant();
		Instant accessExpires = now.plus(accessTtl);
		JwtClaimsSet access = JwtClaimsSet.builder()
			.issuer(ISSUER)
			.subject(user.id().toString())
			.audience(List.of(ACCESS_AUDIENCE))
			.issuedAt(now)
			.expiresAt(accessExpires)
			.claim("role", "authenticated")
			.claim("email", user.email())
			.claim("phone", "")
			.claim("app_metadata", user.appMetadata() == null ? Map.of() : user.appMetadata())
			.claim("user_metadata", user.userMetadata() == null ? Map.of() : user.userMetadata())
			.claim("aal", aal)
			.claim("amr", List.of(Map.of("method", method, "timestamp", now.getEpochSecond())))
			.claim("session_id", sessionId.toString())
			.claim("is_anonymous", false)
			.build();
		JwtClaimsSet refresh = JwtClaimsSet.builder()
			.issuer(ISSUER)
			.subject(user.id().toString())
			.audience(List.of(REFRESH_AUDIENCE))
			.issuedAt(now)
			.expiresAt(now.plus(refreshTtl))
			.id(UUID.randomUUID().toString())
			.claim("session_id", sessionId.toString())
			.claim("aal", aal)
			.claim("amr", List.of(Map.of("method", method)))
			.build();
		return new Tokens(encode(access), encode(refresh), accessTtl.toSeconds(), accessExpires);
	}

	/** Cách đăng nhập ghi trong access token hoặc refresh token do backend cấp. */
	static String loginMethod(Jwt jwt) {
		Object amr = jwt.getClaim("amr");
		return amr != null && amr.toString().contains(METHOD_GOOGLE) ? METHOD_GOOGLE : METHOD_PASSWORD;
	}

	/** Khoá TOTP riêng của từng người dùng, suy ra từ khoá ký nên không cần lưu. */
	byte[] totpSecret(UUID userId) {
		byte[] derived = Totp.hmac("HmacSHA256", key.getEncoded(),
				("totp:" + userId).getBytes(StandardCharsets.UTF_8));
		return Arrays.copyOf(derived, 20);
	}

	/** Bộ giải mã access token do backend ký (dùng trong {@code SecurityConfig}). */
	public JwtDecoder accessDecoder() {
		return accessDecoder;
	}

	/** Xác minh refresh token; ném {@code JwtException} nếu sai chữ ký, hết hạn hoặc không phải refresh token. */
	public Jwt decodeRefresh(String token) {
		return refreshDecoder.decode(token);
	}

	private String encode(JwtClaimsSet claims) {
		JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
		return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

	private NimbusJwtDecoder decoder(String audience) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
		OAuth2TokenValidator<Jwt> audienceValidator = jwt -> jwt.getAudience() != null
				&& jwt.getAudience().contains(audience) ? OAuth2TokenValidatorResult.success()
						: OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Sai audience", null));
		decoder.setJwtValidator(
				new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(ISSUER), audienceValidator));
		return decoder;
	}

	private static byte[] secretBytes(String secret) {
		if (secret == null || secret.isBlank()) {
			// Chưa cấu hình JWT_SECRET (CI, smoke test): sinh khoá tạm, token mất hiệu lực khi khởi động lại.
			log.warn("Chưa cấu hình JWT_SECRET: dùng khoá tạm, người dùng phải đăng nhập lại sau mỗi lần khởi động.");
			byte[] random = new byte[48];
			new SecureRandom().nextBytes(random);
			return random;
		}
		byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
		if (bytes.length < 32) {
			throw new IllegalStateException("JWT_SECRET phải dài ít nhất 32 ký tự (HS256).");
		}
		return bytes;
	}


}
