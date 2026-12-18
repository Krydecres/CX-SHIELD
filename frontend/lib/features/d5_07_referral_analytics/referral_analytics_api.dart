import '../../core/api/api_client.dart';

/// SCRUM-295 (E25.3 / D5-07): Mô hình đại sứ thương hiệu & thống kê tỷ lệ chuyển đổi giới thiệu.
class ReferralAmbassador {
  const ReferralAmbassador({
    required this.rank,
    required this.referralId,
    this.referrerCustomerId,
    required this.referrerName,
    this.referrerPhone,
    required this.code,
    required this.clicks,
    required this.conversions,
    required this.conversionRatePercent,
    required this.status,
    this.lastConvertedAt,
  });

  factory ReferralAmbassador.fromJson(Map<String, dynamic> json) => ReferralAmbassador(
    rank: (json['rank'] as num?)?.toInt() ?? 0,
    referralId: json['referralId'] as String? ?? '',
    referrerCustomerId: json['referrerCustomerId'] as String?,
    referrerName: json['referrerName'] as String? ?? 'Khách hàng ẩn danh',
    referrerPhone: json['referrerPhone'] as String?,
    code: json['code'] as String? ?? '',
    clicks: (json['clicks'] as num?)?.toInt() ?? 0,
    conversions: (json['conversions'] as num?)?.toInt() ?? 0,
    conversionRatePercent: (json['conversionRatePercent'] as num?)?.toDouble() ?? 0.0,
    status: json['status'] as String? ?? 'PENDING',
    lastConvertedAt: json['lastConvertedAt'] is String
        ? DateTime.tryParse(json['lastConvertedAt'] as String)?.toLocal()
        : null,
  );

  final int rank;
  final String referralId;
  final String? referrerCustomerId;
  final String referrerName;
  final String? referrerPhone;
  final String code;
  final int clicks;
  final int conversions;
  final double conversionRatePercent;
  final String status;
  final DateTime? lastConvertedAt;
}

class ReferralAnalyticsSummary {
  const ReferralAnalyticsSummary({
    required this.businessId,
    this.branchId,
    required this.days,
    required this.totalReferrals,
    required this.totalClicks,
    required this.totalConversions,
    required this.conversionRatePercent,
    required this.topAmbassadors,
  });

  factory ReferralAnalyticsSummary.fromJson(Map<String, dynamic> json) => ReferralAnalyticsSummary(
    businessId: json['businessId'] as String? ?? '',
    branchId: json['branchId'] as String?,
    days: (json['days'] as num?)?.toInt() ?? 30,
    totalReferrals: (json['totalReferrals'] as num?)?.toInt() ?? 0,
    totalClicks: (json['totalClicks'] as num?)?.toInt() ?? 0,
    totalConversions: (json['totalConversions'] as num?)?.toInt() ?? 0,
    conversionRatePercent: (json['conversionRatePercent'] as num?)?.toDouble() ?? 0.0,
    topAmbassadors: (json['topAmbassadors'] as List<dynamic>? ?? const [])
        .whereType<Map<String, dynamic>>()
        .map(ReferralAmbassador.fromJson)
        .toList(),
  );

  final String businessId;
  final String? branchId;
  final int days;
  final int totalReferrals;
  final int totalClicks;
  final int totalConversions;
  final double conversionRatePercent;
  final List<ReferralAmbassador> topAmbassadors;
}

class ReferralAnalyticsApi {
  ReferralAnalyticsApi(this._api);

  final ApiClient _api;

  Future<ReferralAnalyticsSummary> load({
    required String businessId,
    String? branchId,
    int days = 30,
  }) async {
    final query = <String, String>{
      'days': '$days',
      if (branchId != null && branchId.isNotEmpty) 'branchId': branchId,
    };
    final path = Uri(path: '/businesses/$businessId/referrals/analytics', queryParameters: query).toString();
    final raw = await _api.get(path);
    final data = (raw is Map<String, dynamic> && raw['data'] is Map<String, dynamic>)
        ? raw['data'] as Map<String, dynamic>
        : (raw as Map<String, dynamic>? ?? const {});
    return ReferralAnalyticsSummary.fromJson(data);
  }
}
