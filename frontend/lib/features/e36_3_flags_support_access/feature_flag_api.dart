import '../../core/api/api_client.dart';

/// Một dòng ghi đè cờ: theo gói (planId) hoặc theo cơ sở (businessId).
class FeatureFlagOverride {
  const FeatureFlagOverride({
    required this.id,
    required this.enabled,
    this.planId,
    this.businessId,
    this.businessName,
    this.reason,
    this.createdAt,
  });

  factory FeatureFlagOverride.fromJson(Map<String, dynamic> json) => FeatureFlagOverride(
    id: json['id'] as String? ?? '',
    enabled: json['enabled'] == true,
    planId: json['planId'] as String?,
    businessId: json['businessId'] as String?,
    businessName: json['businessName'] as String?,
    reason: json['reason'] as String?,
    createdAt: _date(json['createdAt']),
  );

  final String id;
  final bool enabled;
  final String? planId;
  final String? businessId;
  final String? businessName;
  final String? reason;
  final DateTime? createdAt;

  bool get isPlanLevel => planId != null;

  String get targetLabel => isPlanLevel ? 'Theo gói' : (businessName ?? 'Cơ sở');
}

class FeatureFlag {
  const FeatureFlag({
    required this.id,
    required this.key,
    this.description,
    this.defaultOn = false,
    this.overrides = const [],
  });

  factory FeatureFlag.fromJson(Map<String, dynamic> json) => FeatureFlag(
    id: json['id'] as String? ?? '',
    key: json['key'] as String? ?? '',
    description: json['description'] as String?,
    defaultOn: json['defaultOn'] == true,
    overrides: (json['overrides'] as List<dynamic>? ?? const [])
        .map((item) => FeatureFlagOverride.fromJson(item as Map<String, dynamic>))
        .toList(),
  );

  final String id;
  final String key;
  final String? description;
  final bool defaultOn;
  final List<FeatureFlagOverride> overrides;
}

/// Lựa chọn gói cho hộp thoại ghi đè.
class PlanOption {
  const PlanOption({required this.id, required this.name});

  final String id;
  final String name;
}

class FeatureFlagApi {
  FeatureFlagApi(this.client);

  final ApiClient client;

  static dynamic _unwrap(dynamic json) {
    if (json is Map<String, dynamic> && json['data'] != null) return json['data'];
    return json;
  }

  Future<List<FeatureFlag>> list() async {
    final data = _unwrap(await client.get('/platform/feature-flags'));
    return (data as List<dynamic>? ?? const [])
        .map((item) => FeatureFlag.fromJson(item as Map<String, dynamic>))
        .toList();
  }

  Future<FeatureFlag> create({required String key, String? description, bool defaultOn = false}) async {
    final data = _unwrap(
      await client.post('/platform/feature-flags', {
        'key': key,
        'description': ?description,
        'defaultOn': defaultOn,
      }),
    );
    return FeatureFlag.fromJson(data as Map<String, dynamic>);
  }

  Future<FeatureFlag> update(String flagId, {String? description, bool? defaultOn}) async {
    final data = _unwrap(
      await client.put('/platform/feature-flags/$flagId', {
        'description': ?description,
        'defaultOn': ?defaultOn,
      }),
    );
    return FeatureFlag.fromJson(data as Map<String, dynamic>);
  }

  Future<FeatureFlag> setOverride(
    String flagId, {
    String? businessId,
    String? planId,
    required bool enabled,
    String? reason,
  }) async {
    final data = _unwrap(
      await client.post('/platform/feature-flags/$flagId/overrides', {
        'businessId': ?businessId,
        'planId': ?planId,
        'enabled': enabled,
        'reason': ?reason,
      }),
    );
    return FeatureFlag.fromJson(data as Map<String, dynamic>);
  }

  Future<void> removeOverride(String overrideId) async {
    await client.delete('/platform/feature-flags/overrides/$overrideId');
  }

  Future<List<PlanOption>> plans() async {
    final data = _unwrap(await client.get('/plans'));
    return (data as List<dynamic>? ?? const [])
        .map((item) {
          final json = item as Map<String, dynamic>;
          return PlanOption(id: json['id'] as String? ?? '', name: json['name'] as String? ?? '—');
        })
        .where((plan) => plan.id.isNotEmpty)
        .toList();
  }
}

DateTime? _date(dynamic value) =>
    value is String && value.isNotEmpty ? DateTime.tryParse(value)?.toLocal() : null;
