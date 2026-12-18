import '../../core/api/api_client.dart';
import 'ai_digest_models.dart';

/// /api/v1/businesses/{b}/ai/digests
class AiDigestApi {
  AiDigestApi(this._api);

  final ApiClient _api;

  String _base(String businessId) => '/businesses/$businessId/ai/digests';

  Future<DigestSettings> settings(String businessId) async =>
      DigestSettings.fromJson(await _api.get('${_base(businessId)}/settings') as Map<String, dynamic>);

  Future<DigestSettings> saveSettings(String businessId, DigestSettings settings) async => DigestSettings.fromJson(
      await _api.put('${_base(businessId)}/settings', settings.toJson()) as Map<String, dynamic>);

  Future<List<Digest>> list(String businessId) async {
    final data = await _api.get(_base(businessId)) as List<dynamic>;
    return data.map((e) => Digest.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<(Digest, List<DigestDelivery>)> generate(String businessId, {required bool send}) async =>
      _result(await _api.post('${_base(businessId)}?send=$send', {}) as Map<String, dynamic>);

  Future<(Digest, List<DigestDelivery>)> send(String businessId, String digestId) async =>
      _result(await _api.post('${_base(businessId)}/$digestId/send', {}) as Map<String, dynamic>);

  (Digest, List<DigestDelivery>) _result(Map<String, dynamic> json) => (
        Digest.fromJson(json['digest'] as Map<String, dynamic>),
        (json['deliveries'] as List<dynamic>? ?? const [])
            .map((e) => DigestDelivery.fromJson(e as Map<String, dynamic>))
            .toList(),
      );
}
