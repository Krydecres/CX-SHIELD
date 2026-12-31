import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d5_07_referral_analytics/referral_analytics_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

/// SCRUM-421 — Kiểm thử tự động giao diện [E25.3] D5-07 Thống kê giới thiệu bạn bè.

class _FakeAuth extends Fake implements GoTrueClient {
  final _events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => _events.stream;
}

http.Response _json(Object body, [int status = 200]) => http.Response.bytes(
      utf8.encode(jsonEncode(body)),
      status,
      headers: {'content-type': 'application/json; charset=utf-8'},
    );

SessionController _session(MockClient client, {bool withBusiness = true}) {
  final session = SessionController(
    api: ApiClient(baseUrl: 'http://api.test', accessToken: () => 'jwt', httpClient: client),
    auth: _FakeAuth(),
  );
  session.status = SessionStatus.ready;
  if (withBusiness) {
    session.me = Me.fromJson({
      'userId': 'u-qa-1',
      'onboarded': true,
      'memberships': [
        {
          'membershipId': 'm-1',
          'role': 'OWNER',
          'business': {'id': 'biz-qa-1', 'brandName': 'Phở QA'},
        },
      ],
    });
    session.branches = const [Branch(id: 'br-qa-1', businessId: 'biz-qa-1', code: 'CN01', name: 'Quận 1')];
    session.selectedBranch = session.branches.first;
  }
  return session;
}

void _setViewport(WidgetTester tester) {
  tester.view.physicalSize = const Size(1280, 1400);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(tester.view.reset);
}

Map<String, dynamic> _analyticsPayload(int days) => {
      'success': true,
      'data': {
        'businessId': 'biz-qa-1',
        'branchId': 'br-qa-1',
        'days': days,
        'totalReferrals': 3,
        'totalClicks': 20,
        'totalConversions': 6,
        'conversionRatePercent': 30.0,
        'topAmbassadors': [
          {
            'rank': 1,
            'referralId': 'r-1',
            'referrerName': 'Nguyễn Thị Đại Sứ',
            'referrerPhone': '0901111111',
            'code': 'REF-TOP1',
            'clicks': 12,
            'conversions': 4,
            'conversionRatePercent': 33.33,
            'status': 'CONVERTED',
          },
          {
            'rank': 2,
            'referralId': 'r-2',
            'referrerName': 'Trần Văn Nhì',
            'referrerPhone': '0902222222',
            'code': 'REF-TOP2',
            'clicks': 8,
            'conversions': 2,
            'conversionRatePercent': 25.0,
            'status': 'CONVERTED',
          },
        ],
      },
    };

void main() {
  testWidgets('TC-FE-01 Tải D5-07 mặc định 30 ngày hiển thị đủ 4 KPI và bảng xếp hạng đại sứ', (tester) async {
    _setViewport(tester);
    final client = MockClient((req) async => _json(_analyticsPayload(30)));

    await tester.pumpWidget(MaterialApp(
      theme: AppTheme.light(),
      home: Scaffold(body: ReferralAnalyticsPage(session: _session(client))),
    ));
    await tester.pumpAndSettle();

    expect(find.text('Thống kê giới thiệu bạn bè'), findsOneWidget);
    expect(find.text('30.0%'), findsOneWidget);
    expect(find.text('Nguyễn Thị Đại Sứ'), findsOneWidget);
    expect(find.text('Trần Văn Nhì'), findsOneWidget);
  });

  testWidgets('TC-FE-02 Chuyển các kỳ 7 / 90 / 365 ngày gửi đúng query days', (tester) async {
    _setViewport(tester);
    final daysCalled = <String>[];
    final client = MockClient((req) async {
      final d = req.url.queryParameters['days'] ?? '30';
      daysCalled.add(d);
      return _json(_analyticsPayload(int.parse(d)));
    });

    await tester.pumpWidget(MaterialApp(
      theme: AppTheme.light(),
      home: Scaffold(body: ReferralAnalyticsPage(session: _session(client))),
    ));
    await tester.pumpAndSettle();

    for (final d in ['7', '90', '365']) {
      await tester.tap(find.byKey(Key('referral-period-$d')));
      await tester.pumpAndSettle();
    }
    expect(daysCalled, ['30', '7', '90', '365']);
  });

  testWidgets('TC-FE-03 Trạng thái rỗng (0 lượt giới thiệu) hiển thị 0.0% và thông báo trống', (tester) async {
    _setViewport(tester);
    final client = MockClient((req) async => _json({
          'success': true,
          'data': {
            'businessId': 'biz-qa-1',
            'branchId': 'br-qa-1',
            'days': 30,
            'totalReferrals': 0,
            'totalClicks': 0,
            'totalConversions': 0,
            'conversionRatePercent': 0.0,
            'topAmbassadors': [],
          },
        }));

    await tester.pumpWidget(MaterialApp(
      theme: AppTheme.light(),
      home: Scaffold(body: ReferralAnalyticsPage(session: _session(client))),
    ));
    await tester.pumpAndSettle();

    expect(find.text('0.0%'), findsOneWidget);
    expect(find.textContaining('Chưa có lượt giới thiệu'), findsOneWidget);
  });

  testWidgets('TC-FE-04 Luồng sai: lỗi API 403 hiển thị thông báo lỗi quyền rõ ràng', (tester) async {
    _setViewport(tester);
    final client = MockClient((req) async => _json({
          'code': 'BUSINESS_FORBIDDEN',
          'message': 'Bạn không có quyền xem thống kê giới thiệu của cơ sở này.',
        }, 403));

    await tester.pumpWidget(MaterialApp(
      theme: AppTheme.light(),
      home: Scaffold(body: ReferralAnalyticsPage(session: _session(client))),
    ));
    await tester.pumpAndSettle();

    expect(find.textContaining('không có quyền xem thống kê giới thiệu'), findsOneWidget);
  });

  testWidgets('TC-FE-05 Luồng sai: chưa xác định cơ sở kinh doanh không gọi API và báo lỗi', (tester) async {
    _setViewport(tester);
    var calls = 0;
    final client = MockClient((req) async {
      calls++;
      return _json(_analyticsPayload(30));
    });

    await tester.pumpWidget(MaterialApp(
      theme: AppTheme.light(),
      home: Scaffold(body: ReferralAnalyticsPage(session: _session(client, withBusiness: false))),
    ));
    await tester.pumpAndSettle();

    expect(calls, 0);
    expect(find.text('Chưa xác định cơ sở kinh doanh.'), findsOneWidget);
  });
}
