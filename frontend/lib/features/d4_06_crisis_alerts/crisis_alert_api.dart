import '../../core/api/api_client.dart';

class CrisisAlertConfig {
  const CrisisAlertConfig({
    required this.branchId,
    required this.oneStarCount,
    required this.timeWindowMinutes,
    required this.satisfactionThreshold,
    required this.enabled,
  });

  factory CrisisAlertConfig.fromJson(Map<String, dynamic> json) => CrisisAlertConfig(
        branchId: json['branchId'] as String,
        oneStarCount: json['oneStarCount'] as int? ?? 3,
        timeWindowMinutes: json['timeWindowMinutes'] as int? ?? 30,
        satisfactionThreshold: (json['satisfactionThreshold'] as num?)?.toDouble() ?? 70,
        enabled: json['enabled'] as bool? ?? true,
      );

  final String branchId;
  final int oneStarCount;
  final int timeWindowMinutes;
  final double satisfactionThreshold;
  final bool enabled;
}

class CrisisAlertApi {
  CrisisAlertApi(this._api);

  final ApiClient _api;

  Future<CrisisAlertConfig> load(String branchId) async => CrisisAlertConfig.fromJson(
        await _api.get('/branches/$branchId/alert-rules/crisis') as Map<String, dynamic>,
      );

  Future<CrisisAlertConfig> save(
    String branchId, {
    required int oneStarCount,
    required int timeWindowMinutes,
    required double satisfactionThreshold,
    required bool enabled,
  }) async =>
      CrisisAlertConfig.fromJson(
        await _api.put('/branches/$branchId/alert-rules/crisis', {
          'oneStarCount': oneStarCount,
          'timeWindowMinutes': timeWindowMinutes,
          'satisfactionThreshold': satisfactionThreshold,
          'enabled': enabled,
        }) as Map<String, dynamic>,
      );
}
