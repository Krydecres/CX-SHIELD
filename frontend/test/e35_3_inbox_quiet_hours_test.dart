import 'dart:async';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/e35_2_push_notifications/notification_inbox_page.dart';
import 'package:cx_shield/features/e35_2_push_notifications/push_notification_api.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final _events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => _events.stream;
}

class _FakeE353Api extends PushNotificationApi {
  _FakeE353Api({required this.items, required this.prefs}) : super(ApiClient());

  final List<PushNotificationItem> items;
  List<NotificationPreference> prefs;
  int savePrefsCalls = 0;

  PushInbox _buildInbox({String? filter, String? category}) {
    var visible = List<PushNotificationItem>.from(items);
    if (filter == 'unread') {
      visible = visible.where((i) => !i.read).toList();
    } else if (filter == 'pinned') {
      visible = visible.where((i) => i.pinned).toList();
    }
    if (category != null && category.isNotEmpty) {
      visible = visible.where((i) => i.category.toUpperCase() == category.toUpperCase()).toList();
    }
    visible.sort((a, b) => (a.pinned ? 0 : 1).compareTo(b.pinned ? 0 : 1));
    return PushInbox(
      items: visible,
      unread: items.where((i) => !i.read).length,
      total: visible.length,
      pushEnabled: true,
      pinnedCount: items.where((i) => i.pinned).length,
    );
  }

  @override
  Future<PushInbox> inbox({String? filter, int? limit}) async => _buildInbox(filter: filter);

  @override
  Future<PushInbox> inboxByCategory({String? filter, String? category, int? limit}) async =>
      _buildInbox(filter: filter, category: category);

  @override
  Future<PushNotificationItem> togglePin(String id, {bool? pinned}) async {
    final idx = items.indexWhere((i) => i.id == id);
    final nextPinned = pinned ?? !items[idx].pinned;
    items[idx] = items[idx].copyWith(
      pinned: nextPinned,
      pinnedAt: nextPinned ? DateTime(2026, 12, 10, 9, 0) : null,
    );
    return items[idx];
  }

  @override
  Future<List<NotificationPreference>> getPreferences() async => prefs;

  @override
  Future<List<NotificationPreference>> savePreferences(List<NotificationPreference> updated) async {
    savePrefsCalls++;
    prefs = updated;
    return prefs;
  }
}

SessionController _session() {
  final controller = SessionController(api: ApiClient(), auth: _FakeAuth());
  controller.applyProfileForTesting(
    Me.fromJson({
      'userId': 'u1',
      'email': 'owner@example.com',
      'onboarded': true,
      'memberships': [
        {
          'membershipId': 'm1',
          'role': 'OWNER',
          'business': {'id': 'biz', 'brandName': 'Maison'},
        },
      ],
    }),
  );
  return controller;
}

void main() {
  testWidgets('SCRUM-493 (E35.3): filter by category, pin task and filter pinned items', (tester) async {
    tester.view.physicalSize = const Size(1200, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final api = _FakeE353Api(
      items: [
        PushNotificationItem(
          id: 'n1',
          title: 'Khiếu nại bàn 04',
          body: 'Khách phản ánh món nguội',
          category: 'COMPLAINT',
          priority: 'URGENT',
          createdAt: DateTime(2026, 12, 10, 8, 0),
        ),
        PushNotificationItem(
          id: 'n2',
          title: 'Đánh giá Google 5 sao',
          body: 'Khách khen phục vụ nhanh',
          category: 'REVIEW',
          priority: 'NORMAL',
          createdAt: DateTime(2026, 12, 10, 8, 30),
        ),
      ],
      prefs: const [],
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: NotificationInboxPage(session: _session(), api: api)),
      ),
    );
    await tester.pumpAndSettle();

    // Lọc theo loại Đánh giá -> chỉ còn n2
    await tester.tap(find.byKey(const Key('notif-cat-REVIEW')));
    await tester.pumpAndSettle();
    expect(find.text('Đánh giá Google 5 sao'), findsOneWidget);
    expect(find.text('Khiếu nại bàn 04'), findsNothing);

    // Trở về Mọi loại và ghim n1
    await tester.tap(find.byKey(const Key('notif-cat-ALL')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('notif-pin-button-n1')));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('notif-pinned-badge-n1')), findsOneWidget);

    // Lọc Đã ghim -> chỉ còn n1
    await tester.tap(find.byKey(const Key('notif-filter-pinned')));
    await tester.pumpAndSettle();
    expect(find.text('Khiếu nại bàn 04'), findsOneWidget);
    expect(find.text('Đánh giá Google 5 sao'), findsNothing);
  });

  testWidgets('SCRUM-493 (E35.3): open Quiet Hours panel, apply 22:00-07:00 preset and save', (tester) async {
    tester.view.physicalSize = const Size(1200, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final api = _FakeE353Api(
      items: const [],
      prefs: const [
        NotificationPreference(category: 'COMPLAINT', label: 'Khiếu nại & góp ý 1–3 sao'),
        NotificationPreference(category: 'REVIEW', label: 'Đánh giá công khai'),
      ],
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: NotificationInboxPage(session: _session(), api: api)),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const Key('notif-quiet-hours-toggle')));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('notif-quiet-hours-panel')), findsOneWidget);
    expect(find.byKey(const Key('quiet-card-COMPLAINT')), findsOneWidget);
    expect(find.byKey(const Key('quiet-card-REVIEW')), findsOneWidget);

    await tester.tap(find.byKey(const Key('quiet-hours-preset-night')));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const Key('quiet-hours-save-button')));
    await tester.pumpAndSettle();

    expect(api.savePrefsCalls, 1);
    expect(api.prefs.every((p) => p.quietFrom == '22:00' && p.quietTo == '07:00'), isTrue);
    expect(find.text('Đã lưu cài đặt giờ yên tĩnh.'), findsOneWidget);
  });
}
