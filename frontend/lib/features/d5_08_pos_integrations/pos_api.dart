import '../../core/api/api_client.dart';
import 'pos_models.dart';

/// Client cho /api/v1/businesses/{businessId}/branches/{branchId}/pos-integrations (OWNER / BRANCH_MANAGER).
class PosApi {
  PosApi(this._api);

  final ApiClient _api;

  String _base(String businessId, String branchId) => '/businesses/$businessId/branches/$branchId/pos-integrations';

  Future<List<PosProviderInfo>> providers() async {
    final data = await _api.get('/pos/providers') as List<dynamic>;
    return data.map((e) => PosProviderInfo.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<List<PosIntegration>> list(String businessId, String branchId) async {
    final data = await _api.get(_base(businessId, branchId)) as List<dynamic>;
    return data.map((e) => PosIntegration.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<PosIntegrationWithToken> create(String businessId, String branchId, PosIntegrationInput input) async {
    final data = await _api.post(_base(businessId, branchId), input.toJson());
    return PosIntegrationWithToken.fromJson(data as Map<String, dynamic>);
  }

  Future<PosIntegration> update(String businessId, String branchId, String id, PosIntegrationInput input) async {
    final data = await _api.put('${_base(businessId, branchId)}/$id', input.toJson());
    return PosIntegration.fromJson(data as Map<String, dynamic>);
  }

  Future<void> delete(String businessId, String branchId, String id) async {
    await _api.delete('${_base(businessId, branchId)}/$id');
  }

  Future<PosIntegrationWithToken> regenerateToken(String businessId, String branchId, String id) async {
    final data = await _api.post('${_base(businessId, branchId)}/$id/regenerate-token', {});
    return PosIntegrationWithToken.fromJson(data as Map<String, dynamic>);
  }

  Future<PosIntegrationWithToken> registerWebhook(String businessId, String branchId, String id) async {
    final data = await _api.post('${_base(businessId, branchId)}/$id/register-webhook', {});
    return PosIntegrationWithToken.fromJson(data as Map<String, dynamic>);
  }

  Future<PosConnectionTest> testConnection(String businessId, String branchId, String id) async {
    final data = await _api.post('${_base(businessId, branchId)}/$id/test-connection', {});
    return PosConnectionTest.fromJson(data as Map<String, dynamic>);
  }

  Future<PosSyncResult> sync(String businessId, String branchId, String id) async {
    final data = await _api.post('${_base(businessId, branchId)}/$id/sync', {});
    return PosSyncResult.fromJson(data as Map<String, dynamic>);
  }

  Future<PosTransaction> createTestInvoice(String businessId, String branchId, String id) async {
    final data = await _api.post('${_base(businessId, branchId)}/$id/test-invoice', {});
    return PosTransaction.fromJson(data as Map<String, dynamic>);
  }

  Future<List<PosTransaction>> transactions(String businessId, String branchId, String id, {int limit = 50}) async {
    final data = await _api.get('${_base(businessId, branchId)}/$id/transactions?limit=$limit') as List<dynamic>;
    return data.map((e) => PosTransaction.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<PosSurveySettings> surveySettings(String businessId, String branchId, String id) async {
    final data = await _api.get('${_base(businessId, branchId)}/$id/survey-settings');
    return PosSurveySettings.fromJson(data as Map<String, dynamic>);
  }

  Future<PosSurveySettings> saveSurveySettings(String businessId, String branchId, String id,
      {required String surveyMode, required int delayMinutes, required bool smsFallback, String? messageTemplate}) async {
    final data = await _api.put('${_base(businessId, branchId)}/$id/survey-settings', {
      'surveyMode': surveyMode,
      'delayMinutes': delayMinutes,
      'smsFallback': smsFallback,
      'messageTemplate': messageTemplate,
    });
    return PosSurveySettings.fromJson(data as Map<String, dynamic>);
  }
}
