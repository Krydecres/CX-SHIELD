import '../../core/api/api_client.dart';
import 'kpi_models.dart';

/// /api/v1/businesses/{b}/branches/{br}/kpi/...
class KpiApi {
  KpiApi(this._api);

  final ApiClient _api;

  String _base(String businessId, String branchId) => '/businesses/$businessId/branches/$branchId/kpi';

  Future<KpiSettings> settings(String businessId, String branchId, KpiScope scope) async {
    final data = await _api.get('${_base(businessId, branchId)}/settings?scope=${scope.code}');
    return KpiSettings.fromJson(data as Map<String, dynamic>);
  }

  Future<KpiSettings> saveSettings(String businessId, String branchId, KpiSettings settings) async {
    final data = await _api.put('${_base(businessId, branchId)}/settings', settings.toJson());
    return KpiSettings.fromJson(data as Map<String, dynamic>);
  }

  Future<KpiLeaderboard> leaderboard(String businessId, String branchId, KpiScope scope, KpiPeriod period,
      {int offset = 0}) async {
    final data = await _api.get(
        '${_base(businessId, branchId)}/leaderboard?scope=${scope.code}&period=${period.code}&offset=$offset');
    return KpiLeaderboard.fromJson(data as Map<String, dynamic>);
  }

  /// Trả về nội dung đã công bố và số kênh Zalo gửi thành công / tổng.
  Future<(String, int, int)> announce(String businessId, String branchId, KpiScope scope, KpiPeriod period,
      {int offset = 0}) async {
    final data = await _api.post(
      '${_base(businessId, branchId)}/leaderboard/announce?scope=${scope.code}&period=${period.code}&offset=$offset',
      {},
    ) as Map<String, dynamic>;
    final deliveries = (data['deliveries'] as List<dynamic>? ?? const []).cast<Map<String, dynamic>>();
    return (
      data['message'] as String? ?? '',
      deliveries.where((d) => d['sent'] == true).length,
      deliveries.length,
    );
  }
}
