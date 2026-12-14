import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/e36_3_flags_support_access/flags_support_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => events.stream;
}

void main() {
  const me = {
    'userId': 'u1',
    'email': 'ops@example.com',
    'onboarded': true,
    'memberships': [
      {
        'membershipId': 'm1',
        'role': 'OWNER',
        'business': {'id': 'biz', 'brandName': 'Maison'},
      },
    ],
  };

  const flags = [
    {
      'id': 'f1',
      'key': 'mobile_app',
      'description': 'Ứng dụng di động',
      'defaultOn': true,
      'overrides': [
        {
          'id': 'o1',
          'businessId': 'b1',
          'businessName': 'Maison Coffee',
          'enabled': false,
          'reason': 'Tắt thử',
        },
      ],
    },
    {'id': 'f2', 'key': 'saas_metrics', 'description': 'Bảng doanh thu SaaS', 'defaultOn': false, 'overrides': <Object>[]},
  ];

  const grants = [
    {
      'id': 'g1',
      'businessId': 'b1',
      'businessName': 'Maison Coffee',
      'reason': 'Tái hiện lỗi in QR',
      'grantedAt': '2026-12-08T03:00:00Z',
      'expiresAt': '2099-12-08T04:00:00Z',
      'state': 'ACTIVE',
    },
  ];

  const tenants = [
    {
      'businessId': 'b1',
      'name': 'Maison Coffee',
      'state': 'ACTIVE',
      'branchUsed': 1,
      'qrUsed': 2,
    },
  ];

  (SessionController, List<http.Request>) build() {
    final log = <http.Request>[];
    final client = MockClient((request) async {
      log.add(request);
      final path = request.url.path;
      Object? body;
      if (request.method == 'GET' && path == '/api/v1/platform/feature-flags') body = flags;
      if (request.method == 'GET' && path == '/api/v1/platform/support-access') body = grants;
      if (request.method == 'GET' && path == '/api/v1/platform/tenants') body = tenants;
      if (request.method == 'GET' && path == '/api/v1/plans') {
        body = [
          {'id': 'p1', 'name': 'Cơ bản'},
        ];
      }
      if (request.method == 'PUT' || (request.method == 'POST' && !path.endsWith('/end'))) {
        body = flags.first;
      }
      if (path.endsWith('/end')) body = grants.first;
      if (body == null) {
        return http.Response.bytes(utf8.encode(jsonEncode({'message': 'x'})), 404);
      }
      return http.Response.bytes(
        utf8.encode(jsonEncode({'success': true, 'data': body})),
        200,
      );
    });
    final session = SessionController(
      api: ApiClient(baseUrl: 'http://api.test', accessToken: () => 'token', httpClient: client),
      auth: FakeAuth(),
    );
    session.applyProfileForTesting(Me.fromJson(me));
    return (session, log);
  }

  Future<void> pumpPage(WidgetTester tester, SessionController session) async {
    tester.view.physicalSize = const Size(1200, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: PlatformFlagsPage(session: session)),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets('hiển thị cờ, mặc định và ghi đè hiện có', (tester) async {
    final (session, _) = build();
    await pumpPage(tester, session);

    expect(tester.takeException(), isNull);
    expect(find.text('mobile_app'), findsOneWidget);
    expect(find.text('saas_metrics'), findsOneWidget);
    expect(find.textContaining('Maison Coffee · tắt'), findsOneWidget);
    expect(find.text('Mặc định bật'), findsOneWidget);
  });

  testWidgets('bật tắt mặc định gọi PUT cập nhật cờ', (tester) async {
    final (session, log) = build();
    await pumpPage(tester, session);

    await tester.tap(find.byType(Switch).first);
    await tester.pumpAndSettle();

    final put = log.where((request) => request.method == 'PUT').toList();
    expect(put, hasLength(1));
    expect(put.first.url.path, '/api/v1/platform/feature-flags/f1');
    expect(jsonDecode(put.first.body)['defaultOn'], false);
  });

  testWidgets('thêm ghi đè theo cơ sở gửi đúng businessId', (tester) async {
    final (session, log) = build();
    await pumpPage(tester, session);

    await tester.tap(find.widgetWithText(TextButton, 'Thêm ghi đè').first);
    await tester.pumpAndSettle();

    await tester.tap(find.byType(DropdownButtonFormField<String>).last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Maison Coffee').last);
    await tester.pumpAndSettle();

    await tester.tap(find.widgetWithText(FilledButton, 'Lưu'));
    await tester.pumpAndSettle();

    final post = log.where((request) => request.method == 'POST' && request.url.path.endsWith('/overrides')).toList();
    expect(post, hasLength(1));
    expect(post.first.url.path, '/api/v1/platform/feature-flags/f1/overrides');
    final body = jsonDecode(post.first.body) as Map<String, dynamic>;
    expect(body['businessId'], 'b1');
    expect(body['enabled'], true);
  });

  testWidgets('tab truy cập hỗ trợ liệt kê phiên và kết thúc được', (tester) async {
    final (session, log) = build();
    await pumpPage(tester, session);

    await tester.tap(find.text('Truy cập hỗ trợ'));
    await tester.pumpAndSettle();

    expect(find.text('Maison Coffee'), findsOneWidget);
    expect(find.text('Đang mở'), findsOneWidget);
    expect(find.text('Tái hiện lỗi in QR'), findsOneWidget);

    await tester.tap(find.widgetWithText(TextButton, 'Kết thúc'));
    await tester.pumpAndSettle();

    final ended = log.where((request) => request.url.path.endsWith('/end')).toList();
    expect(ended, hasLength(1));
    expect(ended.first.url.path, '/api/v1/platform/support-access/g1/end');
  });

  testWidgets('mở phiên hỗ trợ bắt buộc lý do tối thiểu 5 ký tự', (tester) async {
    final (session, log) = build();
    await pumpPage(tester, session);

    await tester.tap(find.text('Truy cập hỗ trợ'));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(FilledButton, 'Mở phiên hỗ trợ'));
    await tester.pumpAndSettle();

    await tester.tap(find.byType(DropdownButtonFormField<String>).last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Maison Coffee').last);
    await tester.pumpAndSettle();

    await tester.enterText(find.widgetWithText(TextField, 'Lý do hỗ trợ'), 'lỗi');
    await tester.tap(find.widgetWithText(FilledButton, 'Mở phiên'));
    await tester.pumpAndSettle();

    expect(find.textContaining('ít nhất 5 ký tự'), findsOneWidget);
    expect(log.where((request) => request.method == 'POST' && request.url.path.endsWith('/support-access')), isEmpty);
  });
}
