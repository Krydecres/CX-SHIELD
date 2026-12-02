import '../../core/api/api_client.dart';
import 'api_keys_models.dart';

class ApiKeysApi {
  ApiKeysApi([ApiClient? client]) : _client = client ?? ApiClient();

  final ApiClient _client;

  Future<List<ApiKeyItem>> listKeys({
    required String businessId,
    required String branchId,
  }) async {
    final data = await _client.get(
      '/api/v1/businesses/$businessId/branches/$branchId/api-keys',
    );
    return (data as List<dynamic>)
        .map((e) => ApiKeyItem.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<CreatedApiKey> createKey({
    required String businessId,
    required String branchId,
    required String name,
  }) async {
    final data = await _client.post(
      '/api/v1/businesses/$businessId/branches/$branchId/api-keys',
      {'name': name},
    );
    return CreatedApiKey.fromJson(data as Map<String, dynamic>);
  }

  Future<ApiKeyItem> revokeKey({
    required String businessId,
    required String branchId,
    required String keyId,
  }) async {
    final data = await _client.post(
      '/api/v1/businesses/$businessId/branches/$branchId/api-keys/$keyId/revoke',
      const {},
    );
    return ApiKeyItem.fromJson(data as Map<String, dynamic>);
  }

  Future<CreatedApiKey> regenerateKey({
    required String businessId,
    required String branchId,
    required String keyId,
  }) async {
    final data = await _client.post(
      '/api/v1/businesses/$businessId/branches/$branchId/api-keys/$keyId/regenerate',
      const {},
    );
    return CreatedApiKey.fromJson(data as Map<String, dynamic>);
  }

  Future<List<ApiRequestLogItem>> listLogs({
    required String businessId,
    required String branchId,
    int limit = 50,
  }) async {
    final data = await _client.get(
      '/api/v1/businesses/$businessId/branches/$branchId/api-keys/logs?limit=$limit',
    );
    return (data as List<dynamic>)
        .map((e) => ApiRequestLogItem.fromJson(e as Map<String, dynamic>))
        .toList();
  }
}
