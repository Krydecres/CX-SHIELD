import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d6_01_rewards/reward_models.dart';
import 'package:cx_shield/features/d6_01_rewards/rewards_page.dart';

class _FakeAuth extends GoTrueClient {
  _FakeAuth() : super(url: 'http://localhost', headers: const {}, autoRefreshToken: false);

  @override
  User? get currentUser => null;
}

void main() {
  group('Reward models (SCRUM-561)', () {
    test('Reward.fromJson parses valid payload', () {
      final reward = Reward.fromJson({
        'id': 'r1',
        'businessId': 'b1',
        'name': 'Giảm 10%',
        'type': 'DISCOUNT_PERCENT',
        'value': 10,
        'quantityLimit': 50,
        'expiresAt': '2027-01-01T00:00:00Z',
        'conditions': 'Hóa đơn từ 100k',
        'pointsCost': 0,
        'createdAt': '2026-01-01T00:00:00Z',
        'updatedAt': '2026-01-01T00:00:00Z',
      });

      expect(reward.id, 'r1');
      expect(reward.name, 'Giảm 10%');
      expect(reward.type, 'DISCOUNT_PERCENT');
      expect(reward.value, 10);
      expect(reward.conditions, 'Hóa đơn từ 100k');
    });

    test('RewardInput.toJson serializes fields', () {
      const input = RewardInput(
        name: 'Tặng trà đá',
        type: 'FREE_ITEM',
        value: 1,
        quantityLimit: 20,
        expiresAt: '2027-01-01T00:00:00Z',
        conditions: 'Áp dụng tại quầy',
        pointsCost: 0,
      );

      final json = input.toJson();
      expect(json['name'], 'Tặng trà đá');
      expect(json['type'], 'FREE_ITEM');
      expect(json['value'], 1);
      expect(json['conditions'], 'Áp dụng tại quầy');
    });
  });

  testWidgets('SCRUM-620: RewardsPage loads and updates thankYouDelayMinutes (0..1440)', (tester) async {
    int? savedDelay;
    final client = MockClient((request) async {
      if (request.method == 'GET' && request.url.path.endsWith('/rewards')) {
        return http.Response(jsonEncode([]), 200);
      }
      if (request.method == 'GET' && request.url.path.endsWith('/reward-settings')) {
        return http.Response(jsonEncode({'businessId': 'biz-1', 'thankYouDelayMinutes': 15}), 200);
      }
      if (request.method == 'PUT' && request.url.path.endsWith('/reward-settings')) {
        final body = jsonDecode(request.body) as Map<String, dynamic>;
        savedDelay = (body['thankYouDelayMinutes'] as num).toInt();
        return http.Response(jsonEncode({'businessId': 'biz-1', 'thankYouDelayMinutes': savedDelay}), 200);
      }
      return http.Response('{}', 200);
    });

    final auth = _FakeAuth();
    addTearDown(auth.stopAutoRefresh);
    final session = SessionController(
      api: ApiClient(baseUrl: 'http://api', accessToken: () => 'tok', httpClient: client),
      auth: auth,
    );
    session.me = Me.fromJson({
      'userId': 'u1',
      'onboarded': true,
      'memberships': [
        {
          'membershipId': 'm1',
          'role': 'OWNER',
          'business': {'id': 'biz-1', 'brandName': 'CX Cafe'},
        },
      ],
    });
    session.status = SessionStatus.ready;

    await tester.pumpWidget(MaterialApp(theme: AppTheme.light(), home: Scaffold(body: RewardsPage(session: session))));
    await tester.pumpAndSettle();

    final input = find.byKey(const Key('thank-you-delay-input'));
    expect(tester.widget<TextField>(input).controller?.text, '15');

    await tester.enterText(input, '30');
    await tester.ensureVisible(find.byKey(const Key('save-thank-you-delay-button')));
    await tester.tap(find.byKey(const Key('save-thank-you-delay-button')));
    await tester.pumpAndSettle();

    expect(savedDelay, 30);
    expect(find.textContaining('30 phút'), findsOneWidget);
  });
}
