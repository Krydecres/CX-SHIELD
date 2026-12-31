import '../../core/api/api_client.dart';

class AbTestVariantModel {
  const AbTestVariantModel({
    required this.id,
    required this.variantKey,
    required this.trafficWeight,
    required this.headlineText,
    required this.ctaText,
    this.bannerImageUrl,
    required this.buttonPosition,
    required this.impressions,
    required this.surveyCompletions,
    required this.googleClicks,
    required this.completionRatePct,
    required this.googleCtrPct,
  });

  final String id;
  final String variantKey;
  final int trafficWeight;
  final String headlineText;
  final String ctaText;
  final String? bannerImageUrl;
  final String buttonPosition;
  final int impressions;
  final int surveyCompletions;
  final int googleClicks;
  final double completionRatePct;
  final double googleCtrPct;

  factory AbTestVariantModel.fromJson(Map<String, dynamic> json) {
    return AbTestVariantModel(
      id: json['id'] as String? ?? '',
      variantKey: json['variantKey'] as String? ?? 'A',
      trafficWeight: (json['trafficWeight'] as num?)?.toInt() ?? 50,
      headlineText: json['headlineText'] as String? ?? '',
      ctaText: json['ctaText'] as String? ?? '',
      bannerImageUrl: json['bannerImageUrl'] as String?,
      buttonPosition: json['buttonPosition'] as String? ?? 'BOTTOM',
      impressions: (json['impressions'] as num?)?.toInt() ?? 0,
      surveyCompletions: (json['surveyCompletions'] as num?)?.toInt() ?? 0,
      googleClicks: (json['googleClicks'] as num?)?.toInt() ?? 0,
      completionRatePct: (json['completionRatePct'] as num?)?.toDouble() ?? 0.0,
      googleCtrPct: (json['googleCtrPct'] as num?)?.toDouble() ?? 0.0,
    );
  }
}

class AbTestModel {
  const AbTestModel({
    required this.id,
    required this.businessId,
    this.branchId,
    required this.name,
    required this.status,
    this.winnerVariantKey,
    this.recommendedWinner,
    required this.variantA,
    required this.variantB,
  });

  final String id;
  final String businessId;
  final String? branchId;
  final String name;
  final String status;
  final String? winnerVariantKey;
  final String? recommendedWinner;
  final AbTestVariantModel variantA;
  final AbTestVariantModel variantB;

  factory AbTestModel.fromJson(Map<String, dynamic> json) {
    return AbTestModel(
      id: json['id'] as String? ?? '',
      businessId: json['businessId'] as String? ?? '',
      branchId: json['branchId'] as String?,
      name: json['name'] as String? ?? '',
      status: json['status'] as String? ?? 'RUNNING',
      winnerVariantKey: json['winnerVariantKey'] as String?,
      recommendedWinner: json['recommendedWinner'] as String?,
      variantA: AbTestVariantModel.fromJson(
        json['variantA'] as Map<String, dynamic>? ?? const {},
      ),
      variantB: AbTestVariantModel.fromJson(
        json['variantB'] as Map<String, dynamic>? ?? const {},
      ),
    );
  }
}

class AbTestListModel {
  const AbTestListModel({
    required this.items,
    required this.runningCount,
    required this.canManage,
  });

  final List<AbTestModel> items;
  final int runningCount;
  final bool canManage;

  factory AbTestListModel.fromJson(Map<String, dynamic> json) {
    final raw = json['items'] as List<dynamic>? ?? const [];
    return AbTestListModel(
      items: raw
          .whereType<Map<String, dynamic>>()
          .map(AbTestModel.fromJson)
          .toList(),
      runningCount: (json['runningCount'] as num?)?.toInt() ?? 0,
      canManage: json['canManage'] as bool? ?? false,
    );
  }
}

class AbTestApi {
  AbTestApi(this._api);

  final ApiClient _api;

  Future<AbTestListModel> listTests(String businessId) async {
    final data = await _api.get('/businesses/$businessId/ab-tests');
    return AbTestListModel.fromJson(data as Map<String, dynamic>);
  }

  Future<AbTestModel> createTest(
    String businessId,
    Map<String, dynamic> body,
  ) async {
    final data = await _api.post('/businesses/$businessId/ab-tests', body);
    return AbTestModel.fromJson(data as Map<String, dynamic>);
  }

  Future<AbTestModel> updateTest(
    String businessId,
    String testId,
    Map<String, dynamic> body,
  ) async {
    final data =
        await _api.put('/businesses/$businessId/ab-tests/$testId', body);
    return AbTestModel.fromJson(data as Map<String, dynamic>);
  }

  Future<AbTestModel> selectWinner(
    String businessId,
    String testId,
    String variantKey,
  ) async {
    final data = await _api.post(
      '/businesses/$businessId/ab-tests/$testId/select-winner?variantKey=${Uri.encodeQueryComponent(variantKey)}',
      const {},
    );
    return AbTestModel.fromJson(data as Map<String, dynamic>);
  }

  Future<void> deleteTest(String businessId, String testId) async {
    await _api.delete('/businesses/$businessId/ab-tests/$testId');
  }
}
