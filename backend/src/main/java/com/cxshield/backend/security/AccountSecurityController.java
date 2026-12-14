package com.cxshield.backend.security;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.security.dto.SecurityDtos.ChangePasswordRequest;
import com.cxshield.backend.security.dto.SecurityDtos.CreateSsoDomainRequest;
import com.cxshield.backend.security.dto.SecurityDtos.DomainPolicyCheckResponse;
import com.cxshield.backend.security.dto.SecurityDtos.LoginSessionItem;
import com.cxshield.backend.security.dto.SecurityDtos.LoginSessionsResponse;
import com.cxshield.backend.security.dto.SecurityDtos.RecoveryChannelRequest;
import com.cxshield.backend.security.dto.SecurityDtos.RecoveryChannelResponse;
import com.cxshield.backend.security.dto.SecurityDtos.RecoveryCodesResponse;
import com.cxshield.backend.security.dto.SecurityDtos.RecoveryVerifyRequest;
import com.cxshield.backend.security.dto.SecurityDtos.RecoveryVerifyResponse;
import com.cxshield.backend.security.dto.SecurityDtos.RegisterSessionRequest;
import com.cxshield.backend.security.dto.SecurityDtos.SsoDomainListResponse;
import com.cxshield.backend.security.dto.SecurityDtos.SsoDomainPolicyResponse;
import com.cxshield.backend.security.dto.SecurityDtos.SsoStatusResponse;
import com.cxshield.backend.security.dto.SecurityDtos.TwoFactorStatusResponse;
import com.cxshield.backend.security.dto.SecurityDtos.UpdateSsoEnforceRequest;
import com.cxshield.backend.security.dto.SecurityDtos.VerifyPasswordRequest;
import com.cxshield.backend.security.dto.SecurityDtos.VerifyPasswordResponse;
import com.cxshield.backend.security.dto.SecurityDtos.VerifyRecoveryCodeRequest;
import com.cxshield.backend.security.dto.SecurityDtos.VerifyRecoveryCodeResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
public class AccountSecurityController {

	private final AccountSecurityService securityService;
	private final PasswordPolicyService passwordPolicyService;
	private final AccountRecoveryService recoveryService;
	private final PasswordChangeService passwordChangeService;
	private final ClientIpResolver clientIpResolver;

	public AccountSecurityController(AccountSecurityService securityService,
			PasswordPolicyService passwordPolicyService, AccountRecoveryService recoveryService,
			PasswordChangeService passwordChangeService, ClientIpResolver clientIpResolver) {
		this.securityService = securityService;
		this.passwordPolicyService = passwordPolicyService;
		this.recoveryService = recoveryService;
		this.passwordChangeService = passwordChangeService;
		this.clientIpResolver = clientIpResolver;
	}

	// ---- E32.1: 2FA & Recovery Codes ----

	@GetMapping("/security/2fa")
	public TwoFactorStatusResponse getTwoFactorStatus(@AuthenticationPrincipal Jwt jwt) {
		return securityService.getTwoFactorStatus(jwt.getTokenValue(), userId(jwt));
	}

	@PostMapping("/security/2fa/enable")
	public RecoveryCodesResponse enableTwoFactor(@AuthenticationPrincipal Jwt jwt) {
		return securityService.enableTwoFactor(jwt.getTokenValue(), userId(jwt), jwt.getClaimAsString("aal"));
	}

	@PostMapping("/security/2fa/recovery-codes")
	public RecoveryCodesResponse regenerateRecoveryCodes(@AuthenticationPrincipal Jwt jwt) {
		return securityService.regenerateRecoveryCodes(jwt.getTokenValue(), userId(jwt),
				jwt.getClaimAsString("aal"));
	}

	@PostMapping("/security/2fa/verify-recovery")
	public VerifyRecoveryCodeResponse verifyRecoveryCode(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody VerifyRecoveryCodeRequest request) {
		return securityService.verifyRecoveryCode(jwt.getTokenValue(), userId(jwt), request.code());
	}

	@DeleteMapping("/security/2fa")
	public TwoFactorStatusResponse disableTwoFactor(@AuthenticationPrincipal Jwt jwt) {
		return securityService.disableTwoFactor(jwt.getTokenValue(), userId(jwt), jwt.getClaimAsString("aal"));
	}

	// ---- D6-01: chính sách đổi mật khẩu định kỳ ----

	@GetMapping("/security/password-policy")
	public com.cxshield.backend.security.dto.SecurityDtos.PasswordPolicyResponse getPasswordPolicy(
			@AuthenticationPrincipal Jwt jwt) {
		return passwordPolicyService.getPolicy(jwt.getTokenValue(), userId(jwt));
	}

	@PostMapping("/security/password/verify")
	public VerifyPasswordResponse verifyCurrentPassword(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody VerifyPasswordRequest request) {
		passwordChangeService.verifyCurrentPassword(jwt.getClaimAsString("email"), request.password());
		return new VerifyPasswordResponse(true);
	}

	/**
	 * Đổi mật khẩu: backend xác thực mật khẩu hiện tại, tự đặt mật khẩu mới rồi mới ghi
	 * mốc chính sách (D6-01 · SCRUM-587).
	 */
	@PostMapping("/security/password/change")
	public com.cxshield.backend.security.dto.SecurityDtos.PasswordPolicyResponse changePassword(
			@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest request) {
		return passwordChangeService.changePassword(jwt.getClaimAsString("email"), userId(jwt),
				request.currentPassword(), request.newPassword());
	}

	/**
	 * Endpoint cũ chỉ ghi mốc mà không kiểm tra mật khẩu có đổi thật hay không — đã bỏ.
	 * Giữ lại để client cũ nhận thông báo rõ ràng thay vì 404 khó hiểu.
	 */
	@PostMapping("/security/password-changed")
	public com.cxshield.backend.security.dto.SecurityDtos.PasswordPolicyResponse markPasswordChanged() {
		throw new ApiException(HttpStatus.GONE, "PASSWORD_CHANGE_ENDPOINT_REPLACED",
				"Endpoint này đã ngừng dùng. Hãy đổi mật khẩu qua POST /api/v1/security/password/change.");
	}

	// ---- D6-01: khôi phục tài khoản qua SMS OTP (công khai) ----

	@PostMapping("/public/auth/recovery/request")
	public RecoveryChannelResponse requestRecovery(@Valid @RequestBody RecoveryChannelRequest request,
			@RequestHeader(value = "X-Forwarded-For", required = false) String forwardedFor,
			HttpServletRequest servletRequest) {
		// D6-01 / SCRUM-585: giới hạn theo IP để không dò được email hàng loạt.
		return recoveryService.requestCode(request.email(), clientIpResolver.resolve(servletRequest, forwardedFor));
	}

	@PostMapping("/public/auth/recovery/verify")
	public RecoveryVerifyResponse verifyRecovery(@Valid @RequestBody RecoveryVerifyRequest request) {
		return recoveryService.verifyAndReset(request.email(), request.code(), request.newPassword());
	}

	// ---- E32.2: SSO Domain Policy ----

	@GetMapping("/businesses/{businessId}/security/sso-domains")
	public SsoDomainListResponse listSsoDomains(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId) {
		return securityService.listSsoDomains(jwt.getTokenValue(), userId(jwt), businessId);
	}

	@PostMapping("/businesses/{businessId}/security/sso-domains")
	@ResponseStatus(HttpStatus.CREATED)
	public SsoDomainPolicyResponse addSsoDomain(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@Valid @RequestBody CreateSsoDomainRequest request) {
		return securityService.addSsoDomain(jwt.getTokenValue(), userId(jwt), businessId, request.allowedDomain());
	}

	@PostMapping("/businesses/{businessId}/security/sso-domains/{policyId}/verify")
	public SsoDomainPolicyResponse verifySsoDomain(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID policyId) {
		return securityService.verifySsoDomain(jwt.getTokenValue(), userId(jwt), businessId, policyId);
	}

	@PutMapping("/businesses/{businessId}/security/sso-enforce")
	public SsoDomainListResponse updateSsoEnforce(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@RequestBody UpdateSsoEnforceRequest request) {
		return securityService.updateSsoEnforce(jwt.getTokenValue(), userId(jwt), businessId,
				jwt.getClaimAsString("email"), request.enforceSso());
	}

	@DeleteMapping("/businesses/{businessId}/security/sso-domains/{policyId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void deleteSsoDomain(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId,
			@PathVariable UUID policyId) {
		securityService.deleteSsoDomain(jwt.getTokenValue(), userId(jwt), businessId, policyId);
	}

	@GetMapping("/public/auth/domain-policy")
	public DomainPolicyCheckResponse checkDomainPolicy(@RequestParam("email") String email) {
		return securityService.checkDomainPolicy(email);
	}

	@GetMapping("/security/sso-status")
	public SsoStatusResponse getSsoStatus(@AuthenticationPrincipal Jwt jwt) {
		return securityService.getSsoStatus(jwt.getTokenValue(), userId(jwt), jwt.getClaimAsString("email"),
				SsoClaims.authProvider(jwt));
	}

	// ---- E32.3: Login Sessions & Devices ----

	@PostMapping("/security/sessions/current")
	public LoginSessionItem registerCurrentSession(@AuthenticationPrincipal Jwt jwt,
			@RequestHeader(value = "User-Agent", required = false) String userAgent,
			@RequestHeader(value = "X-Forwarded-For", required = false) String forwardedFor,
			@RequestBody(required = false) RegisterSessionRequest request, HttpServletRequest servletRequest) {
		String ip = clientIpResolver.resolve(servletRequest, forwardedFor);
		String deviceName = request != null ? request.deviceName() : null;
		return securityService.registerCurrentSession(jwt.getTokenValue(), userId(jwt), authSessionId(jwt),
				deriveLoginMethod(jwt), userAgent, ip, deviceName);
	}

	@GetMapping("/security/sessions")
	public LoginSessionsResponse listSessions(@AuthenticationPrincipal Jwt jwt) {
		return securityService.listSessions(jwt.getTokenValue(), userId(jwt), authSessionId(jwt));
	}

	@DeleteMapping("/security/sessions/{sessionId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void revokeSession(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
		securityService.revokeSession(jwt.getTokenValue(), userId(jwt), sessionId, authSessionId(jwt),
				jwt.getClaimAsString("aal"));
	}

	@PostMapping("/security/sessions/revoke-others")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void revokeOtherSessions(@AuthenticationPrincipal Jwt jwt) {
		securityService.revokeOtherSessions(jwt.getTokenValue(), userId(jwt), authSessionId(jwt),
				jwt.getClaimAsString("aal"));
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

	private static String authSessionId(Jwt jwt) {
		return jwt.getClaimAsString("session_id");
	}

	static String deriveLoginMethod(Jwt jwt) {
		Object amrObj = jwt.getClaim("amr");
		boolean isOAuth = false;
		boolean hasTotp = false;
		if (amrObj instanceof List<?> list) {
			for (Object item : list) {
				if (item instanceof Map<?, ?> map) {
					Object method = map.get("method");
					if (method != null) {
						String m = method.toString().toLowerCase();
						if (m.contains("oauth")) {
							isOAuth = true;
						}
						if (m.contains("totp") || m.contains("mfa")) {
							hasTotp = true;
						}
					}
				}
			}
		}
		if (!hasTotp && "aal2".equalsIgnoreCase(jwt.getClaimAsString("aal"))) {
			hasTotp = true;
		}
		if (isOAuth) {
			return hasTotp ? "GOOGLE_OAUTH_2FA" : "GOOGLE_OAUTH";
		}
		return hasTotp ? "PASSWORD_2FA" : "PASSWORD";
	}

}
