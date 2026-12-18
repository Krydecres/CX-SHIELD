import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d5_09_shift_report/shift_models.dart';
import 'package:cx_shield/features/d5_09_shift_report/shift_report_page.dart';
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

Map<String, dynamic> _metrics(String? id, String name, String? detail,
        {int tx = 0, int revenue = 0, int? avg, int ratings = 0, int five = 0, double? fiveRate, double? stars}) =>
    {
      'id': id,
      'name': name,
      'detail': detail,
      'transactionCount': tx,
      'revenue': revenue,
      'avgBill': avg,
      'ratingCount': ratings,
      'fiveStarCount': five,
      'fiveStarRate': fiveRate,
      'satisfiedRate': null,
      'avgStars': stars,
      'reviewRate': null,
    };

const _shiftsPath = '/api/v1/businesses/b-1/branches/br-1/shifts';

void main() {
  late List<Map<String, dynamic>> shifts;
  late List<http.Request> requests;

  MockClient client() => MockClient((request) async {
        requests.add(request);
        if (request.url.path == _shiftsPath && request.method == 'GET') return _json(shifts);
        if (request.url.path == _shiftsPath && request.method == 'POST') {
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          if (body['startTime'] == '12:00') {
            return _json({'code': 'SHIFT_OVERLAP', 'message': 'Ca bị chồng giờ với ca "Ca sáng".'}, 409);
          }
          final created = {
            'id': 's-new',
            'name': body['name'],
            'startTime': body['startTime'],
            'endTime': body['endTime'],
            'overnight': false,
          };
          shifts = [...shifts, created];
          return _json(created, 201);
        }
        if (request.url.path.endsWith('/shift-report')) {
          return _json({
            'total': _metrics(null, 'Tổng', null, tx: 3, revenue: 650000, avg: 216667, ratings: 3, stars: 3.7),
            'shifts': [
              _metrics('s-1', 'Ca sáng', '06:00–14:00',
                  tx: 2, revenue: 300000, avg: 150000, ratings: 1, five: 1, fiveRate: 100, stars: 5),
              _metrics('s-2', 'Ca tối', '14:00–22:00', tx: 1, revenue: 350000, ratings: 2, fiveRate: 0, stars: 3),
            ],
            'cashiers': [
              _metrics('m-9', 'Nguyễn Lan', 'TN01', tx: 2, revenue: 300000),
            ],
          });
        }
        return _json({'message': 'not found'}, 404);
      });

  setUp(() {
    shifts = [
      {'id': 's-1', 'name': 'Ca sáng', 'startTime': '06:00', 'endTime': '14:00', 'overnight': false},
      {'id': 's-2', 'name': 'Ca đêm', 'startTime': '22:00', 'endTime': '06:00', 'overnight': true},
    ];
    requests = [];
  });

  testWidgets('hiện tổng doanh thu, ca dẫn đầu 5 sao và chuyển sang bảng thu ngân', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(ShiftReportPage(session: _session(client()))));
    await tester.pumpAndSettle();

    expect(find.text('650.000 ₫'), findsOneWidget);
    expect(find.textContaining('Ca có tỷ lệ 5 sao cao nhất: Ca sáng'), findsOneWidget);
    expect(find.text('Ca sáng · 06:00–14:00'), findsOneWidget);
    expect(find.text('22:00–06:00 (qua đêm)'), findsOneWidget);

    await tester.tap(find.text('Theo thu ngân'));
    await tester.pumpAndSettle();
    expect(find.text('Nguyễn Lan · TN01'), findsOneWidget);
  });

  testWidgets('thêm ca: lỗi chồng giờ hiện trong hộp thoại, giờ hợp lệ thì lưu và tải lại', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(ShiftReportPage(session: _session(client()))));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Thêm ca'));
    await tester.pumpAndSettle();
    await tester.enterText(find.widgetWithText(TextField, 'Tên ca'), 'Ca trưa');
    await tester.enterText(find.widgetWithText(TextField, 'Bắt đầu'), '12:00');
    await tester.enterText(find.widgetWithText(TextField, 'Kết thúc'), '18:00');
    await tester.tap(find.text('Lưu ca'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Ca bị chồng giờ'), findsOneWidget);

    await tester.enterText(find.widgetWithText(TextField, 'Bắt đầu'), '14:00');
    await tester.tap(find.text('Lưu ca'));
    await tester.pumpAndSettle();
    expect(find.text('Thêm ca làm việc'), findsNothing);
    expect(find.text('Ca trưa'), findsOneWidget);
    expect(requests.where((r) => r.method == 'POST'), hasLength(2));
  });

  testWidgets('thu ngân không xem được doanh thu và không gọi API', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(ShiftReportPage(session: _session(client(), role: 'CASHIER'))));
    await tester.pumpAndSettle();

    expect(find.textContaining('Chỉ Chủ cơ sở hoặc Quản lý chi nhánh'), findsOneWidget);
    expect(requests, isEmpty);
  });

  test('formatVnd và formatStars', () {
    expect(formatVnd(1250000), '1.250.000 ₫');
    expect(formatVnd(null), '—');
    expect(formatStars(4.25), '4,3★');
    expect(formatStars(5), '5★');
  });
}
