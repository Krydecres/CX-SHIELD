import '../../core/api/api_client.dart';

class BranchNpsComparisonModel {
  const BranchNpsComparisonModel({
    this.branchId,
    required this.branchName,
    required this.npsScore,
    required this.avgCsat,
    required this.totalResponses,
    required this.promoters,
    required this.passives,
    required this.detractors,
  });

  final String? branchId;
  final String branchName;
  final int npsScore;
  final double avgCsat;
  final int totalResponses;
  final int promoters;
  final int passives;
  final int detractors;

  factory BranchNpsComparisonModel.fromJson(Map<String, dynamic> json) {
    return BranchNpsComparisonModel(
      branchId: json['branchId'] as String?,
      branchName: json['branchName'] as String? ?? 'Chi nhánh',
      npsScore: (json['npsScore'] as num?)?.toInt() ?? 0,
      avgCsat: (json['avgCsat'] as num?)?.toDouble() ?? 0.0,
      totalResponses: (json['totalResponses'] as num?)?.toInt() ?? 0,
      promoters: (json['promoters'] as num?)?.toInt() ?? 0,
      passives: (json['passives'] as num?)?.toInt() ?? 0,
      detractors: (json['detractors'] as num?)?.toInt() ?? 0,
    );
  }
}

class PeriodTrendPointModel {
  const PeriodTrendPointModel({
    required this.periodLabel,
    required this.npsScore,
    required this.avgCsat,
    required this.totalResponses,
  });

  final String periodLabel;
  final int npsScore;
  final double avgCsat;
  final int totalResponses;

  factory PeriodTrendPointModel.fromJson(Map<String, dynamic> json) {
    return PeriodTrendPointModel(
      periodLabel: json['periodLabel'] as String? ?? '',
      npsScore: (json['npsScore'] as num?)?.toInt() ?? 0,
      avgCsat: (json['avgCsat'] as num?)?.toDouble() ?? 0.0,
      totalResponses: (json['totalResponses'] as num?)?.toInt() ?? 0,
    );
  }
}

class NpsAnalyticsModel {
  const NpsAnalyticsModel({
    required this.npsEnabled,
    required this.questionPrompt,
    required this.periodDays,
    required this.npsScore,
    this.previousNpsScore,
    this.deltaNps,
    required this.avgCsat,
    required this.totalResponses,
    required this.promoters,
    required this.passives,
    required this.detractors,
    required this.promoterPct,
    required this.passivePct,
    required this.detractorPct,
    required this.branches,
    required this.trend,
    required this.canManage,
  });

  final bool npsEnabled;
  final String questionPrompt;
  final int periodDays;
  final int npsScore;
  final int? previousNpsScore;
  final int? deltaNps;
  final double avgCsat;
  final int totalResponses;
  final int promoters;
  final int passives;
  final int detractors;
  final double promoterPct;
  final double passivePct;
  final double detractorPct;
  final List<BranchNpsComparisonModel> branches;
  final List<PeriodTrendPointModel> trend;
  final bool canManage;

  factory NpsAnalyticsModel.fromJson(Map<String, dynamic> json) {
    final rawBranches = json['branches'] as List<dynamic>? ?? const [];
    final rawTrend = json['trend'] as List<dynamic>? ?? const [];
    return NpsAnalyticsModel(
      npsEnabled: json['npsEnabled'] as bool? ?? true,
      questionPrompt: json['questionPrompt'] as String? ?? '',
      periodDays: (json['periodDays'] as num?)?.toInt() ?? 30,
      npsScore: (json['npsScore'] as num?)?.toInt() ?? 0,
      previousNpsScore: (json['previousNpsScore'] as num?)?.toInt(),
      deltaNps: (json['deltaNps'] as num?)?.toInt(),
      avgCsat: (json['avgCsat'] as num?)?.toDouble() ?? 0.0,
      totalResponses: (json['totalResponses'] as num?)?.toInt() ?? 0,
      promoters: (json['promoters'] as num?)?.toInt() ?? 0,
      passives: (json['passives'] as num?)?.toInt() ?? 0,
      detractors: (json['detractors'] as num?)?.toInt() ?? 0,
      promoterPct: (json['promoterPct'] as num?)?.toDouble() ?? 0.0,
      passivePct: (json['passivePct'] as num?)?.toDouble() ?? 0.0,
      detractorPct: (json['detractorPct'] as num?)?.toDouble() ?? 0.0,
      branches: rawBranches
          .whereType<Map<String, dynamic>>()
          .map(BranchNpsComparisonModel.fromJson)
          .toList(),
      trend: rawTrend
          .whereType<Map<String, dynamic>>()
          .map(PeriodTrendPointModel.fromJson)
          .toList(),
      canManage: json['canManage'] as bool? ?? false,
    );
  }
}

class NpsConfigModel {
  const NpsConfigModel({
    required this.businessId,
    required this.npsEnabled,
    required this.questionPrompt,
  });

  final String businessId;
  final bool npsEnabled;
  final String questionPrompt;

  factory NpsConfigModel.fromJson(Map<String, dynamic> json) {
    return NpsConfigModel(
      businessId: json['businessId'] as String? ?? '',
      npsEnabled: json['npsEnabled'] as bool? ?? true,
      questionPrompt: json['questionPrompt'] as String? ??
          'Bạn sẵn sàng giới thiệu chúng tôi cho bạn bè ở mức độ nào (0–10)?',
    );
  }
}

class SubmitNpsResultModel {
  const SubmitNpsResultModel({
    required this.id,
    required this.npsScore,
    this.csatRating,
    required this.segment,
  });

  final String id;
  final int npsScore;
  final int? csatRating;
  final String segment;

  factory SubmitNpsResultModel.fromJson(Map<String, dynamic> json) {
    return SubmitNpsResultModel(
      id: json['id'] as String? ?? '',
      npsScore: (json['npsScore'] as num?)?.toInt() ?? 0,
      csatRating: (json['csatRating'] as num?)?.toInt(),
      segment: json['segment'] as String? ?? 'PASSIVE',
    );
  }
}

class NpsApi {
  NpsApi(this._api);

  final ApiClient _api;

  Future<NpsAnalyticsModel> getAnalytics(
    String businessId, {
    int periodDays = 30,
    String? branchId,
  }) async {
    final branchParam = branchId != null && branchId.isNotEmpty
        ? '&branchId=${Uri.encodeQueryComponent(branchId)}'
        : '';
    final data = await _api.get(
      '/businesses/$businessId/nps/analytics?periodDays=$periodDays$branchParam',
    );
    return NpsAnalyticsModel.fromJson(data as Map<String, dynamic>);
  }

  Future<NpsConfigModel> updateSettings(
    String businessId, {
    required bool npsEnabled,
    String? questionPrompt,
  }) async {
    final data = await _api.put('/businesses/$businessId/nps/settings', {
      'npsEnabled': npsEnabled,
      'questionPrompt': ?questionPrompt,
    });
    return NpsConfigModel.fromJson(data as Map<String, dynamic>);
  }

  Future<NpsConfigModel> getPublicConfig(String businessId) async {
    final data = await _api.get('/public/nps/$businessId/config');
    return NpsConfigModel.fromJson(data as Map<String, dynamic>);
  }

  Future<SubmitNpsResultModel> submitPublicNps(
    String businessId,
    Map<String, dynamic> body,
  ) async {
    final data = await _api.post('/public/nps/$businessId/submit', body);
    return SubmitNpsResultModel.fromJson(data as Map<String, dynamic>);
  }
}
