import '../../core/api/api_client.dart';

/// SCRUM-293 (E31.2 / D5-06): Mô hình báo cáo tỷ lệ khách từng chê quay lại cơ sở.
class ReturningCustomerItem {
  const ReturningCustomerItem({
    required this.customerKey,
    required this.customerName,
    this.customerPhone,
    this.branchId,
    this.branchName,
    required this.initialStarRating,
    this.firstNegativeAt,
    required this.returnVisitCount,
    this.lastReturnAt,
    this.latestStarRating,
    required this.improvedToSatisfied,
    required this.daysToReturn,
  });

  factory ReturningCustomerItem.fromJson(Map<String, dynamic> json) => ReturningCustomerItem(
    customerKey: json['customerKey'] as String? ?? '',
    customerName: json['customerName'] as String? ?? 'Khách hàng',
    customerPhone: json['customerPhone'] as String?,
    branchId: json['branchId'] as String?,
    branchName: json['branchName'] as String?,
    initialStarRating: (json['initialStarRating'] as num?)?.toInt() ?? 1,
    firstNegativeAt: _parseDate(json['firstNegativeAt']),
    returnVisitCount: (json['returnVisitCount'] as num?)?.toInt() ?? 0,
    lastReturnAt: _parseDate(json['lastReturnAt']),
    latestStarRating: (json['latestStarRating'] as num?)?.toInt(),
    improvedToSatisfied: json['improvedToSatisfied'] == true,
    daysToReturn: (json['daysToReturn'] as num?)?.toInt() ?? 0,
  );

  final String customerKey;
  final String customerName;
  final String? customerPhone;
  final String? branchId;
  final String? branchName;
  final int initialStarRating;
  final DateTime? firstNegativeAt;
  final int returnVisitCount;
  final DateTime? lastReturnAt;
  final int? latestStarRating;
  final bool improvedToSatisfied;
  final int daysToReturn;
}

class ReturningCustomerReport {
  const ReturningCustomerReport({
    required this.businessId,
    this.branchId,
    required this.days,
    required this.totalDetractors,
    required this.returnedCount,
    required this.improvedToSatisfiedCount,
    required this.returnRatePercent,
    required this.recoveryRatePercent,
    required this.avgDaysToReturn,
    required this.returningCustomers,
  });

  factory ReturningCustomerReport.fromJson(Map<String, dynamic> json) => ReturningCustomerReport(
    businessId: json['businessId'] as String? ?? '',
    branchId: json['branchId'] as String?,
    days: (json['days'] as num?)?.toInt() ?? 90,
    totalDetractors: (json['totalDetractors'] as num?)?.toInt() ?? 0,
    returnedCount: (json['returnedCount'] as num?)?.toInt() ?? 0,
    improvedToSatisfiedCount: (json['improvedToSatisfiedCount'] as num?)?.toInt() ?? 0,
    returnRatePercent: (json['returnRatePercent'] as num?)?.toDouble() ?? 0.0,
    recoveryRatePercent: (json['recoveryRatePercent'] as num?)?.toDouble() ?? 0.0,
    avgDaysToReturn: (json['avgDaysToReturn'] as num?)?.toDouble() ?? 0.0,
    returningCustomers: (json['returningCustomers'] as List<dynamic>? ?? const [])
        .whereType<Map<String, dynamic>>()
        .map(ReturningCustomerItem.fromJson)
        .toList(),
  );

  final String businessId;
  final String? branchId;
  final int days;
  final int totalDetractors;
  final int returnedCount;
  final int improvedToSatisfiedCount;
  final double returnRatePercent;
  final double recoveryRatePercent;
  final double avgDaysToReturn;
  final List<ReturningCustomerItem> returningCustomers;
}

class ReturningCustomersApi {
  ReturningCustomersApi(this._api);

  final ApiClient _api;

  Future<ReturningCustomerReport> load({
    required String businessId,
    String? branchId,
    int days = 90,
  }) async {
    final query = <String, String>{
      'days': '$days',
      if (branchId != null && branchId.isNotEmpty) 'branchId': branchId,
    };
    final path = Uri(path: '/businesses/$businessId/reports/returning-detractors', queryParameters: query).toString();
    final raw = await _api.get(path);
    final data = (raw is Map<String, dynamic> && raw['data'] is Map<String, dynamic>)
        ? raw['data'] as Map<String, dynamic>
        : (raw as Map<String, dynamic>? ?? const {});
    return ReturningCustomerReport.fromJson(data);
  }
}

DateTime? _parseDate(Object? value) => value is String ? DateTime.tryParse(value)?.toLocal() : null;
