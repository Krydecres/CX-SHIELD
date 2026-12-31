package com.cxshield.backend.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Đăng ký các bộ chặn dùng chung cho API nghiệp vụ: phiên bị thu hồi, chính sách SSO,
 * 2FA (D6-01) và cơ sở đang tạm khoá (D6-10). Các endpoint công khai và endpoint đọc
 * trạng thái được miễn để frontend xử lý thông báo.
 */
@Configuration
public class SsoWebConfig implements WebMvcConfigurer {

	private static final String[] BUSINESS_API = { "/api/v1/**" };
	private static final String[] PUBLIC_API = { "/api/v1/public/**", "/api/v1/surveys/**", "/api/v1/feedbacks/**",
			"/api/v1/external/**", "/api/v1/payments/vnpay/**" };

	/**
	 * SSO miễn thêm nhóm endpoint bảo mật của cơ sở: nếu chính sách SSO tự khoá chủ cơ sở
	 * thì vẫn phải tắt lại được (SCRUM-581).
	 */
	private static final String[] SSO_EXCLUDED_API = { "/api/v1/public/**", "/api/v1/surveys/**",
			"/api/v1/feedbacks/**", "/api/v1/external/**", "/api/v1/payments/vnpay/**", "/api/v1/me",
			"/api/v1/security/sso-status", "/api/v1/businesses/*/security/**" };

	/** 2FA không chặn chính các endpoint dùng để xác thực 2FA. */
	private static final String[] MFA_EXCLUDED_API = { "/api/v1/public/**", "/api/v1/surveys/**",
			"/api/v1/feedbacks/**", "/api/v1/external/**", "/api/v1/payments/vnpay/**", "/api/v1/me",
			"/api/v1/security/sso-status", "/api/v1/security/2fa", "/api/v1/security/2fa/verify-recovery",
			"/api/v1/auth/mfa/verify", "/api/v1/auth/logout" };

	/** Cơ sở bị tạm khoá: vẫn cho gọi API vận hành nền tảng và API bảo mật tài khoản. */
	private static final String[] BUSINESS_STATUS_EXCLUDED_API = { "/api/v1/public/**", "/api/v1/surveys/**",
			"/api/v1/feedbacks/**", "/api/v1/external/**", "/api/v1/payments/vnpay/**", "/api/v1/me",
			"/api/v1/platform/**", "/api/v1/security/**" };

	private final SsoEnforcementInterceptor ssoEnforcementInterceptor;

	private final RevokedSessionInterceptor revokedSessionInterceptor;

	private final MfaEnforcementInterceptor mfaEnforcementInterceptor;

	private final BusinessStatusInterceptor businessStatusInterceptor;

	private final RoleAccessInterceptor roleAccessInterceptor;

	public SsoWebConfig(SsoEnforcementInterceptor ssoEnforcementInterceptor,
			RevokedSessionInterceptor revokedSessionInterceptor, MfaEnforcementInterceptor mfaEnforcementInterceptor,
			BusinessStatusInterceptor businessStatusInterceptor, RoleAccessInterceptor roleAccessInterceptor) {
		this.ssoEnforcementInterceptor = ssoEnforcementInterceptor;
		this.revokedSessionInterceptor = revokedSessionInterceptor;
		this.mfaEnforcementInterceptor = mfaEnforcementInterceptor;
		this.businessStatusInterceptor = businessStatusInterceptor;
		this.roleAccessInterceptor = roleAccessInterceptor;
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
		registry.addInterceptor(roleAccessInterceptor).order(4).addPathPatterns(BUSINESS_API);
	}

}
