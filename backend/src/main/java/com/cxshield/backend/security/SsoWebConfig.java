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

	private static final String[] BUSINESS_API = { "/api/v1/**" };
	private static final String[] PUBLIC_API = { "/api/v1/public/**", "/api/v1/surveys/**", "/api/v1/feedbacks/**",
			"/api/v1/external/**", "/api/v1/payments/vnpay/**" };
	private static final String[] SSO_EXCLUDED_API = { "/api/v1/public/**", "/api/v1/surveys/**",
			"/api/v1/feedbacks/**", "/api/v1/external/**", "/api/v1/payments/vnpay/**", "/api/v1/me",
			"/api/v1/security/sso-status", "/api/v1/businesses/*/security/**" };
	private static final String[] MFA_EXCLUDED_API = { "/api/v1/public/**", "/api/v1/surveys/**",
			"/api/v1/feedbacks/**", "/api/v1/external/**", "/api/v1/payments/vnpay/**", "/api/v1/me",
			"/api/v1/security/sso-status", "/api/v1/security/2fa", "/api/v1/security/2fa/verify-recovery" };
	private static final String[] BUSINESS_STATUS_EXCLUDED_API = { "/api/v1/public/**", "/api/v1/surveys/**",
			"/api/v1/feedbacks/**", "/api/v1/external/**", "/api/v1/payments/vnpay/**", "/api/v1/me",
			"/api/v1/platform/**", "/api/v1/security/**" };

	private final SsoEnforcementInterceptor ssoEnforcementInterceptor;
	private final RevokedSessionInterceptor revokedSessionInterceptor;
	private final MfaEnforcementInterceptor mfaEnforcementInterceptor;
	private final BusinessStatusInterceptor businessStatusInterceptor;

	public SsoWebConfig(SsoEnforcementInterceptor ssoEnforcementInterceptor,
			RevokedSessionInterceptor revokedSessionInterceptor,
			MfaEnforcementInterceptor mfaEnforcementInterceptor,
			BusinessStatusInterceptor businessStatusInterceptor) {
		this.ssoEnforcementInterceptor = ssoEnforcementInterceptor;
		this.revokedSessionInterceptor = revokedSessionInterceptor;
		this.mfaEnforcementInterceptor = mfaEnforcementInterceptor;
		this.businessStatusInterceptor = businessStatusInterceptor;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		// Thu hồi phiên được kiểm tra trước: nếu phiên đã chết thì không cần tra SSO.
		registry.addInterceptor(revokedSessionInterceptor)
			.order(0)
			.addPathPatterns(BUSINESS_API)
			// Không miễn /me: đây là endpoint SessionController dùng để phát hiện phiên bị thu hồi.
			.excludePathPatterns(PUBLIC_API);
		registry.addInterceptor(ssoEnforcementInterceptor)
			.order(1)
			.addPathPatterns(BUSINESS_API)
			.excludePathPatterns(SSO_EXCLUDED_API);
		registry.addInterceptor(mfaEnforcementInterceptor)
			.order(2)
			.addPathPatterns(BUSINESS_API)
			.excludePathPatterns(MFA_EXCLUDED_API);
		registry.addInterceptor(businessStatusInterceptor)
			.order(3)
			.addPathPatterns(BUSINESS_API)
			.excludePathPatterns(BUSINESS_STATUS_EXCLUDED_API);
	}

}
