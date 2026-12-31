import '../../core/api/api_client.dart';
import 'urgent_models.dart';

/// /api/v1/businesses/{b}/branches/{br}/urgent-alerts
class UrgentApi {
  UrgentApi(this._api);

  final ApiClient _api;

  String _base(String businessId, String branchId) => '/businesses/$businessId/branches/$branchId/urgent-alerts';

  Future<List<UrgentAlert>> list(String businessId, String branchId, {bool openOnly = false}) async {
    final data = await _api.get('${_base(businessId, branchId)}?openOnly=$openOnly&days=7') as List<dynamic>;
    return data.map((e) => UrgentAlert.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<void> acknowledge(String businessId, String branchId, String feedbackId, String note) =>
      _api.post('${_base(businessId, branchId)}/$feedbackId/acknowledge', {'note': note});

  Future<UrgentSettings> settings(String businessId, String branchId) async =>
      UrgentSettings.fromJson(await _api.get('${_base(businessId, branchId)}/settings') as Map<String, dynamic>);

  Future<UrgentSettings> saveSettings(String businessId, String branchId, UrgentSettings settings) async =>
      UrgentSettings.fromJson(
          await _api.put('${_base(businessId, branchId)}/settings', settings.toJson()) as Map<String, dynamic>);

  Future<List<UrgentDelivery>> test(String businessId, String branchId) async {
    final data = await _api.post('${_base(businessId, branchId)}/settings/test', {}) as List<dynamic>;
    return data.map((e) => UrgentDelivery.fromJson(e as Map<String, dynamic>)).toList();
  }
}
