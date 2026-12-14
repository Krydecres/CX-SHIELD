import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/e36_1_platform_tenants/tenant_api.dart';
import 'package:cx_shield/features/e36_1_platform_tenants/tenant_page.dart';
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

  Map<String, Object?> tenant({
    required String id,
    required String name,
    String state = 'ACTIVE',
    String planName = 'Cơ bản',
    int branchUsed = 2,
    int branchLimit = 3,
    int qrUsed = 12,
    int qrLimit = 50,
    int? daysRemaining = 23,
    bool trial = false,
    int? trialDaysRemaining,
  }) => {
    'businessId': id,
    'name': name,
    'industry': 'F&B',
    'phone': '0901234567',
    'businessStatus': state == 'SUSPENDED' ? 'SUSPENDED' : 'ACTIVE',
    'planName': planName,
    'billingCycle': 'MONTHLY',
    'subscriptionStatus': 'ACTIVE',
    'endDate': '2026-12-31',
    'daysRemaining': daysRemaining,
    'trial': trial,
    'trialEndDate': trial ? '2026-12-15' : null,
    'trialDaysRemaining': trialDaysRemaining,
    'branchLimit': branchLimit,
    'branchUsed': branchUsed,
    'qrLimit': qrLimit,
    'qrUsed': qrUsed,
    'expiringSoon': daysRemaining != null && daysRemaining >= 0 && daysRemaining <= 7,
    'overdue': daysRemaining != null && daysRemaining < 0,
    'state': state,
  };

  (SessionController, TenantApi, List<http.Request>) build(List<Map<String, Object?>> tenants) {
    final log = <http.Request>[];
    final client = MockClient((request) async {
      log.add(request);
      final path = request.url.path;
      if (path == '/api/v1/platform/tenants') {
        return http.Response.bytes(
          utf8.encode(jsonEncode({'success': true, 'data': tenants})),
          200,
        );
      }
      if (path == '/api/v1/platform/tenants/stats') {
        return http.Response.bytes(
          utf8.encode(jsonEncode({
            'success': true,
            'data': {'total': tenants.length, 'byState': {'ACTIVE': tenants.length}},
          })),
          200,
        );
      }
      if (path.endsWith('/extend') || path.endsWith('/suspend') || path.endsWith('/reactivate')) {
        return http.Response.bytes(
          utf8.encode(jsonEncode({'success': true, 'data': tenants.first})),
          200,
        );
      }
      return http.Response.bytes(utf8.encode(jsonEncode({'message': 'x'})), 404);
    });
    final session = SessionController(
      api: ApiClient(baseUrl: 'http://api.test', accessToken: () => 'token', httpClient: client),
      auth: FakeAuth(),
    );
    session.applyProfileForTesting(Me.fromJson(me));
    return (session, TenantApi(session.api), log);
  }

  Widget wrap(Widget child) => MaterialApp(theme: AppTheme.light(), home: Scaffold(body: child));

  Future<void> pumpPage(WidgetTester tester, SessionController session, TenantApi api,
      {Size size = const Size(1400, 1000)}) async {
    tester.view.physicalSize = size;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(wrap(PlatformTenantPage(session: session, api: api)));
    await tester.pumpAndSettle();
  }

  testWidgets('hiển thị gói, hạn mức và trạng thái từng cơ sở', (tester) async {
    final (session, api, _) = build([
      tenant(id: 'b1', name: 'Maison Coffee'),
      tenant(id: 'b2', name: 'Bakery Chain', state: 'SUSPENDED', planName: 'Chuyên nghiệp'),
    ]);

    await pumpPage(tester, session, api);

    expect(tester.takeException(), isNull);
    expect(find.text('Maison Coffee'), findsWidgets);
    expect(find.text('Bakery Chain'), findsWidgets);
    expect(find.text('Cơ bản'), findsWidgets);
    expect(find.text('2/3'), findsWidgets);
    expect(find.text('12/50'), findsWidgets);
    expect(find.text('Đang hoạt động'), findsWidgets);
    expect(find.text('Tạm khoá'), findsWidgets);
    expect(find.textContaining('còn 23 ngày'), findsWidgets);
  });

  testWidgets('cảnh báo khi đã dùng hết hạn mức chi nhánh', (tester) async {
    final (session, api, _) = build([
      tenant(id: 'b1', name: 'Maison Coffee', branchUsed: 3, branchLimit: 3),
    ]);

    await pumpPage(tester, session, api);

    final limit = tester.widget<Text>(find.text('3/3').first);
    expect(limit.style?.fontWeight, FontWeight.w600);
  });

  testWidgets('trạng thái dùng thử hiện nhãn riêng', (tester) async {
    final (session, api, _) = build([
      tenant(id: 'b1', name: 'Maison Coffee', state: 'TRIAL', trial: true, trialDaysRemaining: 7),
    ]);

    await pumpPage(tester, session, api);

    expect(find.text('Dùng thử'), findsWidgets);
  });

  testWidgets('gia hạn gửi số ngày và ghi chú lên backend', (tester) async {
    final (session, api, log) = build([tenant(id: 'b1', name: 'Maison Coffee')]);

    await pumpPage(tester, session, api, size: const Size(600, 1000));

    await tester.tap(find.widgetWithText(TextButton, 'Gia hạn'));
    await tester.pumpAndSettle();

    await tester.enterText(find.widgetWithText(TextField, 'Số ngày gia hạn'), '90');
    await tester.enterText(find.widgetWithText(TextField, 'Ghi chú (không bắt buộc)'), 'Khách chuyển khoản');
    await tester.tap(find.widgetWithText(FilledButton, 'Gia hạn'));
    await tester.pumpAndSettle();

    final posted = log.where((request) => request.method == 'POST').toList();
    expect(posted, hasLength(1));
    expect(posted.first.url.path, '/api/v1/platform/tenants/b1/extend');
    final body = jsonDecode(posted.first.body) as Map<String, dynamic>;
    expect(body['days'], 90);
    expect(body['note'], 'Khách chuyển khoản');
  });

  testWidgets('tạm khoá cơ sở đang hoạt động', (tester) async {
    final (session, api, log) = build([tenant(id: 'b1', name: 'Maison Coffee')]);

    await pumpPage(tester, session, api, size: const Size(600, 1000));

    await tester.tap(find.widgetWithText(TextButton, 'Tạm khoá'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField).last, 'Quá hạn thanh toán');
    await tester.tap(find.widgetWithText(FilledButton, 'Tạm khoá'));
    await tester.pumpAndSettle();

    final posted = log.where((request) => request.method == 'POST').toList();
    expect(posted, hasLength(1));
    expect(posted.first.url.path, '/api/v1/platform/tenants/b1/suspend');
    expect(jsonDecode(posted.first.body)['reason'], 'Quá hạn thanh toán');
  });

  testWidgets('cơ sở đang bị khoá hiện thao tác mở lại', (tester) async {
    final (session, api, _) = build([tenant(id: 'b1', name: 'Maison Coffee', state: 'SUSPENDED')]);

    await pumpPage(tester, session, api, size: const Size(600, 1000));

    expect(find.widgetWithText(TextButton, 'Mở lại'), findsOneWidget);
    expect(find.widgetWithText(TextButton, 'Tạm khoá'), findsNothing);
  });

  testWidgets('bảng rộng hiện nút thao tác trên từng dòng', (tester) async {
    final (session, api, _) = build([tenant(id: 'b1', name: 'Maison Coffee')]);

    await pumpPage(tester, session, api);

    expect(find.widgetWithText(TextButton, 'Gia hạn'), findsOneWidget);
    expect(find.widgetWithText(TextButton, 'Tạm khoá'), findsOneWidget);
  });

  testWidgets('tìm kiếm gửi tham số search lên backend', (tester) async {
    final (session, api, log) = build([tenant(id: 'b1', name: 'Maison Coffee')]);

    await pumpPage(tester, session, api);

    await tester.enterText(find.widgetWithText(TextField, 'Tìm cơ sở'), 'maison');
    await tester.pump(const Duration(milliseconds: 400));
    await tester.pumpAndSettle();

    expect(
      log.any((request) => request.url.queryParameters['search'] == 'maison'),
      isTrue,
    );
  });
}
