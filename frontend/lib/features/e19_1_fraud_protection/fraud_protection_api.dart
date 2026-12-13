import '../../core/api/api_client.dart';

/// SCRUM-166 (E19.1): cấu hình giới hạn rate-limit hiện tại của cơ sở.
class RateLimitSettings {
  const RateLimitSettings({
    required this.businessId,
    required this.publicRequestsPerMinute,
    required this.feedbackRequestsPerMinute,
  });

  factory RateLimitSettings.fromJson(Map<String, dynamic> json) => RateLimitSettings(
        businessId: json['businessId'] as String? ?? '',
        publicRequestsPerMinute: (json['publicRequestsPerMinute'] as num?)?.toInt() ?? 0,
        feedbackRequestsPerMinute: (json['feedbackRequestsPerMinute'] as num?)?.toInt() ?? 0,
      );

  final String businessId;
  final int publicRequestsPerMinute;
  final int feedbackRequestsPerMinute;
}

/// SCRUM-166 (E19.1): một IP đang bị chặn (blockedUntil null = chặn vĩnh viễn).
class BlockedIp {
  const BlockedIp({
    required this.id,
    this.businessId,
    required this.ipAddress,
    this.reason,
    this.blockedUntil,
    this.createdAt,
  });

  factory BlockedIp.fromJson(Map<String, dynamic> json) => BlockedIp(
        id: json['id'] as String? ?? '',
        businessId: json['businessId'] as String?,
        ipAddress: json['ipAddress'] as String? ?? '',
        reason: json['reason'] as String?,
        blockedUntil: _date(json['blockedUntil']),
        createdAt: _date(json['createdAt']),
      );

  final String id;
  final String? businessId;
  final String ipAddress;
  final String? reason;
  final DateTime? blockedUntil;
  final DateTime? createdAt;
}

/// Client cho /api/v1/businesses/{businessId}/security/fraud (chỉ OWNER/ADMIN).
class FraudProtectionApi {
  FraudProtectionApi(this.client);

  final ApiClient client;

  String _base(String businessId) => '/businesses/$businessId/security/fraud';

  static dynamic _unwrap(dynamic json) {
    if (json is Map<String, dynamic> && json['data'] != null) return json['data'];
    return json;
  }

  Future<RateLimitSettings> getSettings(String businessId) async => RateLimitSettings.fromJson(
        _unwrap(await client.get('${_base(businessId)}/rate-limit')) as Map<String, dynamic>,
      );

  Future<RateLimitSettings> updateSettings(
    String businessId, {
    required int publicRequestsPerMinute,
    required int feedbackRequestsPerMinute,
  }) async =>
      RateLimitSettings.fromJson(
        _unwrap(await client.put('${_base(businessId)}/rate-limit', {
          'publicRequestsPerMinute': publicRequestsPerMinute,
          'feedbackRequestsPerMinute': feedbackRequestsPerMinute,
        })) as Map<String, dynamic>,
      );

  Future<List<BlockedIp>> listBlocked(String businessId) async {
    final data = _unwrap(await client.get('${_base(businessId)}/blocked-ips'));
    return (data as List<dynamic>? ?? const [])
        .map((item) => BlockedIp.fromJson(item as Map<String, dynamic>))
        .toList();
  }

  Future<BlockedIp> blockIp(
    String businessId, {
    required String ipAddress,
    String? reason,
    int? blockedForHours,
  }) async =>
      BlockedIp.fromJson(
        _unwrap(await client.post('${_base(businessId)}/blocked-ips', {
          'ipAddress': ipAddress,
          'reason': reason,
          'blockedForHours': blockedForHours,
        })) as Map<String, dynamic>,
      );

  Future<void> unblockIp(String businessId, String blockedIpId) async {
    await client.delete('${_base(businessId)}/blocked-ips/$blockedIpId');
  }
}

DateTime? _date(dynamic value) =>
    value is String && value.isNotEmpty ? DateTime.tryParse(value)?.toLocal() : null;
