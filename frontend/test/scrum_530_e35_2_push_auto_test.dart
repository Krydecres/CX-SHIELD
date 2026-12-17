import 'dart:async';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/e35_2_push_notifications/notification_inbox_page.dart';
import 'package:cx_shield/features/e35_2_push_notifications/push_deep_link.dart';
import 'package:cx_shield/features/e35_2_push_notifications/push_notification_api.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();
  @override
  Stream<AuthState> get onAuthStateChange => events.stream;
}

class _FakePushApi extends PushNotificationApi {
  _FakePushApi(this.items, {this.pushEnabled = false}) : super(ApiClient());

  final List<PushNotificationItem> items;
  final bool pushEnabled;
  final List<String> marked = [];
  int markAllCount = 0;

  @override
  Future<PushInbox> inbox({String? filter, int? limit}) async {
    final visible = filter == 'unread' ? items.where((e) => !e.read).toList() : items;
    return PushInbox(
      items: visible,
      unread: items.where((e) => !e.read).length,
      total: visible.length,
      pushEnabled: pushEnabled,
    );
  }

  @override
  Future<PushNotificationItem> markRead(String id) async {
    marked.add(id);
    final idx = items.indexWhere((e) => e.id == id);
    items[idx] = items[idx].copyWith(read: true, readAt: DateTime.now());
    return items[idx];
  }

  @override
  Future<int> markAllRead() async {
    markAllCount++;
    var changed = 0;
    for (var i = 0; i < items.length; i++) {
      if (!items[i].read) {
        items[i] = items[i].copyWith(read: true, readAt: DateTime.now());
        changed++;
      }
    }
    return changed;
  }
}

SessionController _session() {
  final s = SessionController(api: ApiClient(), auth: _FakeAuth());
  s.applyProfileForTesting(
    Me.fromJson({
      'userId': 'u1',
      'email': 'owner@cxshield.test',
      'onboarded': true,
      'memberships': [
        {'membershipId': 'm1', 'role': 'OWNER', 'business': {'id': 'biz1', 'brandName': 'QA Cafe'}},
      ],
    }),
  );
  return s;
}

void main() {
  group('SCRUM-530 E35.2 Push Notifications & Deep Link Automation', () {
    test('TC01 PushDeepLink.resolve chap nhan route noi bo va chan URL doc hai', () {
      PushNotificationItem make(String? link, {String? sourceType, String? sourceId}) => PushNotificationItem(
            id: 'x',
            title: 'T',
            body: 'B',
            priority: 'NORMAL',
            deepLink: link,
            sourceType: sourceType,
            sourceId: sourceId,
            read: false,
            createdAt: DateTime(2026, 12, 15),
          );

      expect(PushDeepLink.resolve(make('/complaints/abc-123')), '/complaints/abc-123');
      expect(PushDeepLink.resolve(make('/reviews')), '/reviews');
      expect(PushDeepLink.resolve(make('https://evil.example/phish')), isNull);
      expect(PushDeepLink.resolve(make('//evil.example/x')), isNull);
      expect(PushDeepLink.resolve(make('javascript:alert(1)')), isNull);
      expect(PushDeepLink.resolve(make(null, sourceType: 'COMPLAINT', sourceId: 'fb-9')), '/complaints/fb-9');
    });

    testWidgets('TC02 hien thong bao KHAN va banner khi chua bat FCM', (tester) async {
      tester.view.physicalSize = const Size(1100, 900);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);

      final api = _FakePushApi([
        PushNotificationItem(
          id: 'n1',
          title: 'Khach danh gia 1 sao',
          body: 'Can goi lai ngay',
          priority: 'URGENT',
          deepLink: '/complaints/c-99',
          read: false,
          createdAt: DateTime(2026, 12, 15, 21, 0),
        ),
      ], pushEnabled: false);

      await tester.pumpWidget(
        MaterialApp(theme: AppTheme.light(), home: Scaffold(body: NotificationInboxPage(session: _session(), api: api))),
      );
      await tester.pumpAndSettle();

      expect(find.text('Khach danh gia 1 sao'), findsOneWidget);
      expect(find.text('KHẨN'), findsOneWidget);
      expect(find.textContaining('Chưa bật đẩy tới điện thoại'), findsOneWidget);
    });

    testWidgets('TC03 bam Doc tat ca cap nhat trang thai toan bo thong bao', (tester) async {
      tester.view.physicalSize = const Size(1100, 900);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);

      final api = _FakePushApi([
        PushNotificationItem(
          id: 'n1',
          title: 'Alert 1',
          body: 'Body 1',
          priority: 'NORMAL',
          read: false,
          createdAt: DateTime(2026, 12, 15, 20, 0),
        ),
      ], pushEnabled: true);

      await tester.pumpWidget(
        MaterialApp(theme: AppTheme.light(), home: Scaffold(body: NotificationInboxPage(session: _session(), api: api))),
      );
      await tester.pumpAndSettle();

      await tester.tap(find.textContaining('Đọc tất cả'));
      await tester.pumpAndSettle();

      expect(api.markAllCount, 1);
      expect(api.items.first.read, isTrue);
    });
  });
}
