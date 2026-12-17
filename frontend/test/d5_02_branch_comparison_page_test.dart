import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d5_02_branch_comparison/branch_comparison_models.dart';
import 'package:cx_shield/features/d5_02_branch_comparison/branch_comparison_page.dart';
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

SessionController _session(MockClient client) {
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
        role: 'OWNER',
        business: const Business(id: 'b-1', brandName: 'Phở Demo', displayName: 'Phở Demo'),
      ),
    ],
  );
  return session;
}

http.Response _json(Object body, [int status = 200]) => http.Response.bytes(
      utf8.encode(jsonEncode(body)),
      status,
      headers: {'content-type': 'application/json; charset=utf-8'},
    );

Widget _wrap(Widget child) => MaterialApp(theme: AppTheme.light(), home: Scaffold(body: child));

void _bigViewport(WidgetTester tester) {
  tester.view.physicalSize = const Size(1500, 2400);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(() => tester.view.resetPhysicalSize());
}

Map<String, dynamic> _branch(String id, String code, String name, int rank,
        {int scans = 0, double? satisfaction, int complaints = 0, double? minutes}) =>
    {
      'branchId': id,
      'branchCode': code,
      'branchName': name,
      'scanCount': scans,
      'ratedCount': scans,
      'satisfiedCount': 0,
      'satisfactionRate': satisfaction,
      'redirectCount': 0,
      'redirectRate': null,
      'complaintCount': complaints,
      'resolvedCount': 0,
      'resolvedRate': null,
      'avgResolveMinutes': minutes,
      'rank': rank,
    };

final _payload = {
  'from': '2026-11-18',
  'to': '2026-12-17',
  'totals': {
    'scanCount': 150,
    'ratedCount': 120,
    'satisfactionRate': 80.0,
    'redirectRate': 46.7,
    'complaintCount': 14,
    'resolvedRate': 71.4,
    'avgResolveMinutes': 78.0,
  },
  'branches': [
    _branch('br-2', 'CN02', 'Quận 3', 1, scans: 50, satisfaction: 90.0, complaints: 4, minutes: 30),
    _branch('br-1', 'CN01', 'Quận 1', 2, scans: 100, satisfaction: 75.0, complaints: 10, minutes: 90),
    _branch('br-3', 'CN03', 'Quận 7', 3),
  ],
};

void main() {
  testWidgets('hiện tổng, chi nhánh dẫn đầu và chi nhánh dưới trung bình', (tester) async {
    _bigViewport(tester);
    Uri? called;
    final client = MockClient((request) async {
      called = request.url;
      return _json(_payload);
    });

    await tester.pumpWidget(_wrap(BranchComparisonPage(session: _session(client))));
    await tester.pumpAndSettle();

    expect(called!.path, '/api/v1/businesses/b-1/branch-comparison');
    expect(called!.queryParameters.keys, containsAll(['from', 'to']));
    expect(find.text('150'), findsOneWidget);
    expect(find.text('1,3 giờ'), findsOneWidget);
    expect(find.textContaining('Dẫn đầu: Quận 3'), findsOneWidget);
    expect(find.textContaining('Quận 1 (75%)'), findsOneWidget);
    expect(find.text('CN03 · Quận 7'), findsOneWidget);
  });

  testWidgets('sắp xếp theo lượt quét giảm dần, chi nhánh trống ở cuối', (tester) async {
    _bigViewport(tester);
    final client = MockClient((request) async => _json(_payload));
    await tester.pumpWidget(_wrap(BranchComparisonPage(session: _session(client))));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Lượt quét'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Lượt quét'));
    await tester.pumpAndSettle();

    final names = tester
        .widgetList<Text>(find.textContaining(' · Quận'))
        .map((t) => t.data!)
        .toList();
    expect(names, ['CN01 · Quận 1', 'CN02 · Quận 3', 'CN03 · Quận 7']);
  });

  testWidgets('lỗi API hiện thông báo và nút tải lại', (tester) async {
    _bigViewport(tester);
    var calls = 0;
    final client = MockClient((request) async {
      calls++;
      return _json({'code': 'BUSINESS_NOT_FOUND', 'message': 'Không tìm thấy cơ sở.'}, 404);
    });
    await tester.pumpWidget(_wrap(BranchComparisonPage(session: _session(client))));
    await tester.pumpAndSettle();

    expect(find.textContaining('Không tìm thấy cơ sở'), findsOneWidget);
    await tester.tap(find.text('Tải lại'));
    await tester.pumpAndSettle();
    expect(calls, 2);
  });

  test('formatDuration đổi phút sang phút / giờ / ngày', () {
    expect(formatDuration(null), '—');
    expect(formatDuration(45), '45 phút');
    expect(formatDuration(150), '2,5 giờ');
    expect(formatDuration(60 * 24 * 2), '2 ngày');
  });
}
