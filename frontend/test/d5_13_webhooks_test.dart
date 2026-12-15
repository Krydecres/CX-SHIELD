import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/features/d5_13_api_keys/webhooks_api.dart';
import 'package:cx_shield/features/d5_13_api_keys/webhooks_models.dart';
import 'package:cx_shield/features/d5_13_api_keys/webhooks_tab.dart';

class _FakeWebhooksApi extends WebhooksApi {
  _FakeWebhooksApi() : super(ApiClient());

  final List<WebhookItem> items = [
    WebhookItem(
      id: 'wh-1',
      businessId: 'biz-1',
      branchId: 'br-1',
      name: 'Slack CSKH',
      targetType: 'SLACK',
      endpointUrlMasked: 'https://hooks.slack.com/***',
      hasAuthSecret: false,
      events: const ['new_review', 'one_star_alert'],
      isActive: true,
      createdAt: DateTime.parse('2026-12-02T05:00:00Z'),
      updatedAt: DateTime.parse('2026-12-02T05:00:00Z'),
    ),
  ];

  final List<WebhookDeliveryItem> deliveries = [
    WebhookDeliveryItem(
      id: 'del-1',
      webhookId: 'wh-1',
      eventType: 'one_star_alert',
      eventId: 'fb-1',
      status: 'SUCCESS',
      httpStatus: 200,
      attemptCount: 1,
      createdAt: DateTime.parse('2026-12-02T05:01:00Z'),
      deliveredAt: DateTime.parse('2026-12-02T05:01:01Z'),
    ),
  ];

  @override
  Future<List<WebhookItem>> listWebhooks({
    required String businessId,
    required String branchId,
  }) async =>
      List.of(items);

  @override
  Future<List<WebhookDeliveryItem>> listDeliveries({
    required String businessId,
    required String branchId,
    int limit = 50,
  }) async =>
      List.of(deliveries);

  @override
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
    final created = WebhookItem(
      id: 'wh-${items.length + 1}',
      businessId: businessId,
      branchId: branchId,
      name: name,
      targetType: targetType,
      endpointUrlMasked: 'https://discord.com/***',
      hasAuthSecret: false,
      events: events,
      isActive: isActive,
      createdAt: DateTime.now(),
      updatedAt: DateTime.now(),
    );
    items.add(created);
    return created;
  }

  @override
  Future<WebhookItem> toggleWebhook({
    required String businessId,
    required String branchId,
    required String webhookId,
    required bool isActive,
  }) async {
    final idx = items.indexWhere((e) => e.id == webhookId);
    final old = items[idx];
    final updated = WebhookItem(
      id: old.id,
      businessId: old.businessId,
      branchId: old.branchId,
      name: old.name,
      targetType: old.targetType,
      endpointUrlMasked: old.endpointUrlMasked,
      hasAuthSecret: old.hasAuthSecret,
      events: old.events,
      isActive: isActive,
      createdAt: old.createdAt,
      updatedAt: DateTime.now(),
    );
    items[idx] = updated;
    return updated;
  }

  @override
  Future<void> deleteWebhook({
    required String businessId,
    required String branchId,
    required String webhookId,
  }) async {
    items.removeWhere((e) => e.id == webhookId);
  }
}

void main() {
  testWidgets('WebhooksTab renders list, deliveries, create, toggle and delete', (
    tester,
  ) async {
    final api = _FakeWebhooksApi();
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: WebhooksTab(
            api: api,
            businessId: 'biz-1',
            branchId: 'br-1',
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Slack CSKH (SLACK)'), findsOneWidget);
    expect(find.textContaining('one_star_alert · SUCCESS (HTTP 200)'), findsOneWidget);

    await tester.tap(find.text('Thêm Webhook'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byType(TextField).at(0), 'Discord Alert');
    await tester.enterText(
      find.byType(TextField).at(1),
      'https://discord.com/api/webhooks/1/abc',
    );
    await tester.tap(find.text('Tạo Webhook'));
    await tester.pumpAndSettle();

    expect(find.text('Discord Alert (SLACK)'), findsOneWidget);

    await tester.tap(find.byIcon(Icons.pause_circle_outline).first);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Xác nhận'));
    await tester.pumpAndSettle();

    expect(find.text('Đang tắt'), findsOneWidget);

    await tester.tap(find.byIcon(Icons.delete_outline).first);
    await tester.pumpAndSettle();
    expect(find.text('Xóa Webhook?'), findsOneWidget);
    await tester.tap(find.text('Xóa'));
    await tester.pumpAndSettle();

    expect(find.text('Slack CSKH (SLACK)'), findsNothing);
    expect(find.text('Discord Alert (SLACK)'), findsOneWidget);
  });
}
