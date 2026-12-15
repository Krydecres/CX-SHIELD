import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/e19_1_fraud_protection/fraud_protection_api.dart';
import 'package:cx_shield/features/e19_1_fraud_protection/fraud_protection_page.dart';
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

class _FakeFraudApi extends FraudProtectionApi {
  _FakeFraudApi() : super(ApiClient(httpClient: MockClient((_) async => http.Response('{}', 200))));

  RateLimitSettings settings = const RateLimitSettings(
    businessId: 'biz-1',
    publicRequestsPerMinute: 60,
    feedbackRequestsPerMinute: 30,
  );
  final List<BlockedIp> blocked = [
    const BlockedIp(id: 'blk-1', businessId: 'biz-1', ipAddress: '198.51.100.88', reason: 'Spam test'),
  ];
  int updateCalls = 0;
  int unblockCalls = 0;

  @override
  Future<RateLimitSettings> getSettings(String businessId) async => settings;

  @override
  Future<List<BlockedIp>> listBlocked(String businessId) async => List.of(blocked);

  @override
  Future<RateLimitSettings> updateSettings(
    String businessId, {
    required int publicRequestsPerMinute,
    required int feedbackRequestsPerMinute,
  }) async {
    updateCalls++;
    settings = RateLimitSettings(
      businessId: businessId,
      publicRequestsPerMinute: publicRequestsPerMinute,
      feedbackRequestsPerMinute: feedbackRequestsPerMinute,
    );
    return settings;
  }

  @override
  Future<BlockedIp> blockIp(
    String businessId, {
    required String ipAddress,
    String? reason,
    int? blockedForHours,
  }) async {
    final created = BlockedIp(id: 'blk-new', businessId: businessId, ipAddress: ipAddress, reason: reason);
    blocked.add(created);
    return created;
  }

  @override
  Future<void> unblockIp(String businessId, String blockedIpId) async {
    unblockCalls++;
    blocked.removeWhere((b) => b.id == blockedIpId);
  }
}

SessionController _sessionForRole(String role) {
  final session = SessionController(api: ApiClient(), auth: _FakeAuth());
  session.applyProfileForTesting(
    Me.fromJson({
      'userId': 'u-1',
      'email': 'qa@cxshield.test',
      'onboarded': true,
      'memberships': [
        {
          'membershipId': 'm-1',
          'role': role,
          'business': {'id': 'biz-1', 'brandName': 'QA Cafe'},
        },
      ],
    }),
  );
  return session;
}

void main() {
  group('SCRUM-343 E19.1 FraudProtectionPage & API Automation', () {
    test('TC01 parse JSON cho RateLimitSettings va BlockedIp', () {
      final rl = RateLimitSettings.fromJson({
        'businessId': 'biz-1',
        'publicRequestsPerMinute': 30,
        'feedbackRequestsPerMinute': 15,
      });
      expect(rl.publicRequestsPerMinute, 30);
      expect(rl.feedbackRequestsPerMinute, 15);

      final ip = BlockedIp.fromJson({
        'id': 'b1',
        'businessId': 'biz-1',
        'ipAddress': '203.0.113.10',
        'reason': 'Bot flood',
      });
      expect(ip.ipAddress, '203.0.113.10');
      expect(ip.reason, 'Bot flood');
    });

    testWidgets('TC02 OWNER xem duoc cau hinh rate-limit va danh sach IP bi chan', (tester) async {
      tester.view.physicalSize = const Size(1280, 960);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);

      final api = _FakeFraudApi();
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: Scaffold(body: FraudProtectionPage(session: _sessionForRole('OWNER'), api: api)),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('198.51.100.88'), findsOneWidget);
      expect(find.text('60'), findsOneWidget);
      expect(find.text('30'), findsOneWidget);
    });

    testWidgets('TC03 STAFF khong duoc phep tai hay sua cau hinh chong gian lan', (tester) async {
      tester.view.physicalSize = const Size(1280, 960);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);

      final api = _FakeFraudApi();
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: Scaffold(body: FraudProtectionPage(session: _sessionForRole('STAFF'), api: api)),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('198.51.100.88'), findsNothing);
    });

    test('TC04 FraudProtectionApi gui dung REST path cho GET/PUT/POST/DELETE', () async {
      final paths = <String>[];
      final client = ApiClient(
        baseUrl: 'http://api.test',
        accessToken: () => 'jwt',
        httpClient: MockClient((req) async {
          paths.add('${req.method} ${req.url.path}');
          if (req.url.path.endsWith('/rate-limit')) {
            return http.Response.bytes(
              utf8.encode(jsonEncode({'businessId': 'b1', 'publicRequestsPerMinute': 20, 'feedbackRequestsPerMinute': 10})),
              200,
            );
          }
          if (req.method == 'POST') {
            return http.Response.bytes(
              utf8.encode(jsonEncode({'id': 'blk-1', 'ipAddress': '203.0.113.5'})),
              201,
            );
          }
          if (req.method == 'DELETE') {
            return http.Response('', 204);
          }
          return http.Response('[]', 200);
        }),
      );
      final api = FraudProtectionApi(client);
      await api.getSettings('b1');
      await api.updateSettings('b1', publicRequestsPerMinute: 20, feedbackRequestsPerMinute: 10);
      await api.listBlocked('b1');
      await api.blockIp('b1', ipAddress: '203.0.113.5');
      await api.unblockIp('b1', 'blk-1');

      expect(paths, [
        'GET /api/v1/businesses/b1/security/fraud/rate-limit',
        'PUT /api/v1/businesses/b1/security/fraud/rate-limit',
        'GET /api/v1/businesses/b1/security/fraud/blocked-ips',
        'POST /api/v1/businesses/b1/security/fraud/blocked-ips',
        'DELETE /api/v1/businesses/b1/security/fraud/blocked-ips/blk-1',
      ]);
    });
  });
}
