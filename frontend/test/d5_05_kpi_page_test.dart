import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d5_05_kpi/kpi_models.dart';
import 'package:cx_shield/features/d5_05_kpi/kpi_page.dart';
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

const _base = '/api/v1/businesses/b-1/branches/br-1/kpi';

Map<String, dynamic> _settings({bool zalo = false}) => {
      'scope': 'SHIFT',
      'weights': {'reviewRate': 40, 'satisfaction': 30, 'complaintResolution': 30},
      'reviewRateTarget': 30.0,
      'bonusFund': 500000,
      'reopenPenalty': 10,
      'notifyZalo': zalo,
    };

Map<String, dynamic> _entry(int rank, String name, double? score, {int bonus = 0}) => {
      'rank': rank,
      'id': 'id-$rank',
      'name': name,
      'detail': null,
      'score': score,
      'reviewRate': 66.7,
      'satisfactionRate': 100.0,
      'complaintScore': 100.0,
      'transactions': 3,
      'ratings': 2,
      'complaints': 1,
      'reopened': 0,
      'bonus': bonus,
    };

void main() {
  late List<http.Request> requests;
  Map<String, dynamic>? savedBody;

  MockClient client() => MockClient((request) async {
        requests.add(request);
        final path = request.url.path;
        if (path == '$_base/leaderboard') {
          final offset = request.url.queryParameters['offset'];
          return _json({
            'scope': request.url.queryParameters['scope'],
            'period': request.url.queryParameters['period'],
            'from': offset == '-1' ? '2026-12-07' : '2026-12-14',
            'to': offset == '-1' ? '2026-12-13' : '2026-12-20',
            'settings': _settings(),
            'entries': [
              _entry(1, 'Ca sáng', 92.5, bonus: 500000),
              _entry(2, 'Ca tối', 61.0),
              _entry(3, 'Ca đêm', null),
            ],
          });
        }
        if (path == '$_base/settings' && request.method == 'PUT') {
          savedBody = jsonDecode(request.body) as Map<String, dynamic>;
          return _json(savedBody);
        }
        if (path == '$_base/leaderboard/announce') {
          return _json({
            'message': '🏆 Bảng đua KPI ca\n1. Ca sáng: 92,5 điểm',
            'deliveries': [
              {'type': 'ZALO', 'recipient': 'Nhóm ***', 'sent': true, 'error': null},
            ],
          });
        }
        return _json({'message': 'not found'}, 404);
      });

  setUp(() {
    requests = [];
    savedBody = null;
  });

  testWidgets('hiện bảng đua, nhóm dẫn đầu nhận quỹ thưởng, chuyển kỳ trước', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(KpiPage(session: _session(client()))));
    await tester.pumpAndSettle();

    expect(find.text('Dẫn đầu: Ca sáng — 92,5 điểm'), findsOneWidget);
    expect(find.textContaining('Nhận quỹ thưởng team 500.000 ₫'), findsOneWidget);
    expect(find.text('14/12/2026 – 20/12/2026'), findsOneWidget);

    await tester.tap(find.byTooltip('Kỳ trước'));
    await tester.pumpAndSettle();
    expect(requests.last.url.queryParameters['offset'], '-1');
    expect(find.text('07/12/2026 – 13/12/2026'), findsOneWidget);

    await tester.tap(find.text('Theo nhân viên'));
    await tester.pumpAndSettle();
    expect(requests.last.url.queryParameters['scope'], 'STAFF');
  });

  testWidgets('lưu thiết lập KPI gửi trọng số và bật Zalo', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(KpiPage(session: _session(client()))));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Thiết lập KPI'));
    await tester.pumpAndSettle();
    await tester.enterText(find.widgetWithText(TextField, 'Tỷ lệ xin đánh giá'), '60');
    await tester.enterText(find.widgetWithText(TextField, 'Quỹ thưởng cho nhóm dẫn đầu (₫)'), '1000000');
    await tester.tap(find.text('Gửi Zalo khi công bố bảng đua'));
    await tester.tap(find.text('Lưu thiết lập'));
    await tester.pumpAndSettle();

    expect(savedBody!['weights'], {'reviewRate': 60, 'satisfaction': 30, 'complaintResolution': 30});
    expect(savedBody!['bonusFund'], 1000000);
    expect(savedBody!['notifyZalo'], true);
  });

  testWidgets('công bố bảng đua hiện nội dung và số kênh Zalo đã gửi', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(KpiPage(session: _session(client()))));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Công bố bảng đua'));
    await tester.pumpAndSettle();

    expect(find.text('Đã công bố bảng đua'), findsOneWidget);
    expect(find.text('Đã gửi Zalo thành công 1/1 kênh.'), findsOneWidget);
  });

  testWidgets('nhân viên xem được bảng đua nhưng không có nút thiết lập / công bố', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(KpiPage(session: _session(client(), role: 'CASHIER'))));
    await tester.pumpAndSettle();

    expect(find.text('Dẫn đầu: Ca sáng — 92,5 điểm'), findsOneWidget);
    expect(find.text('Thiết lập KPI'), findsNothing);
    expect(find.text('Công bố bảng đua'), findsNothing);
  });

  test('KpiSettings đọc và ghi JSON', () {
    final s = KpiSettings.fromJson(_settings(zalo: true));
    expect(s.weights['satisfaction'], 30);
    expect(s.toJson()['notifyZalo'], true);
    expect(formatDay(DateTime(2026, 1, 5)), '05/01/2026');
  });
}
