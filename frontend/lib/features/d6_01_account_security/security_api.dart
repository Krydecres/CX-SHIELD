import '../../core/api/api_client.dart';
import 'security_models.dart';

class SecurityApi {
  SecurityApi(this.client);

  final ApiClient client;

  Future<TwoFactorStatus> getTwoFactorStatus() async {
    final json = await client.get('/security/2fa') as Map<String, dynamic>;
    return TwoFactorStatus.fromJson(json);
  }

  Future<List<String>> enableTwoFactor() async {
    final json = await client.post('/security/2fa/enable', const {}) as Map<String, dynamic>;
    return (json['codes'] as List<dynamic>? ?? const []).map((e) => e.toString()).toList();
  }

  Future<List<String>> regenerateRecoveryCodes() async {
    final json = await client.post('/security/2fa/recovery-codes', const {}) as Map<String, dynamic>;
    return (json['codes'] as List<dynamic>? ?? const []).map((e) => e.toString()).toList();
  }

  Future<int> verifyRecoveryCode(String code) async {
    final json = await client.post('/security/2fa/verify-recovery', {'code': code}) as Map<String, dynamic>;
    return (json['remainingRecoveryCodes'] as num?)?.toInt() ?? 0;
  }

  Future<TwoFactorStatus> disableTwoFactor() async {
    final json = await client.delete('/security/2fa') as Map<String, dynamic>;
    return TwoFactorStatus.fromJson(json);
  }

  Future<SsoDomainList> listSsoDomains(String businessId) async {
    final json = await client.get('/businesses/$businessId/security/sso-domains') as Map<String, dynamic>;
    return SsoDomainList.fromJson(json);
  }

  Future<SsoDomainPolicy> addSsoDomain(String businessId, String domain) async {
    final json =
        await client.post('/businesses/$businessId/security/sso-domains', {'allowedDomain': domain})
            as Map<String, dynamic>;
    return SsoDomainPolicy.fromJson(json);
  }

  Future<SsoDomainPolicy> verifySsoDomain(String businessId, String policyId) async {
    final json =
        await client.post('/businesses/$businessId/security/sso-domains/$policyId/verify', const {})
            as Map<String, dynamic>;
    return SsoDomainPolicy.fromJson(json);
  }

  Future<SsoDomainList> updateSsoEnforce(String businessId, bool enforce) async {
    final json =
        await client.put('/businesses/$businessId/security/sso-enforce', {'enforceSso': enforce})
            as Map<String, dynamic>;
    return SsoDomainList.fromJson(json);
  }

  Future<void> deleteSsoDomain(String businessId, String policyId) async {
    await client.delete('/businesses/$businessId/security/sso-domains/$policyId');
  }

  Future<SsoStatus> getSsoStatus() async {
    final json = await client.get('/security/sso-status') as Map<String, dynamic>;
    return SsoStatus.fromJson(json);
  }

  Future<DomainPolicyCheck> checkDomainPolicy(String email) async {
    final encoded = Uri.encodeQueryComponent(email.trim());
    final json = await client.get('/public/auth/domain-policy?email=$encoded') as Map<String, dynamic>;
    return DomainPolicyCheck.fromJson(json);
  }

  Future<void> registerCurrentSession({String? deviceName}) async {
    await client.post('/security/sessions/current', {
      if (deviceName != null && deviceName.isNotEmpty) 'deviceName': deviceName,
    });
  }

  Future<LoginSessionsData> listSessions() async {
    final json = await client.get('/security/sessions') as Map<String, dynamic>;
    return LoginSessionsData.fromJson(json);
  }

  Future<void> revokeSession(String sessionId) async {
    await client.delete('/security/sessions/$sessionId');
  }

  Future<void> revokeOtherSessions() async {
    await client.post('/security/sessions/revoke-others', const {});
  }

  Future<void> verifyCurrentPassword(String password) async {
    await client.post('/security/password/verify', {'password': password});
  }

  Future<PasswordPolicy> getPasswordPolicy() async {
    final json = await client.get('/security/password-policy') as Map<String, dynamic>;
    return PasswordPolicy.fromJson(json);
  }

  /// SCRUM-587: đổi mật khẩu do backend thực hiện; trả về mốc chính sách mới.
  Future<PasswordPolicy> changePassword({
    required String currentPassword,
    required String newPassword,
  }) async {
    final json = await client.post('/security/password/change', {
      'currentPassword': currentPassword,
      'newPassword': newPassword,
    }) as Map<String, dynamic>;
    return PasswordPolicy.fromJson(json);
  }

  Future<RecoveryChannelResult> requestRecovery(String email) async {
    final json = await client.post('/public/auth/recovery/request', {'email': email})
        as Map<String, dynamic>;
    return RecoveryChannelResult.fromJson(json);
  }

  Future<void> verifyRecovery({
    required String email,
    required String code,
    required String newPassword,
  }) async {
    await client.post('/public/auth/recovery/verify', {
      'email': email,
      'code': code,
      'newPassword': newPassword,
    });
  }
}
