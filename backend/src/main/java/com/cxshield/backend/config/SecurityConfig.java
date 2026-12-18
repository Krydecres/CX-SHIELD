package com.cxshield.backend.config;

import java.nio.charset.StandardCharsets;

import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.cxshield.backend.security.ClientIpResolver;
import com.cxshield.backend.security.RateLimitIpBlockFilter;
import com.cxshield.backend.security.SecurityFraudService;

import org.springframework.boot.web.servlet.FilterRegistrationBean;

@Configuration
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http
			.csrf(csrf -> csrf.disable())
			.cors(Customizer.withDefaults())
			.headers(headers -> headers.frameOptions(frame -> frame.disable())
				.addHeaderWriter((request, response) -> {
					String path = request.getRequestURI();
					if (path.matches(".*/api/v1/public/review-widgets/[^/]+/embed")) {
						response.setHeader("Content-Security-Policy",
								"default-src 'none'; style-src 'unsafe-inline'; frame-ancestors *; base-uri 'none'");
					}
					else {
						response.setHeader("X-Frame-Options", "DENY");
					}
				}))
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(auth -> auth
				.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
				.requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**").permitAll()
				.requestMatchers("/api/v1/auth/**").permitAll()
				// SCRUM-601: khách chưa đăng nhập upload + nghe lại file ghi âm local trên backend
				.requestMatchers("/api/v1/feedbacks/voice-upload", "/uploads/voices/**").permitAll()
				.requestMatchers("/api/v1/surveys/**", "/api/v1/feedbacks/**", "/api/v1/public/**", "/api/v1/external/**").permitAll()
				.requestMatchers(HttpMethod.GET, "/api/v1/payments/vnpay/**").permitAll()
				.requestMatchers("/api/**").authenticated()
				.anyRequest().denyAll())
			.oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));
		return http.build();
	}

	@Bean
	JwtDecoder jwtDecoder(
			@Value("${JWT_SECRET:cxshield-local-dev-jwt-secret-key-please-change-in-production-32bytes}") String secret) {
		SecretKeySpec secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
		return NimbusJwtDecoder.withSecretKey(secretKey)
				.macAlgorithm(MacAlgorithm.HS256)
				.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	/**
	 * SCRUM-166 (E19.1): đăng ký bộ lọc chặn IP / rate-limit chạy sau chuỗi bảo
	 * mật (order -100 mặc định) và trước DispatcherServlet trên mọi đường /api/v1/*.
	 */
	@Bean
	FilterRegistrationBean<RateLimitIpBlockFilter> rateLimitIpBlockFilterRegistration(
			SecurityFraudService service, ClientIpResolver ipResolver) {
		FilterRegistrationBean<RateLimitIpBlockFilter> registration =
				new FilterRegistrationBean<>(new RateLimitIpBlockFilter(service, ipResolver));
		registration.setOrder(-90);
		registration.addUrlPatterns("/api/v1/*");
		return registration;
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
