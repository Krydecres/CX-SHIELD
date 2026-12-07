package com.cxshield.backend.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Đăng ký bộ chặn SSO cho toàn bộ API nghiệp vụ.
 * Các endpoint công khai và endpoint đọc trạng thái được miễn để frontend xử lý thông báo.
 */
@Configuration
public class SsoWebConfig implements WebMvcConfigurer {

	private final SsoEnforcementInterceptor ssoEnforcementInterceptor;

	public SsoWebConfig(SsoEnforcementInterceptor ssoEnforcementInterceptor) {
		this.ssoEnforcementInterceptor = ssoEnforcementInterceptor;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(ssoEnforcementInterceptor)
			.addPathPatterns("/api/v1/**")
			.excludePathPatterns("/api/v1/public/**", "/api/v1/surveys/**", "/api/v1/feedbacks/**",
					"/api/v1/external/**", "/api/v1/payments/vnpay/**", "/api/v1/me",
					"/api/v1/security/sso-status");
	}

}
