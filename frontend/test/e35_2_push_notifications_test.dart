import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/e35_2_push_notifications/notification_inbox_page.dart';
import 'package:cx_shield/features/e35_2_push_notifications/push_deep_link.dart';
import 'package:cx_shield/features/e35_2_push_notifications/push_messaging.dart';
import 'package:cx_shield/features/e35_2_push_notifications/push_notification_api.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => events.stream;
}

/// API giả: không gọi mạng, ghi lại thao tác để kiểm tra.
class FakePushApi extends PushNotificationApi {
  FakePushApi({required this.items, this.pushEnabled = true}) : super(ApiClient());

  final List<PushNotificationItem> items;
  final bool pushEnabled;
  final List<String> markedRead = [];
  final List<String> deleted = [];
  int markAllCalls = 0;
  ApiException? deleteError;

  @override
  Future<PushInbox> inbox({String? filter, int? limit}) async {
    final visible = filter == 'unread' ? items.where((item) => !item.read).toList() : items;
    return PushInbox(
      items: visible,
      unread: items.where((item) => !item.read).length,
      total: visible.length,
      pushEnabled: pushEnabled,
    );
  }

  @override
  Future<PushNotificationItem> markRead(String id) async {
    markedRead.add(id);
    final index = items.indexWhere((item) => item.id == id);
    final updated = items[index].copyWith(read: true, readAt: DateTime.now());
    items[index] = updated;
    return updated;
  }

  @override
  Future<int> markAllRead() async {
    markAllCalls++;
    final changed = items.where((item) => !item.read).length;
    for (var i = 0; i < items.length; i++) {
      if (!items[i].read) items[i] = items[i].copyWith(read: true, readAt: DateTime.now());
    }
    return changed;
  }

  @override
  Future<void> delete(String id) async {
    if (deleteError != null) throw deleteError!;
    deleted.add(id);
    items.removeWhere((item) => item.id == id);
  }
}

PushNotificationItem item({
  required String id,
  String title = 'Có góp ý mới cần xử lý',
  String body = 'Khách chấm 2 sao',
  String priority = 'NORMAL',
  String? deepLink,
  String? sourceType,
  String? sourceId,
  bool read = false,
}) => PushNotificationItem(
  id: id,
  title: title,
  body: body,
  priority: priority,
  deepLink: deepLink,
  sourceType: sourceType,
  sourceId: sourceId,
  read: read,
  createdAt: DateTime(2026, 12, 9, 8, 30),
);

void main() {
  const me = {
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
  };

  SessionController session() {
    final controller = SessionController(api: ApiClient(), auth: FakeAuth());
    controller.applyProfileForTesting(Me.fromJson(me));
    return controller;
  }

  Future<void> pumpPage(WidgetTester tester, SessionController controller, PushNotificationApi api) async {
    tester.view.physicalSize = const Size(1000, 1200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: NotificationInboxPage(session: controller, api: api)),
      ),
    );
    await tester.pumpAndSettle();
  }

  group('PushDeepLink', () {
    test('giữ nguyên đường dẫn nội bộ hợp lệ', () {
      expect(PushDeepLink.resolve(item(id: 'n1', deepLink: '/complaints/abc')), '/complaints/abc');
      expect(PushDeepLink.resolve(item(id: 'n2', deepLink: '/reviews')), '/reviews');
      expect(PushDeepLink.resolve(item(id: 'n3', deepLink: '/notifications')), '/notifications');
    });

    test('chặn đường dẫn ra ngoài ứng dụng', () {
      expect(PushDeepLink.resolve(item(id: 'n1', deepLink: 'https://evil.example/x')), isNull);
      expect(PushDeepLink.resolve(item(id: 'n2', deepLink: '//evil.example/x')), isNull);
      expect(PushDeepLink.resolve(item(id: 'n3', deepLink: 'javascript:alert(1)')), isNull);
      expect(PushDeepLink.resolve(item(id: 'n4', deepLink: '/unknown/screen')), isNull);
    });

    test('suy ra đường dẫn từ nguồn khi thiếu deep link', () {
      expect(PushDeepLink.resolve(item(id: 'n1', sourceType: 'COMPLAINT', sourceId: 'f1')), '/complaints/f1');
      expect(PushDeepLink.resolve(item(id: 'n2', sourceType: 'ALERT', sourceId: 'f2')), '/complaints/f2');
      expect(PushDeepLink.resolve(item(id: 'n3', sourceType: 'REVIEW', sourceId: 'r1')), '/reviews');
      expect(PushDeepLink.resolve(item(id: 'n4')), isNull);
    });
  });

  testWidgets('hiển thị thông báo, nhãn khẩn và số chưa đọc', (tester) async {
    final api = FakePushApi(
      items: [
        item(id: 'n1', priority: 'URGENT', deepLink: '/complaints/abc'),
        item(id: 'n2', title: 'Thông báo thường', read: true),
      ],
    );
    final controller = session();

    await pumpPage(tester, controller, api);

    expect(find.text('KHẨN'), findsOneWidget);
    expect(find.text('Có góp ý mới cần xử lý'), findsOneWidget);
    expect(find.text('Thông báo thường'), findsOneWidget);
    expect(find.text('Đọc tất cả (1)'), findsOneWidget);
    expect(find.text('Mở hồ sơ'), findsOneWidget);
    expect(controller.unreadNotifications, 1);
  });

  testWidgets('lọc chưa đọc chỉ hiện thông báo chưa đọc', (tester) async {
    final api = FakePushApi(
      items: [
        item(id: 'n1', priority: 'URGENT'),
        item(id: 'n2', title: 'Đã đọc rồi', read: true),
      ],
    );

    await pumpPage(tester, session(), api);
    await tester.tap(find.text('Chưa đọc'));
    await tester.pumpAndSettle();

    expect(find.text('Có góp ý mới cần xử lý'), findsOneWidget);
    expect(find.text('Đã đọc rồi'), findsNothing);
  });

  testWidgets('bấm thông báo không có đích thì đánh dấu đã đọc', (tester) async {
    final api = FakePushApi(items: [item(id: 'n1')]);
    final controller = session();

    await pumpPage(tester, controller, api);
    await tester.tap(find.text('Có góp ý mới cần xử lý'));
    await tester.pumpAndSettle();

    expect(api.markedRead, ['n1']);
    expect(controller.unreadNotifications, 0);
  });

  testWidgets('đọc tất cả gọi API và xoá số chưa đọc', (tester) async {
    final api = FakePushApi(items: [item(id: 'n1'), item(id: 'n2')]);
    final controller = session();

    await pumpPage(tester, controller, api);
    expect(controller.unreadNotifications, 2);

    await tester.tap(find.text('Đọc tất cả (2)'));
    await tester.pumpAndSettle();

    expect(api.markAllCalls, 1);
  });

  testWidgets('xoá một thông báo không mở deep link và cập nhật số chưa đọc', (tester) async {
    final api = FakePushApi(
      items: [
        item(id: 'n1', deepLink: '/complaints/abc'),
        item(id: 'n2', title: 'Thông báo thường'),
      ],
    );
    final controller = session();

    await pumpPage(tester, controller, api);
    await tester.tap(find.byTooltip('Xoá thông báo').first);
    await tester.pumpAndSettle();

    // Nút xoá nằm trong cùng hàng với vùng bấm mở hồ sơ: phải thắng gesture,
    // không được đánh dấu đã đọc rồi điều hướng đi chỗ khác.
    expect(api.deleted, ['n1']);
    expect(api.markedRead, isEmpty);
    expect(find.text('Có góp ý mới cần xử lý'), findsNothing);
    expect(find.text('Thông báo thường'), findsOneWidget);
    expect(controller.unreadNotifications, 1);
    expect(find.text('Đã xoá thông báo.'), findsOneWidget);
  });

  testWidgets('xoá lỗi thì giữ thông báo lại và báo lỗi', (tester) async {
    final api = FakePushApi(items: [item(id: 'n1')])
      ..deleteError = ApiException(statusCode: 403, code: 'FORBIDDEN', message: 'Không có quyền xoá.');

    await pumpPage(tester, session(), api);
    await tester.tap(find.byTooltip('Xoá thông báo'));
    await tester.pumpAndSettle();

    expect(api.deleted, isEmpty);
    expect(find.text('Có góp ý mới cần xử lý'), findsOneWidget);
    expect(find.text('Không có quyền xoá.'), findsOneWidget);
  });

  testWidgets('chưa cấu hình FCM thì báo thông báo chỉ nằm trong hộp thư', (tester) async {
    final api = FakePushApi(items: [item(id: 'n1')], pushEnabled: false);

    await pumpPage(tester, session(), api);

    expect(find.text('Chưa bật đẩy tới điện thoại'), findsOneWidget);
    expect(find.textContaining('chỉ nằm trong hộp thư'), findsOneWidget);
  });

  testWidgets('hộp thư rỗng hiện hướng dẫn thay vì màn trắng', (tester) async {
    await pumpPage(tester, session(), FakePushApi(items: []));

    expect(find.textContaining('Chưa có thông báo nào'), findsOneWidget);
  });

  group('thông báo hiện khi app đang mở', () {
    // Khi app ở foreground, FCM không tự hiện banner mà đẩy vào onMessage; app
    // phải tự dựng thông báo cục bộ. Lúc người dùng bấm vào banner đó, thứ duy
    // nhất còn lại là chuỗi payload — nên nó phải tự mang đủ deep link.
    test('payload có deep link hợp lệ thì mở đúng hồ sơ khiếu nại', () {
      final payload = jsonEncode({
        'notificationId': 'd8020c34-e1c9-42d3-9295-cb5b97001d54',
        'title': 'Khách vừa chấm 2 sao',
        'body': 'Cần xử lý ngay',
        'category': 'COMPLAINT',
        'priority': 'URGENT',
        'deepLink': '/complaints/11111111-2222-3333-4444-555555555555',
        'sourceType': 'complaint',
      });

      expect(
        PushMessaging.pathFromPayload(payload),
        '/complaints/11111111-2222-3333-4444-555555555555',
      );
    });

    test('không có deep link thì suy ra từ nguồn', () {
      final payload = jsonEncode({
        'notificationId': 'n1',
        'title': 'Đánh giá mới',
        'priority': 'NORMAL',
        'sourceType': 'REVIEW',
        'sourceId': 'abc',
      });

      expect(PushMessaging.pathFromPayload(payload), '/reviews');
    });

    test('payload bị sửa để trỏ ra ngoài thì bị bỏ qua', () {
      for (final evil in [
        'https://evil.example/steal',
        '//evil.example/steal',
        'javascript:alert(1)',
        '/admin/delete-everything',
      ]) {
        final payload = jsonEncode({'deepLink': evil, 'sourceType': 'COMPLAINT'});
        expect(PushMessaging.pathFromPayload(payload), isNull, reason: evil);
      }
    });

    test('payload hỏng hoặc rỗng không làm app văng', () {
      expect(PushMessaging.pathFromPayload(null), isNull);
      expect(PushMessaging.pathFromPayload(''), isNull);
      expect(PushMessaging.pathFromPayload('{khong-phai-json'), isNull);
      expect(PushMessaging.pathFromPayload('[1,2,3]'), isNull);
    });
  });
}
