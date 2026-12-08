import '../../core/api/api_client.dart';

/// D6-10 / E36.1 — một cơ sở thuê bao nhìn từ console vận hành nền tảng.
class PlatformTenant {
  const PlatformTenant({
    required this.businessId,
    required this.name,
    this.industry,
    this.phone,
    this.businessStatus,
    this.planName,
    this.billingCycle,
    this.subscriptionStatus,
    this.startDate,
    this.endDate,
    this.daysRemaining,
    this.trial = false,
    this.trialEndDate,
    this.trialDaysRemaining,
    this.branchLimit,
    this.branchUsed = 0,
    this.qrLimit,
    this.qrUsed = 0,
    this.expiringSoon = false,
    this.overdue = false,
    this.state = 'NO_PLAN',
  });

  factory PlatformTenant.fromJson(Map<String, dynamic> json) => PlatformTenant(
    businessId: json['businessId'] as String? ?? '',
    name: json['name'] as String? ?? '—',
    industry: json['industry'] as String?,
    phone: json['phone'] as String?,
    businessStatus: json['businessStatus'] as String?,
    planName: json['planName'] as String?,
    billingCycle: json['billingCycle'] as String?,
    subscriptionStatus: json['subscriptionStatus'] as String?,
    startDate: _date(json['startDate']),
    endDate: _date(json['endDate']),
    daysRemaining: (json['daysRemaining'] as num?)?.toInt(),
    trial: json['trial'] == true,
    trialEndDate: _date(json['trialEndDate']),
    trialDaysRemaining: (json['trialDaysRemaining'] as num?)?.toInt(),
    branchLimit: (json['branchLimit'] as num?)?.toInt(),
    branchUsed: (json['branchUsed'] as num?)?.toInt() ?? 0,
    qrLimit: (json['qrLimit'] as num?)?.toInt(),
    qrUsed: (json['qrUsed'] as num?)?.toInt() ?? 0,
    expiringSoon: json['expiringSoon'] == true,
    overdue: json['overdue'] == true,
    state: json['state'] as String? ?? 'NO_PLAN',
  );

  final String businessId;
  final String name;
  final String? industry;
  final String? phone;
  final String? businessStatus;
  final String? planName;
  final String? billingCycle;
  final String? subscriptionStatus;
  final DateTime? startDate;
  final DateTime? endDate;
  final int? daysRemaining;
  final bool trial;
  final DateTime? trialEndDate;
  final int? trialDaysRemaining;
  final int? branchLimit;
  final int branchUsed;
  final int? qrLimit;
  final int qrUsed;
  final bool expiringSoon;
  final bool overdue;
  final String state;

  bool get suspended => state == 'SUSPENDED';

  /// Đã dùng hết hạn mức chi nhánh của gói.
  bool get branchLimitReached => branchLimit != null && branchUsed >= branchLimit!;

  /// Đã dùng hết hạn mức mã QR của gói.
  bool get qrLimitReached => qrLimit != null && qrUsed >= qrLimit!;
}

class TenantStats {
  const TenantStats({this.total = 0, this.byState = const {}});

  factory TenantStats.fromJson(Map<String, dynamic>? json) {
    if (json == null) return const TenantStats();
    final states = (json['byState'] as Map<String, dynamic>? ?? {})
        .map((key, value) => MapEntry(key, (value as num?)?.toInt() ?? 0));
    return TenantStats(total: (json['total'] as num?)?.toInt() ?? 0, byState: states);
  }

  final int total;
  final Map<String, int> byState;

  int operator [](String state) => byState[state] ?? 0;
}

class TenantApi {
  TenantApi(this.client);

  final ApiClient client;

  static dynamic _unwrap(dynamic json) {
    if (json is Map<String, dynamic> && json['data'] != null) return json['data'];
    return json;
  }

  Future<List<PlatformTenant>> list({String? state, String? search}) async {
    final query = <String, String>{
      if (state != null && state.isNotEmpty && state != 'ALL') 'state': state,
      if (search != null && search.trim().isNotEmpty) 'search': search.trim(),
    };
    final path = Uri(path: '/platform/tenants', queryParameters: query).toString();
    final data = _unwrap(await client.get(path));
    return (data as List<dynamic>? ?? const [])
        .map((item) => PlatformTenant.fromJson(item as Map<String, dynamic>))
        .toList();
  }

  Future<TenantStats> stats() async =>
      TenantStats.fromJson(_unwrap(await client.get('/platform/tenants/stats')) as Map<String, dynamic>?);

  Future<PlatformTenant> extend(String businessId, {required int days, String? note}) async {
    final data = _unwrap(
      await client.post('/platform/tenants/$businessId/extend', {'days': days, 'note': ?note}),
    );
    return PlatformTenant.fromJson(data as Map<String, dynamic>);
  }

  Future<PlatformTenant> suspend(String businessId, {String? reason}) async {
    final data = _unwrap(
      await client.post('/platform/tenants/$businessId/suspend', {'reason': ?reason}),
    );
    return PlatformTenant.fromJson(data as Map<String, dynamic>);
  }

  Future<PlatformTenant> reactivate(String businessId, {String? reason}) async {
    final data = _unwrap(
      await client.post('/platform/tenants/$businessId/reactivate', {'reason': ?reason}),
    );
    return PlatformTenant.fromJson(data as Map<String, dynamic>);
  }
}

DateTime? _date(dynamic value) =>
    value is String && value.isNotEmpty ? DateTime.tryParse(value) : null;
