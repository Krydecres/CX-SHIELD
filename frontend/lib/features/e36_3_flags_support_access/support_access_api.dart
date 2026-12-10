import '../../core/api/api_client.dart';

/// Một phiên truy cập hỗ trợ: mở cho đúng một cơ sở, có lý do và thời hạn.
class SupportGrant {
  const SupportGrant({
    required this.id,
    required this.businessId,
    required this.businessName,
    required this.reason,
    this.grantedAt,
    this.expiresAt,
    this.endedAt,
    this.state = 'ACTIVE',
  });

  factory SupportGrant.fromJson(Map<String, dynamic> json) => SupportGrant(
    id: json['id'] as String? ?? '',
    businessId: json['businessId'] as String? ?? '',
    businessName: json['businessName'] as String? ?? '—',
    reason: json['reason'] as String? ?? '',
    grantedAt: _date(json['grantedAt']),
    expiresAt: _date(json['expiresAt']),
    endedAt: _date(json['endedAt']),
    state: json['state'] as String? ?? 'ACTIVE',
  );

  final String id;
  final String businessId;
  final String businessName;
  final String reason;
  final DateTime? grantedAt;
  final DateTime? expiresAt;
  final DateTime? endedAt;
  final String state;

  bool get active => state == 'ACTIVE';

  /// Số phút còn lại của phiên đang mở; âm hoặc null khi đã đóng.
  int? get minutesLeft {
    if (!active || expiresAt == null) return null;
    return expiresAt!.difference(DateTime.now()).inMinutes;
  }
}

class SupportAccessApi {
  SupportAccessApi(this.client);

  final ApiClient client;

  static dynamic _unwrap(dynamic json) {
    if (json is Map<String, dynamic> && json['data'] != null) return json['data'];
    return json;
  }

  Future<List<SupportGrant>> list({String? state}) async {
    final path = Uri(
      path: '/platform/support-access',
      queryParameters: {if (state != null && state.isNotEmpty) 'state': state},
    ).toString();
    final data = _unwrap(await client.get(path));
    return (data as List<dynamic>? ?? const [])
        .map((item) => SupportGrant.fromJson(item as Map<String, dynamic>))
        .toList();
  }

  Future<SupportGrant> grant({
    required String businessId,
    required String reason,
    int minutes = 60,
    String? ticketId,
  }) async {
    final data = _unwrap(
      await client.post('/platform/support-access', {
        'businessId': businessId,
        'reason': reason,
        'minutes': minutes,
        'ticketId': ?ticketId,
      }),
    );
    return SupportGrant.fromJson(data as Map<String, dynamic>);
  }

  Future<SupportGrant> end(String grantId) async {
    final data = _unwrap(await client.post('/platform/support-access/$grantId/end', const {}));
    return SupportGrant.fromJson(data as Map<String, dynamic>);
  }

  /// Vào cơ sở dưới quyền hỗ trợ; backend ghi nhật ký và trả về cơ sở đang mở.
  Future<({String businessId, String businessName, DateTime? expiresAt})> enter(String grantId) async {
    final data = _unwrap(await client.post('/platform/support-access/$grantId/enter', const {}))
        as Map<String, dynamic>;
    return (
      businessId: data['businessId'] as String? ?? '',
      businessName: data['businessName'] as String? ?? '—',
      expiresAt: _date(data['expiresAt']),
    );
  }
}

DateTime? _date(dynamic value) =>
    value is String && value.isNotEmpty ? DateTime.tryParse(value)?.toLocal() : null;
