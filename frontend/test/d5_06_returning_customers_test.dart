import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d5_06_returning_customers/returning_customers_page.dart';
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
  testWidgets('SCRUM-293 (E31.2): D5-06 renders retention KPIs, filters improved customers and switches period', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1200, 1200);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final daysSeen = <String>[];
    final client = MockClient((request) async {
      daysSeen.add(request.url.queryParameters['days'] ?? '');
      return http.Response.bytes(
        utf8.encode(jsonEncode({
          'success': true,
          'data': {
            'businessId': 'biz-1',
            'branchId': 'br-1',
            'days': 90,
            'totalDetractors': 4,
            'returnedCount': 2,
            'improvedToSatisfiedCount': 1,
            'returnRatePercent': 50.0,
            'recoveryRatePercent': 50.0,
            'avgDaysToReturn': 15.0,
            'returningCustomers': [
              {
                'customerKey': '0901',
                'customerName': 'Lê Văn A',
                'customerPhone': '0901111111',
                'initialStarRating': 1,
                'returnVisitCount': 2,
                'latestStarRating': 5,
                'improvedToSatisfied': true,
                'daysToReturn': 10,
              },
              {
                'customerKey': '0902',
                'customerName': 'Phạm Thị B',
                'customerPhone': '0902222222',
                'initialStarRating': 2,
                'returnVisitCount': 1,
                'latestStarRating': 3,
                'improvedToSatisfied': false,
                'daysToReturn': 20,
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
        home: Scaffold(body: ReturningCustomersPage(session: session)),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('50.0%'), findsNWidgets(2));
    expect(find.text('Lê Văn A'), findsOneWidget);
    expect(find.text('Phạm Thị B'), findsOneWidget);

    await tester.tap(find.byKey(const Key('returning-improved-filter')));
    await tester.pumpAndSettle();
    expect(find.text('Lê Văn A'), findsOneWidget);
    expect(find.text('Phạm Thị B'), findsNothing);

    await tester.tap(find.byKey(const Key('returning-period-180')));
    await tester.pumpAndSettle();
    expect(daysSeen.last, '180');
  });
}
