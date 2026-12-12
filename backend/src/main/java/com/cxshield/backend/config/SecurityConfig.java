package com.cxshield.backend.config;

import java.text.ParseException;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.cxshield.backend.auth.JwtTokenService;
import com.nimbusds.jwt.JWTParser;

@Configuration
public class SecurityConfig {

	private static final String SUPABASE_AUDIENCE = "authenticated";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http
			.csrf(csrf -> csrf.disable())
			.cors(Customizer.withDefaults())
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(auth -> auth
				.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
				.requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**").permitAll()
				.requestMatchers("/api/v1/surveys/**", "/api/v1/feedbacks/**", "/api/v1/public/**", "/api/v1/external/**").permitAll()
				.requestMatchers(HttpMethod.GET, "/api/v1/payments/vnpay/**").permitAll()
				.requestMatchers("/api/**").authenticated()
				.anyRequest().denyAll())
			.oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));
		return http.build();
	}

	/**
	 * Nhận hai loại access token:
	 * <ul>
	 * <li>JWT do backend tự ký (HS256, issuer {@value JwtTokenService#ISSUER}) khi đăng nhập email/mật khẩu;</li>
	 * <li>JWT của Supabase Auth (ES256, kiểm tra qua JWKS) khi đăng nhập Google.</li>
	 * </ul>
	 * Chọn bộ giải mã theo claim {@code iss}; chữ ký, hạn dùng, issuer và audience đều được kiểm tra đầy đủ.
	 */
	@Bean
	JwtDecoder jwtDecoder(CxShieldProperties properties, JwtTokenService tokens) {
		JwtDecoder supabase = supabaseDecoder(properties);
		JwtDecoder backend = tokens.accessDecoder();
		return token -> JwtTokenService.ISSUER.equals(issuerOf(token)) ? backend.decode(token) : supabase.decode(token);
	}

	private static String issuerOf(String token) {
		try {
			return JWTParser.parse(token).getJWTClaimsSet().getIssuer();
		}
		catch (ParseException ex) {
			throw new BadJwtException("JWT không đọc được: " + ex.getMessage(), ex);
		}
	}

	/**
	 * Xác thực access token của Supabase Auth (ES256) bằng JWKS của project, kiểm tra issuer và audience.
	 */
	private static JwtDecoder supabaseDecoder(CxShieldProperties properties) {
		SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
		requestFactory.setConnectTimeout(Duration.ofSeconds(5));
		requestFactory.setReadTimeout(Duration.ofSeconds(10));

		String issuer = properties.supabase().url() + "/auth/v1";
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(issuer + "/.well-known/jwks.json")
			.jwsAlgorithm(SignatureAlgorithm.ES256)
			.restOperations(new RestTemplate(requestFactory))
			.build();
		decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer),
				jwt -> jwt.getAudience() != null && jwt.getAudience().contains(SUPABASE_AUDIENCE)
						? OAuth2TokenValidatorResult.success()
						: OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Sai audience", null))));
		return decoder;
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(CxShieldProperties properties) {
		CorsConfiguration config = new CorsConfiguration();
		java.util.List<String> origins = properties.cors() != null && properties.cors().allowedOrigins() != null
				? properties.cors().allowedOrigins().stream()
					.filter(s -> s != null && !s.isBlank())
					.toList()
				: java.util.List.of();
		if (!origins.isEmpty()) {
			config.setAllowedOrigins(origins);
		}
		config.addAllowedOriginPattern("http://localhost:*");
		config.addAllowedOriginPattern("http://127.0.0.1:*");
		config.addAllowedMethod("*");
		config.addAllowedHeader("*");
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", config);
		return source;
	}

}
