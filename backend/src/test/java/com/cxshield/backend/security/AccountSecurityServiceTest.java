package com.cxshield.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.cxshield.backend.account.AccountRepository;
import com.cxshield.backend.account.AccountRepository.BusinessRow;
import com.cxshield.backend.account.AccountRepository.MembershipRow;
import com.cxshield.backend.account.AccountRepository.RoleRef;
import com.cxshield.backend.common.ApiException;
import com.cxshield.backend.security.dto.SecurityDtos.DomainPolicyCheckResponse;
import com.cxshield.backend.security.dto.SecurityDtos.LoginSessionItem;
import com.cxshield.backend.security.dto.SecurityDtos.LoginSessionsResponse;
import com.cxshield.backend.security.dto.SecurityDtos.RecoveryCodesResponse;
import com.cxshield.backend.security.dto.SecurityDtos.SsoDomainListResponse;
import com.cxshield.backend.security.dto.SecurityDtos.SsoDomainPolicyResponse;
import com.cxshield.backend.security.dto.SecurityDtos.TwoFactorStatusResponse;
import com.cxshield.backend.security.dto.SecurityDtos.VerifyRecoveryCodeResponse;

@ExtendWith(MockitoExtension.class)
class AccountSecurityServiceTest {

	@Mock
	private AccountRepository accountRepository;

	@Mock
	private DnsTxtVerifier dnsTxtVerifier;

	private SecurityRepository securityRepository;
	private AccountSecurityService service;

	private final UUID userId = UUID.randomUUID();
	private final UUID businessId = UUID.randomUUID();
	private final String token = "test-jwt";

	@BeforeEach
	void setUp() {
		securityRepository = new SecurityRepository();
		service = new AccountSecurityService(securityRepository, accountRepository, dnsTxtVerifier, false,
				new SecureRandom(), Clock.fixed(Instant.parse("2026-12-07T12:00:00Z"), ZoneOffset.UTC));
	}

	private void mockMembership(String role) {
		when(accountRepository.findActiveMemberships(token, userId)).thenReturn(List.of(new MembershipRow(
				UUID.randomUUID(), businessId, "ACTIVE", new RoleRef(role),
				new BusinessRow(businessId, "Maison", "Maison Coffee", "F&B", "0901234567", null, "#1E40AF"))));
	}

	@Test
	void twoFactorLifecycle_enableVerifyOneTimeRecoveryAndDisable() {
		assertThat(service.getTwoFactorStatus(token, userId).enabled()).isFalse();

		RecoveryCodesResponse enabled = service.enableTwoFactor(token, userId, "aal2");
		assertThat(enabled.codes()).hasSize(8);

		TwoFactorStatusResponse status = service.getTwoFactorStatus(token, userId);
		assertThat(status.enabled()).isTrue();
		assertThat(status.remainingRecoveryCodes()).isEqualTo(8);

		String firstCode = enabled.codes().getFirst();
		VerifyRecoveryCodeResponse verify = service.verifyRecoveryCode(token, userId, firstCode.toLowerCase());
		assertThat(verify.verified()).isTrue();
		assertThat(verify.remainingRecoveryCodes()).isEqualTo(7);

		// One-time use: reusing same recovery code fails
		assertThatThrownBy(() -> service.verifyRecoveryCode(token, userId, firstCode))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Mã dự phòng");

		RecoveryCodesResponse regenerated = service.regenerateRecoveryCodes(token, userId, "aal2");
		assertThat(regenerated.codes()).hasSize(8);
		assertThat(service.getTwoFactorStatus(token, userId).remainingRecoveryCodes()).isEqualTo(8);

		TwoFactorStatusResponse disabled = service.disableTwoFactor(token, userId, "aal2");
		assertThat(disabled.enabled()).isFalse();
		assertThat(disabled.remainingRecoveryCodes()).isZero();
	}

	@Test
	void enableTwoFactor_rejectsAal1Session() {
		assertThatThrownBy(() -> service.enableTwoFactor(token, userId, "aal1"))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("xác thực mã 6 số");
	}

	@Test
	void twoFactorSatisfied_onlyAfterAal2OrRecentRecovery() {
		// Chưa bật 2FA: phiên AAL1 vẫn được dùng bình thường.
		assertThat(service.isTwoFactorSatisfied(userId, "aal1")).isTrue();

		RecoveryCodesResponse enabled = service.enableTwoFactor(token, userId, "aal2");

		// Đã bật 2FA: AAL1 bị chặn, AAL2 đi qua.
		assertThat(service.isTwoFactorSatisfied(userId, "aal1")).isFalse();
		assertThat(service.isTwoFactorSatisfied(userId, "aal2")).isTrue();

		// Vừa xác thực mã dự phòng: AAL1 được dùng trong cửa sổ 15 phút.
		service.verifyRecoveryCode(token, userId, enabled.codes().getFirst());
		assertThat(service.isTwoFactorSatisfied(userId, "aal1")).isTrue();
	}

	@Test
	void ssoDomainFlow_addVerifyEnforceAndCheckPolicy() {
		mockMembership("OWNER");

		SsoDomainPolicyResponse added = service.addSsoDomain(token, userId, businessId, "https://NhaKhoa.vn/");
		assertThat(added.allowedDomain()).isEqualTo("nhakhoa.vn");
		assertThat(added.status()).isEqualTo("PENDING");
		assertThat(added.verificationToken()).startsWith("cx-shield-verify=");

		// Cannot enforce before any domain is verified
		assertThatThrownBy(() -> service.updateSsoEnforce(token, userId, businessId, "owner@nhakhoa.vn", true))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("xác minh");

		// Fails when DNS TXT does not contain token
		when(dnsTxtVerifier.lookupTxtRecords("nhakhoa.vn")).thenReturn(List.of("v=spf1 include:_spf.google.com ~all"));
		assertThatThrownBy(() -> service.verifySsoDomain(token, userId, businessId, added.id()))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("DNS TXT");

		// Succeeds when DNS TXT contains token
		when(dnsTxtVerifier.lookupTxtRecords("nhakhoa.vn")).thenReturn(List.of(added.verificationToken()));
		SsoDomainPolicyResponse verified = service.verifySsoDomain(token, userId, businessId, added.id());
		assertThat(verified.status()).isEqualTo("VERIFIED");
		assertThat(verified.verifiedBy()).isEqualTo(userId);

		SsoDomainListResponse enforced = service.updateSsoEnforce(token, userId, businessId, "owner@nhakhoa.vn", true);
		assertThat(enforced.enforceSso()).isTrue();

		DomainPolicyCheckResponse check = service.checkDomainPolicy("staff@nhakhoa.vn");
		assertThat(check.hasPolicy()).isTrue();
		assertThat(check.googleRequired()).isTrue();
		assertThat(check.allowedDomain()).isEqualTo("nhakhoa.vn");
	}

	@Test
	void ssoEnforce_rejectsOwnerEmailOutsideVerifiedDomainButStillAllowsDisable() {
		mockMembership("OWNER");
		SsoDomainPolicyResponse added = service.addSsoDomain(token, userId, businessId, "nhakhoa.vn");
		when(dnsTxtVerifier.lookupTxtRecords("nhakhoa.vn")).thenReturn(List.of(added.verificationToken()));
		service.verifySsoDomain(token, userId, businessId, added.id());

		assertThatThrownBy(() -> service.updateSsoEnforce(token, userId, businessId, "owner@gmail.com", true))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("không thuộc domain");

		// Disable luôn được phép, kể cả khi email owner không thuộc domain.
		SsoDomainListResponse disabled = service.updateSsoEnforce(token, userId, businessId, "owner@gmail.com", false);
		assertThat(disabled.enforceSso()).isFalse();
	}

	@Test
	void ssoStatus_blocksPasswordAndForeignDomainWhenEnforced() {
		mockMembership("OWNER");
		SsoDomainPolicyResponse added = service.addSsoDomain(token, userId, businessId, "nhakhoa.vn");
		when(dnsTxtVerifier.lookupTxtRecords("nhakhoa.vn")).thenReturn(List.of(added.verificationToken()));
		service.verifySsoDomain(token, userId, businessId, added.id());
		service.updateSsoEnforce(token, userId, businessId, "owner@nhakhoa.vn", true);

		assertThat(service.getSsoStatus(token, userId, "staff@nhakhoa.vn", "google").satisfied()).isTrue();
		assertThat(service.getSsoStatus(token, userId, "staff@nhakhoa.vn", "email").satisfied()).isFalse();
		assertThat(service.getSsoStatus(token, userId, "staff@gmail.com", "google").satisfied()).isFalse();
	}

	@Test
	void addSsoDomain_rejectsNonOwner() {
		mockMembership("BRANCH_MANAGER");
		assertThatThrownBy(() -> service.addSsoDomain(token, userId, businessId, "company.vn"))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("chủ cơ sở");
	}

	@Test
	void loginSessions_registerDetectAnomalyRevokeAndBlockRevokedSession() {
		LoginSessionItem s1 = service.registerCurrentSession(token, userId, "auth-1", "PASSWORD_2FA",
				"Mozilla/5.0 (Windows NT 10.0) Chrome/130.0.0.0", "113.161.10.2", null);
		LoginSessionItem s2 = service.registerCurrentSession(token, userId, "auth-2", "GOOGLE_OAUTH",
				"Mozilla/5.0 (iPhone; CPU iPhone OS 17_0) Safari/604.1", "14.187.22.5", null);

		assertThat(s1.deviceName()).isEqualTo("Chrome · Windows");
		assertThat(s2.deviceName()).isEqualTo("Safari · iOS");

		LoginSessionsResponse listed = service.listSessions(token, userId, "auth-1");
		assertThat(listed.activeSessions()).hasSize(2);
		assertThat(listed.anomalyWarning()).contains("113.161.10.2");

		// Cannot revoke current session directly
		assertThatThrownBy(() -> service.revokeSession(token, userId, s1.id(), "auth-1", "aal2"))
			.isInstanceOf(ApiException.class);

		service.revokeSession(token, userId, s2.id(), "auth-1", "aal2");
		assertThat(service.listSessions(token, userId, "auth-1").activeSessions()).hasSize(1);

		// Revoked auth session cannot register/continue
		assertThatThrownBy(() -> service.registerCurrentSession(token, userId, "auth-2", "GOOGLE_OAUTH", "", "14.187.22.5", null))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("thu hồi");
	}

	// SCRUM-589: phiên không xác định được IP phải được coi là "không rõ", không phải
	// một địa chỉ thứ hai — nếu không sẽ luôn báo động giả trên UI D6-03.
	@Test
	void unknownIpIsNotCountedAsSecondAddressForAnomalyWarning() {
		service.registerCurrentSession(token, userId, "auth-1", "PASSWORD_2FA",
				"Mozilla/5.0 (Windows NT 10.0) Chrome/130.0.0.0", "113.161.10.2", null);
		LoginSessionItem noIp = service.registerCurrentSession(token, userId, "auth-2", "GOOGLE_OAUTH",
				"Mozilla/5.0 (iPhone; CPU iPhone OS 17_0) Safari/604.1", null, null);

		assertThat(noIp.ipAddress()).isEqualTo(AccountSecurityService.UNKNOWN_IP);

		LoginSessionsResponse listed = service.listSessions(token, userId, "auth-1");
		assertThat(listed.activeSessions()).hasSize(2);
		assertThat(listed.anomalyWarning()).isNull();
	}

	@Test
	void blankIpIsNotCountedAsSecondAddressForAnomalyWarning() {
		service.registerCurrentSession(token, userId, "auth-1", "PASSWORD_2FA", "", "113.161.10.2", null);
		service.registerCurrentSession(token, userId, "auth-2", "GOOGLE_OAUTH", "", "   ", null);

		assertThat(service.listSessions(token, userId, "auth-1").anomalyWarning()).isNull();
	}

	@Test
	void anomalyWarningStillFiresForTwoRealAddresses() {
		service.registerCurrentSession(token, userId, "auth-1", "PASSWORD_2FA", "", "113.161.10.2", null);
		service.registerCurrentSession(token, userId, "auth-2", "GOOGLE_OAUTH", "", "14.187.22.5", null);

		assertThat(service.listSessions(token, userId, "auth-1").anomalyWarning())
			.contains("113.161.10.2")
			.contains("14.187.22.5");
	}

	// SCRUM-590: JWT thiếu claim session_id không được phép thu hồi sạch mọi phiên.
	@Test
	void revokeOtherSessionsWithoutSessionIdIsRejectedAndKeepsSessions() {
		service.registerCurrentSession(token, userId, "auth-1", "PASSWORD_2FA", "", "113.161.10.2", null);
		service.registerCurrentSession(token, userId, "auth-2", "GOOGLE_OAUTH", "", "14.187.22.5", null);

		assertThatThrownBy(() -> service.revokeOtherSessions(token, userId, null, "aal2"))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Không xác định được phiên");
		assertThatThrownBy(() -> service.revokeOtherSessions(token, userId, "   ", "aal2"))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("Không xác định được phiên");

		assertThat(service.listSessions(token, userId, "auth-1").activeSessions()).hasSize(2);
	}

	@Test
	void revokeOtherSessionsWithSessionIdRevokesOnlyTheOthers() {
		LoginSessionItem current = service.registerCurrentSession(token, userId, "auth-1", "PASSWORD_2FA", "",
				"113.161.10.2", null);
		service.registerCurrentSession(token, userId, "auth-2", "GOOGLE_OAUTH", "", "14.187.22.5", null);

		service.revokeOtherSessions(token, userId, "auth-1", "aal2");

		List<LoginSessionItem> remaining = service.listSessions(token, userId, "auth-1").activeSessions();
		assertThat(remaining).hasSize(1);
		assertThat(remaining.getFirst().id()).isEqualTo(current.id());
	}

	@Test
	void sensitiveActionsRequireAal2WhenTwoFactorEnabled() {
		service.enableTwoFactor(token, userId, "aal2");

		assertThatThrownBy(() -> service.regenerateRecoveryCodes(token, userId, "aal1"))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("xác thực 2FA");
		assertThatThrownBy(() -> service.disableTwoFactor(token, userId, "aal1"))
			.isInstanceOf(ApiException.class)
			.hasMessageContaining("xác thực 2FA");

		assertThat(service.regenerateRecoveryCodes(token, userId, "aal2").codes()).hasSize(8);
	}

	@Test
	void recoveryCodeVerificationGrantsShortLivedStrongAuth() {
		service.enableTwoFactor(token, userId, "aal2");
		RecoveryCodesResponse codes = service.regenerateRecoveryCodes(token, userId, "aal2");
		service.verifyRecoveryCode(token, userId, codes.codes().getFirst());

		// Vừa xác thực mã dự phòng nên aal1 vẫn được phép trong cửa sổ 15 phút.
		assertThat(service.regenerateRecoveryCodes(token, userId, "aal1").codes()).hasSize(8);
	}

}
