import '../../core/api/api_client.dart';
import 'webhooks_models.dart';

class WebhooksApi {
  WebhooksApi(this._api);

  final ApiClient _api;

  Future<List<WebhookItem>> listWebhooks({
    required String businessId,
    required String branchId,
  }) async {
    final data = await _api.get(
      '/api/v1/businesses/$businessId/branches/$branchId/webhooks',
    );
    final list = data as List<dynamic>;
    return list
        .map((e) => WebhookItem.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<WebhookItem> createWebhook({
    required String businessId,
    required String branchId,
    required String name,
    required String targetType,
    required String endpointUrl,
    String? authHeaderName,
    String? authSecret,
    required List<String> events,
    bool isActive = true,
  }) async {
    final data = await _api.post(
      '/api/v1/businesses/$businessId/branches/$branchId/webhooks',
      {
        'name': name,
        'targetType': targetType,
        'endpointUrl': endpointUrl,
        if (authHeaderName != null && authHeaderName.isNotEmpty)
          'authHeaderName': authHeaderName,
        if (authSecret != null && authSecret.isNotEmpty)
          'authSecret': authSecret,
        'events': events,
        'isActive': isActive,
      },
    );
    return WebhookItem.fromJson(data as Map<String, dynamic>);
  }

  Future<WebhookItem> updateWebhook({
    required String businessId,
    required String branchId,
    required String webhookId,
    required String name,
    required String targetType,
    required String endpointUrl,
    String? authHeaderName,
    String? authSecret,
    required List<String> events,
    required bool isActive,
  }) async {
    final data = await _api.put(
      '/api/v1/businesses/$businessId/branches/$branchId/webhooks/$webhookId',
      {
        'name': name,
        'targetType': targetType,
        'endpointUrl': endpointUrl,
        if (authHeaderName != null && authHeaderName.isNotEmpty)
          'authHeaderName': authHeaderName,
        if (authSecret != null && authSecret.isNotEmpty)
          'authSecret': authSecret,
        'events': events,
        'isActive': isActive,
      },
    );
    return WebhookItem.fromJson(data as Map<String, dynamic>);
  }

  Future<WebhookItem> toggleWebhook({
    required String businessId,
    required String branchId,
    required String webhookId,
    required bool isActive,
  }) async {
    final data = await _api.post(
      '/api/v1/businesses/$businessId/branches/$branchId/webhooks/$webhookId/toggle',
      {'isActive': isActive},
    );
    return WebhookItem.fromJson(data as Map<String, dynamic>);
  }

  Future<void> deleteWebhook({
    required String businessId,
    required String branchId,
    required String webhookId,
  }) async {
    await _api.delete(
      '/api/v1/businesses/$businessId/branches/$branchId/webhooks/$webhookId',
    );
  }

  Future<List<WebhookDeliveryItem>> listDeliveries({
    required String businessId,
    required String branchId,
    int limit = 50,
  }) async {
    final data = await _api.get(
      '/api/v1/businesses/$businessId/branches/$branchId/webhooks/deliveries?limit=$limit',
    );
    final list = data as List<dynamic>;
    return list
        .map((e) => WebhookDeliveryItem.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<WebhookDeliveryItem> testWebhook({
    required String businessId,
    required String branchId,
    required String webhookId,
  }) async {
    final data = await _api.post(
      '/api/v1/businesses/$businessId/branches/$branchId/webhooks/$webhookId/test',
      const {},
    );
    return WebhookDeliveryItem.fromJson(data as Map<String, dynamic>);
  }
}
