class TwoFactorStatus {
  const TwoFactorStatus({
    required this.enabled,
    required this.method,
    required this.remainingRecoveryCodes,
    this.enabledAt,
    this.lastVerifiedAt,
  });

  final bool enabled;
  final String method;
  final int remainingRecoveryCodes;
  final DateTime? enabledAt;
  final DateTime? lastVerifiedAt;

  factory TwoFactorStatus.fromJson(Map<String, dynamic> json) {
    return TwoFactorStatus(
      enabled: json['enabled'] as bool? ?? false,
      method: json['method'] as String? ?? 'TOTP',
      remainingRecoveryCodes: (json['remainingRecoveryCodes'] as num?)?.toInt() ?? 0,
      enabledAt: json['enabledAt'] != null ? DateTime.tryParse(json['enabledAt'].toString()) : null,
      lastVerifiedAt: json['lastVerifiedAt'] != null ? DateTime.tryParse(json['lastVerifiedAt'].toString()) : null,
    );
  }
}

class SsoDomainPolicy {
  const SsoDomainPolicy({
    required this.id,
    required this.businessId,
    required this.provider,
    required this.allowedDomain,
    required this.enforceSso,
    this.verificationToken,
    required this.status,
    this.verifiedAt,
    this.updatedAt,
    this.verifiedBy,
  });

  final String id;
  final String businessId;
  final String provider;
  final String allowedDomain;
  final bool enforceSso;
  final String? verificationToken;
  final String status;
  final DateTime? verifiedAt;
  final DateTime? updatedAt;
  final String? verifiedBy;

  bool get isVerified => status == 'VERIFIED';

  factory SsoDomainPolicy.fromJson(Map<String, dynamic> json) {
    return SsoDomainPolicy(
      id: json['id'] as String,
      businessId: json['businessId'] as String,
      provider: json['provider'] as String? ?? 'GOOGLE',
      allowedDomain: json['allowedDomain'] as String,
      enforceSso: json['enforceSso'] as bool? ?? false,
      verificationToken: json['verificationToken'] as String?,
      status: json['status'] as String? ?? 'PENDING',
      verifiedAt: json['verifiedAt'] != null ? DateTime.tryParse(json['verifiedAt'].toString()) : null,
      updatedAt: json['updatedAt'] != null ? DateTime.tryParse(json['updatedAt'].toString()) : null,
      verifiedBy: json['verifiedBy'] as String?,
    );
  }
}

class SsoDomainList {
  const SsoDomainList({required this.enforceSso, required this.domains});

  final bool enforceSso;
  final List<SsoDomainPolicy> domains;

  factory SsoDomainList.fromJson(Map<String, dynamic> json) {
    final rawList = json['domains'] as List<dynamic>? ?? const [];
    return SsoDomainList(
      enforceSso: json['enforceSso'] as bool? ?? false,
      domains: rawList.map((e) => SsoDomainPolicy.fromJson(e as Map<String, dynamic>)).toList(),
    );
  }
}

class SsoStatus {
  const SsoStatus({required this.satisfied, this.reason, this.allowedDomain});

  final bool satisfied;
  final String? reason;
  final String? allowedDomain;

  factory SsoStatus.fromJson(Map<String, dynamic> json) {
    return SsoStatus(
      satisfied: json['satisfied'] as bool? ?? true,
      reason: json['reason'] as String?,
      allowedDomain: json['allowedDomain'] as String?,
    );
  }
}

class DomainPolicyCheck {
  const DomainPolicyCheck({required this.hasPolicy, required this.googleRequired, this.allowedDomain});

  final bool hasPolicy;
  final bool googleRequired;
  final String? allowedDomain;

  factory DomainPolicyCheck.fromJson(Map<String, dynamic> json) {
    return DomainPolicyCheck(
      hasPolicy: json['hasPolicy'] as bool? ?? false,
      googleRequired: json['googleRequired'] as bool? ?? false,
      allowedDomain: json['allowedDomain'] as String?,
    );
  }
}

class LoginSessionItem {
  const LoginSessionItem({
    required this.id,
    required this.deviceName,
    required this.ipAddress,
    required this.loginMethod,
    required this.createdAt,
    required this.lastSeenAt,
    this.revokedAt,
    required this.current,
  });

  final String id;
  final String deviceName;
  final String ipAddress;
  final String loginMethod;
  final DateTime? createdAt;
  final DateTime? lastSeenAt;
  final DateTime? revokedAt;
  final bool current;

  bool get isRevoked => revokedAt != null;

  String get methodLabel => switch (loginMethod) {
    'PASSWORD_2FA' => 'Mật khẩu + 2FA',
    'GOOGLE_OAUTH_2FA' => 'Google OAuth + 2FA',
    'GOOGLE_OAUTH' => 'Google OAuth',
    _ => 'Mật khẩu',
  };

  factory LoginSessionItem.fromJson(Map<String, dynamic> json) {
    return LoginSessionItem(
      id: json['id'] as String,
      deviceName: json['deviceName'] as String? ?? 'Thiết bị',
      ipAddress: json['ipAddress'] as String? ?? 'Không rõ',
      loginMethod: json['loginMethod'] as String? ?? 'PASSWORD',
      createdAt: json['createdAt'] != null ? DateTime.tryParse(json['createdAt'].toString()) : null,
      lastSeenAt: json['lastSeenAt'] != null ? DateTime.tryParse(json['lastSeenAt'].toString()) : null,
      revokedAt: json['revokedAt'] != null ? DateTime.tryParse(json['revokedAt'].toString()) : null,
      current: json['current'] as bool? ?? false,
    );
  }
}

class PasswordPolicy {
  const PasswordPolicy({
    required this.changedAt,
    required this.expiresAt,
    required this.daysRemaining,
    required this.expired,
    required this.warning,
    required this.maxAgeDays,
  });

  final DateTime? changedAt;
  final DateTime? expiresAt;
  final int daysRemaining;
  final bool expired;
  final bool warning;
  final int maxAgeDays;

  bool get needsAttention => expired || warning;

  factory PasswordPolicy.fromJson(Map<String, dynamic> json) {
    return PasswordPolicy(
      changedAt: json['changedAt'] != null ? DateTime.tryParse(json['changedAt'].toString()) : null,
      expiresAt: json['expiresAt'] != null ? DateTime.tryParse(json['expiresAt'].toString()) : null,
      daysRemaining: (json['daysRemaining'] as num?)?.toInt() ?? 0,
      expired: json['expired'] as bool? ?? false,
      warning: json['warning'] as bool? ?? false,
      maxAgeDays: (json['maxAgeDays'] as num?)?.toInt() ?? 90,
    );
  }
}

class RecoveryChannelResult {
  const RecoveryChannelResult({
    required this.accepted,
    required this.channel,
    this.maskedPhone,
    required this.message,
  });

  final bool accepted;
  final String channel;
  final String? maskedPhone;
  final String message;

  bool get usesSms => channel == 'SMS';

  factory RecoveryChannelResult.fromJson(Map<String, dynamic> json) {
    return RecoveryChannelResult(
      accepted: json['accepted'] as bool? ?? false,
      channel: json['channel'] as String? ?? 'EMAIL',
      maskedPhone: json['maskedPhone'] as String?,
      message: json['message'] as String? ?? '',
    );
  }
}

class LoginSessionsData {
  const LoginSessionsData({required this.activeSessions, required this.recentHistory, this.anomalyWarning});

  final List<LoginSessionItem> activeSessions;
  final List<LoginSessionItem> recentHistory;
  final String? anomalyWarning;

  factory LoginSessionsData.fromJson(Map<String, dynamic> json) {
    final active = (json['activeSessions'] as List<dynamic>? ?? const [])
        .map((e) => LoginSessionItem.fromJson(e as Map<String, dynamic>))
        .toList();
    final history = (json['recentHistory'] as List<dynamic>? ?? const [])
        .map((e) => LoginSessionItem.fromJson(e as Map<String, dynamic>))
        .toList();
    return LoginSessionsData(
      activeSessions: active,
      recentHistory: history,
      anomalyWarning: json['anomalyWarning'] as String?,
    );
  }
}
