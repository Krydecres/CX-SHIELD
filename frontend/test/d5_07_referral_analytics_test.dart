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

class _FakeAuth extends Fake implements GoTrueClient {
  final _events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => _events.stream;
}

void main() {
  testWidgets('SCRUM-295 (E25.3): D5-07 displays KPI metrics, ambassador leaderboard and switches period', (tester) async {
    tester.view.physicalSize = const Size(1200, 1200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final requestedDays = <String>[];
    final client = MockClient((request) async {
      requestedDays.add(request.url.queryParameters['days'] ?? '');
      return http.Response.bytes(
        utf8.encode(jsonEncode({
          'success': true,
          'data': {
            'businessId': 'biz-1',
            'branchId': 'br-1',
            'days': int.tryParse(request.url.queryParameters['days'] ?? '30') ?? 30,
            'totalReferrals': 5,
            'totalClicks': 40,
            'totalConversions': 12,
            'conversionRatePercent': 30.0,
            'topAmbassadors': [
              {
                'rank': 1,
                'referralId': 'r1',
                'referrerName': 'Nguyễn Thị A',
                'referrerPhone': '0901111111',
                'code': 'REF-A',
                'clicks': 20,
                'conversions': 8,
                'conversionRatePercent': 40.0,
                'status': 'CONVERTED',
              },
              {
                'rank': 2,
                'referralId': 'r2',
                'referrerName': 'Trần Văn B',
                'referrerPhone': '0902222222',
                'code': 'REF-B',
                'clicks': 20,
                'conversions': 4,
                'conversionRatePercent': 20.0,
                'status': 'CONVERTED',
              },
            ],
          },
        })),
        200,
      );
    });

    final session = SessionController(
      api: ApiClient(baseUrl: 'http://api', accessToken: () => 'token', httpClient: client),
      auth: _FakeAuth(),
    );
    session.me = Me.fromJson({
      'userId': 'u1',
      'onboarded': true,
      'memberships': [
        {
          'membershipId': 'm1',
          'role': 'OWNER',
          'business': {'id': 'biz-1', 'brandName': 'Maison'},
        },
      ],
    });
    session.branches = const [Branch(id: 'br-1', businessId: 'biz-1', code: 'CN01', name: 'Quận 1')];
    session.selectedBranch = session.branches.first;
    session.status = SessionStatus.ready;

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: ReferralAnalyticsPage(session: session)),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('30.0%'), findsOneWidget);
    expect(find.text('Nguyễn Thị A'), findsOneWidget);
    expect(find.text('8 khách mới'), findsOneWidget);
    expect(find.text('Trần Văn B'), findsOneWidget);

    await tester.tap(find.byKey(const Key('referral-period-90')));
    await tester.pumpAndSettle();
    expect(requestedDays.last, '90');
  });
}
