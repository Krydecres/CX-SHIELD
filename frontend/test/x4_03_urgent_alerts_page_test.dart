import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/x4_03_urgent_alerts/urgent_models.dart';
import 'package:cx_shield/features/x4_03_urgent_alerts/urgent_alerts_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();
  @override
  Stream<AuthState> get onAuthStateChange => events.stream;
}

SessionController _session(MockClient client, {String role = 'OWNER'}) {
  final session = SessionController(
    api: ApiClient(baseUrl: 'http://api.test', accessToken: () => 'jwt', httpClient: client),
    auth: _FakeAuth(),
  );
  session.status = SessionStatus.ready;
  session.me = Me(
    userId: 'u-1',
    email: 'owner@example.com',
    onboarded: true,
    memberships: [
      Membership(
        id: 'm-1',
        role: role,
        business: const Business(id: 'b-1', brandName: 'Phở Demo', displayName: 'Phở Demo'),
      ),
    ],
  );
  session.selectedBranch = const Branch(id: 'br-1', businessId: 'b-1', code: 'CN01', name: 'Chi nhánh Q1');
  return session;
}

http.Response _json(Object? body, [int status = 200]) => http.Response.bytes(
      utf8.encode(body == null ? '' : jsonEncode(body)),
      status,
      headers: {'content-type': 'application/json; charset=utf-8'},
    );

Widget _wrap(Widget child) => MaterialApp(theme: AppTheme.light(), home: Scaffold(body: child));

void _bigViewport(WidgetTester tester) {
  tester.view.physicalSize = const Size(1500, 2600);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(() => tester.view.resetPhysicalSize());
}

const _base = '/api/v1/businesses/b-1/branches/br-1/urgent-alerts';

Map<String, dynamic> _alert(String id, {bool acked = false, bool crisis = false, String? phone = '0912345678'}) => {
      'feedbackId': id,
      'customerPhone': phone,
      'comment': 'Đồ ăn nguội',
      'urgentCallback': !crisis,
      'crisis': crisis,
      'starRating': 1,
      'tableCode': 'B05',
      'submittedAt': '2026-12-17T03:00:00Z',
      'sentCount': 2,
      'failedCount': acked ? 0 : 1,
      'errors': acked ? null : 'Chưa cấu hình nhà cung cấp cuộc gọi',
      'acknowledgedAt': acked ? '2026-12-17T03:10:00Z' : null,
      'acknowledgedBy': acked ? 'Nguyễn Lan' : null,
    };

Map<String, dynamic> _settings({bool enabled = true}) => {
      'enabled': enabled,
      'phones': ['0901111222'],
      'smsFlash': true,
      'voiceCall': false,
      'onUrgentCallback': true,
      'onCrisis': true,
      'smsConfigured': true,
      'voiceConfigured': false,
    };

void main() {
  late List<http.Request> requests;
  late bool acked;
  Map<String, dynamic>? savedSettings;

  MockClient client() => MockClient((request) async {
        requests.add(request);
        final path = request.url.path;
        if (path == _base && request.method == 'GET') {
          final openOnly = request.url.queryParameters['openOnly'] == 'true';
          return _json([
            if (!acked || !openOnly) _alert('f-1', acked: acked),
            if (!openOnly) _alert('f-2', acked: true, crisis: true, phone: null),
          ]);
        }
        if (path == '$_base/f-1/acknowledge') {
          acked = true;
          return http.Response('', 204);
        }
        if (path == '$_base/settings' && request.method == 'GET') return _json(_settings(enabled: false));
        if (path == '$_base/settings' && request.method == 'PUT') {
          savedSettings = jsonDecode(request.body) as Map<String, dynamic>;
          return _json(_settings());
        }
        if (path == '$_base/settings/test') {
          return _json([
            {'channel': 'SMS_FLASH', 'recipient': '090****222', 'sent': true, 'error': null},
          ]);
        }
        return _json({'message': 'not found'}, 404);
      });

  setUp(() {
    requests = [];
    acked = false;
    savedSettings = null;
  });

  testWidgets('hiện cảnh báo chưa xử lý, gọi khách và xác nhận đã xử lý', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(UrgentAlertsPage(session: _session(client()), refreshInterval: const Duration(hours: 1))));
    await tester.pumpAndSettle();

    expect(find.text('KHÁCH YÊU CẦU GỌI LẠI'), findsOneWidget);
    expect(find.text('Gọi khách 0912345678'), findsOneWidget);
    expect(find.textContaining('lỗi 1: Chưa cấu hình'), findsOneWidget);
    expect(find.textContaining('Chưa bật SMS Flash'), findsOneWidget);

    await tester.tap(find.byKey(const Key('urgent-ack-f-1')));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Xác nhận'));
    await tester.pumpAndSettle();

    final ack = requests.firstWhere((r) => r.url.path.endsWith('/acknowledge'));
    expect(jsonDecode(ack.body), {'note': 'Đã gọi lại khách.'});
    expect(find.textContaining('Không có cảnh báo khẩn'), findsOneWidget);
  });

  testWidgets('xem cả cảnh báo đã xử lý và cảnh báo khủng hoảng', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(UrgentAlertsPage(session: _session(client()), refreshInterval: const Duration(hours: 1))));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Chỉ cảnh báo chưa xử lý'));
    await tester.pumpAndSettle();

    expect(find.text('KHỦNG HOẢNG'), findsOneWidget);
    expect(find.textContaining('Nguyễn Lan'), findsOneWidget);
    expect(find.textContaining('không đồng ý cho xem SĐT'), findsOneWidget);
  });

  testWidgets('quản lý bật SMS Flash, lưu và gửi thử', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(UrgentAlertsPage(session: _session(client()), refreshInterval: const Duration(hours: 1))));
    await tester.pumpAndSettle();

    await tester.tap(find.text('SMS Flash & cuộc gọi'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Bật cảnh báo khẩn qua điện thoại'));
    await tester.enterText(find.byKey(const Key('urgent-phones')), '0901111222, 0903333444');
    await tester.tap(find.text('Lưu và gửi thử'));
    await tester.pumpAndSettle();

    expect(savedSettings!['enabled'], true);
    expect(savedSettings!['phones'], ['0901111222', '0903333444']);
    expect(find.textContaining('Gửi thử thành công 1/1'), findsOneWidget);
  });

  testWidgets('nhân viên xem cảnh báo nhưng không có nút cấu hình', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(
        _wrap(UrgentAlertsPage(session: _session(client(), role: 'STAFF'), refreshInterval: const Duration(hours: 1))));
    await tester.pumpAndSettle();

    expect(find.text('KHÁCH YÊU CẦU GỌI LẠI'), findsOneWidget);
    expect(find.text('SMS Flash & cuộc gọi'), findsNothing);
    expect(requests.where((r) => r.url.path.contains('/settings')), isEmpty);
  });

  test('UrgentAlert đọc JSON', () {
    final a = UrgentAlert.fromJson(_alert('x', acked: true));
    expect(a.open, false);
    expect(UrgentSettings.fromJson(_settings()).phones, ['0901111222']);
  });
}
