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

/// SCRUM-397 — Kiểm thử tự động giao diện [E3.2] D5-02 So sánh chi nhánh
/// (Story SCRUM-130, task code SCRUM-287).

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
    userId: 'u-qa-1',
    email: 'qa.cx.owner@example.test',
    onboarded: true,
    memberships: [
      Membership(
        id: 'm-1',
        role: role,
        business: const Business(id: 'b-qa-1', brandName: 'Chuỗi QA Demo', displayName: 'Chuỗi QA Demo'),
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

void _desktopViewport(WidgetTester tester) {
  tester.view.physicalSize = const Size(2000, 2400);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(() => tester.view.resetPhysicalSize());
}

Map<String, dynamic> _branch(
  String id,
  String code,
  String name,
  int rank, {
  int scans = 0,
  int rated = 0,
  int satisfied = 0,
  double? satisfaction,
  int redirects = 0,
  double? redirectRate,
  int complaints = 0,
  int resolved = 0,
  double? resolvedRate,
  double? minutes,
}) =>
    {
      'branchId': id,
      'branchCode': code,
      'branchName': name,
      'scanCount': scans,
      'ratedCount': rated,
      'satisfiedCount': satisfied,
      'satisfactionRate': satisfaction,
      'redirectCount': redirects,
      'redirectRate': redirectRate,
      'complaintCount': complaints,
      'resolvedCount': resolved,
      'resolvedRate': resolvedRate,
      'avgResolveMinutes': minutes,
      'rank': rank,
    };

final _multiBranchPayload = {
  'from': '2026-11-19',
  'to': '2026-12-18',
  'totals': {
    'scanCount': 150,
    'ratedCount': 120,
    'satisfiedCount': 96,
    'satisfactionRate': 80.0,
    'redirectCount': 70,
    'redirectRate': 46.7,
    'complaintCount': 14,
    'resolvedCount': 10,
    'resolvedRate': 71.4,
    'avgResolveMinutes': 78.0,
  },
  'branches': [
    _branch(
      'br-2',
      'CN02',
      'Quận 3',
      1,
      scans: 50,
      rated: 40,
      satisfied: 36,
      satisfaction: 90.0,
      redirects: 30,
      redirectRate: 60.0,
      complaints: 4,
      resolved: 2,
      resolvedRate: 50.0,
      minutes: 30.0,
    ),
    _branch(
      'br-1',
      'CN01',
      'Quận 1',
      2,
      scans: 100,
      rated: 80,
      satisfied: 60,
      satisfaction: 75.0,
      redirects: 40,
      redirectRate: 40.0,
      complaints: 10,
      resolved: 8,
      resolvedRate: 80.0,
      minutes: 90.0,
    ),
    _branch('br-3', 'CN03', 'Quận 7', 3),
  ],
};

void main() {
  testWidgets('TC-01 Tải D5-02 mặc định 30 ngày hiển thị đủ 5 KPI, banner dẫn đầu/dưới TB và bảng 3 chi nhánh',
      (tester) async {
    _desktopViewport(tester);
    final requests = <Uri>[];
    final client = MockClient((req) async {
      requests.add(req.url);
      return _json(_multiBranchPayload);
    });

    await tester.pumpWidget(_wrap(BranchComparisonPage(session: _session(client))));
    await tester.pumpAndSettle();

    expect(requests, hasLength(1));
    expect(requests.first.path, '/api/v1/businesses/b-qa-1/branch-comparison');
    final from = DateTime.parse(requests.first.queryParameters['from']!);
    final to = DateTime.parse(requests.first.queryParameters['to']!);
    expect(to.difference(from).inDays, 29);

    expect(find.text('So sánh chi nhánh'), findsOneWidget);
    expect(find.text('150'), findsOneWidget);
    expect(find.text('80%'), findsOneWidget);
    expect(find.text('46,7%'), findsOneWidget);
    expect(find.text('14'), findsOneWidget);
    expect(find.text('1,3 giờ'), findsOneWidget);
    expect(find.textContaining('Dẫn đầu: Quận 3 (90% hài lòng)'), findsOneWidget);
    expect(find.textContaining('Dưới mức trung bình 80%: Quận 1 (75%)'), findsOneWidget);
    expect(find.text('CN02 · Quận 3'), findsOneWidget);
    expect(find.text('CN01 · Quận 1'), findsOneWidget);
    expect(find.text('CN03 · Quận 7'), findsOneWidget);
  });

  testWidgets('TC-02 Đổi bộ lọc khoảng thời gian sang 7 ngày và 90 ngày gọi lại API đúng số ngày', (tester) async {
    _desktopViewport(tester);
    final requests = <Uri>[];
    final client = MockClient((req) async {
      requests.add(req.url);
      return _json(_multiBranchPayload);
    });

    await tester.pumpWidget(_wrap(BranchComparisonPage(session: _session(client))));
    await tester.pumpAndSettle();
    expect(requests, hasLength(1));

    // Chọn "7 ngày qua"
    await tester.tap(find.text('30 ngày qua'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('7 ngày qua').last);
    await tester.pumpAndSettle();

    expect(requests, hasLength(2));
    var from = DateTime.parse(requests[1].queryParameters['from']!);
    var to = DateTime.parse(requests[1].queryParameters['to']!);
    expect(to.difference(from).inDays, 6);

    // Chọn "90 ngày qua"
    await tester.tap(find.text('7 ngày qua'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('90 ngày qua').last);
    await tester.pumpAndSettle();

    expect(requests, hasLength(3));
    from = DateTime.parse(requests[2].queryParameters['from']!);
    to = DateTime.parse(requests[2].queryParameters['to']!);
    expect(to.difference(from).inDays, 89);
  });

  testWidgets('TC-03 Sắp xếp cột Hài lòng và TG xử lý TB giữ chi nhánh chưa có số liệu ở cuối mọi chiều',
      (tester) async {
    _desktopViewport(tester);
    final client = MockClient((req) async => _json(_multiBranchPayload));

    await tester.pumpWidget(_wrap(BranchComparisonPage(session: _session(client))));
    await tester.pumpAndSettle();

    List<String> rowOrder() =>
        tester.widgetList<Text>(find.textContaining(' · Quận')).map((t) => t.data!).toList();

    // Mặc định xếp theo hạng 1..3
    expect(rowOrder(), ['CN02 · Quận 3', 'CN01 · Quận 1', 'CN03 · Quận 7']);

    // Bấm tiêu đề "Hài lòng" lần 1 (tăng dần: 75% < 90%, CN03 null vẫn cuối)
    await tester.tap(find.text('Hài lòng'));
    await tester.pumpAndSettle();
    expect(rowOrder(), ['CN01 · Quận 1', 'CN02 · Quận 3', 'CN03 · Quận 7']);

    // Bấm tiêu đề "Hài lòng" lần 2 (giảm dần: 90% > 75%, CN03 null vẫn cuối)
    await tester.tap(find.text('Hài lòng'));
    await tester.pumpAndSettle();
    expect(rowOrder(), ['CN02 · Quận 3', 'CN01 · Quận 1', 'CN03 · Quận 7']);

    // Bấm tiêu đề "TG xử lý TB" lần 1 (tăng dần: 30p < 90p, CN03 null vẫn cuối)
    await tester.ensureVisible(find.text('TG xử lý TB'));
    await tester.tap(find.text('TG xử lý TB'));
    await tester.pumpAndSettle();
    expect(rowOrder(), ['CN02 · Quận 3', 'CN01 · Quận 1', 'CN03 · Quận 7']);

    // Bấm tiêu đề "TG xử lý TB" lần 2 (giảm dần: 90p > 30p, CN03 null vẫn cuối)
    await tester.tap(find.text('TG xử lý TB'));
    await tester.pumpAndSettle();
    expect(rowOrder(), ['CN01 · Quận 1', 'CN02 · Quận 3', 'CN03 · Quận 7']);
  });

  testWidgets('TC-04 Khi chỉ có 1 chi nhánh hoặc mọi chi nhánh đạt trung bình hiển thị banner tích cực',
      (tester) async {
    _desktopViewport(tester);
    final singleBranchPayload = {
      'from': '2026-11-19',
      'to': '2026-12-18',
      'totals': {
        'scanCount': 20,
        'ratedCount': 10,
        'satisfactionRate': 80.0,
        'redirectRate': 50.0,
        'complaintCount': 2,
        'resolvedRate': 100.0,
        'avgResolveMinutes': 45.0,
      },
      'branches': [
        _branch('br-1', 'CN01', 'Quận 1', 1,
            scans: 20,
            rated: 10,
            satisfied: 8,
            satisfaction: 80.0,
            redirects: 10,
            redirectRate: 50.0,
            complaints: 2,
            resolved: 2,
            resolvedRate: 100.0,
            minutes: 45.0),
      ],
    };
    final client = MockClient((req) async => _json(singleBranchPayload));

    await tester.pumpWidget(_wrap(BranchComparisonPage(session: _session(client, role: 'BRANCH_MANAGER'))));
    await tester.pumpAndSettle();

    expect(find.textContaining('Dẫn đầu: Quận 1 (80% hài lòng)'), findsOneWidget);
    expect(find.text('Mọi chi nhánh đều đạt hoặc vượt mức hài lòng trung bình.'), findsOneWidget);
    expect(find.text('45 phút'), findsNWidgets(2)); // 1 ở MetricCard + 1 ở bảng
  });

  testWidgets('TC-05 Khi mọi chi nhánh chưa có lượt đánh giá hiển thị thông báo trống và ký hiệu —', (tester) async {
    _desktopViewport(tester);
    final emptyRatingsPayload = {
      'from': '2026-11-19',
      'to': '2026-12-18',
      'totals': {
        'scanCount': 0,
        'ratedCount': 0,
        'satisfactionRate': null,
        'redirectRate': null,
        'complaintCount': 0,
        'resolvedRate': null,
        'avgResolveMinutes': null,
      },
      'branches': [
        _branch('br-1', 'CN01', 'Quận 1', 1),
        _branch('br-2', 'CN02', 'Quận 3', 2),
      ],
    };
    final client = MockClient((req) async => _json(emptyRatingsPayload));

    await tester.pumpWidget(_wrap(BranchComparisonPage(session: _session(client))));
    await tester.pumpAndSettle();

    expect(find.text('Chưa có lượt đánh giá nào trong khoảng thời gian này.'), findsOneWidget);
    expect(find.textContaining('Dẫn đầu:'), findsNothing);
    expect(find.text('—'), findsWidgets);
  });

  testWidgets('TC-06 Luồng sai: lỗi API 400/404 hiện thông báo tiếng Việt và nút Tải lại phục hồi thành công',
      (tester) async {
    _desktopViewport(tester);
    var attempts = 0;
    final client = MockClient((req) async {
      attempts++;
      if (attempts == 1) {
        return _json({'code': 'INVALID_DATE_RANGE', 'message': 'Khoảng thời gian không được vượt quá 1 năm.'}, 400);
      }
      return _json(_multiBranchPayload);
    });

    await tester.pumpWidget(_wrap(BranchComparisonPage(session: _session(client))));
    await tester.pumpAndSettle();

    expect(find.text('Khoảng thời gian không được vượt quá 1 năm.'), findsOneWidget);
    expect(find.text('Tải lại'), findsOneWidget);

    await tester.tap(find.text('Tải lại'));
    await tester.pumpAndSettle();

    expect(attempts, 2);
    expect(find.text('150'), findsOneWidget);
    expect(find.text('CN02 · Quận 3'), findsOneWidget);
  });

  test('TC-07 Kiểm tra biên formatDuration cho null, phút, giờ và ngày', () {
    expect(formatDuration(null), '—');
    expect(formatDuration(0), '0 phút');
    expect(formatDuration(59.4), '59 phút');
    expect(formatDuration(60), '1 giờ');
    expect(formatDuration(150), '2,5 giờ');
    expect(formatDuration(60 * 24), '1 ngày');
    expect(formatDuration(60 * 36), '1,5 ngày');
  });
}
