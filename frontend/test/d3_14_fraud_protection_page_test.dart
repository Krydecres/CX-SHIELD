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

http.Response _json(Object body) => http.Response.bytes(
      utf8.encode(jsonEncode(body)),
      200,
      headers: {'content-type': 'application/json; charset=utf-8'},
    );

Widget _wrap(Widget child) => MaterialApp(theme: AppTheme.light(), home: Scaffold(body: child));

void _bigViewport(WidgetTester tester) {
  tester.view.physicalSize = const Size(1400, 2200);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(() => tester.view.resetPhysicalSize());
}

void main() {
  group('SCRUM-167 (E19.2) section giới hạn voucher theo SĐT trên D3-14', () {
    testWidgets('OWNER thấy section và lưu cấu hình tần suất voucher', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      final client = MockClient((request) async {
        log.add(request);
        final path = request.url.path;
        if (path.contains('/rate-limit') && request.method == 'GET') {
          return _json({'success': true, 'data': {'businessId': 'b-1', 'publicRequestsPerMinute': 60, 'feedbackRequestsPerMinute': 45}});
        }
        if (path.contains('/blocked-ips') && request.method == 'GET') {
          return _json({'success': true, 'data': []});
        }
        if (path.contains('/rewards') && request.method == 'GET') {
          return _json([
            {
              'id': 'r-1',
              'businessId': 'b-1',
              'name': 'Giảm 10%',
              'type': 'DISCOUNT_PERCENT',
              'value': 10,
              'pointsCost': 0,
              'maxClaimsPerPhone': 2,
              'claimWindowDays': 14,
            },
          ]);
        }
        if (path.contains('/rewards/frequency-limit') && request.method == 'PUT') {
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          expect(body['maxClaimsPerPhone'], 3);
          expect(body['claimWindowDays'], 30);
          return _json({'id': 'r-1', 'businessId': 'b-1', 'maxClaimsPerPhone': 3, 'claimWindowDays': 30});
        }
        return _json({'success': true, 'data': {}});
      });

      await tester.pumpWidget(
        _wrap(FraudProtectionPage(
          session: _session(client, role: 'OWNER'),
        )),
      );
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(find.text('Giới hạn voucher theo SĐT'), findsOneWidget);
      expect(find.byKey(const Key('fraud-voucher-max-claims-field')), findsOneWidget);
      expect(find.byKey(const Key('fraud-voucher-window-days-field')), findsOneWidget);
      expect(find.text('2'), findsOneWidget);
      expect(find.text('14'), findsOneWidget);

      await tester.enterText(find.byKey(const Key('fraud-voucher-max-claims-field')), '3');
      await tester.enterText(find.byKey(const Key('fraud-voucher-window-days-field')), '30');
      final saveButton = find.text('Lưu cấu hình giới hạn voucher');
      await tester.ensureVisible(saveButton);
      await tester.tap(saveButton);
      await tester.pumpAndSettle();

      expect(log.any((r) => r.method == 'PUT' && r.url.path.contains('/rewards/frequency-limit')), isTrue);
      expect(find.textContaining('Đã lưu cấu hình giới hạn voucher theo SĐT'), findsOneWidget);
    });

    testWidgets('STAFF không thấy section cấu hình voucher', (tester) async {
      _bigViewport(tester);
      final client = MockClient((request) async => _json([]));
      final apiClient = ApiClient(baseUrl: 'http://api.test', accessToken: () => 'jwt', httpClient: client);
      await tester.pumpWidget(
        _wrap(FraudProtectionPage(
          session: _session(client, role: 'STAFF'),
          api: FraudProtectionApi(apiClient),
        )),
      );
      await tester.pumpAndSettle();

      expect(find.text('Giới hạn voucher theo SĐT'), findsNothing);
      expect(find.byKey(const Key('fraud-voucher-max-claims-field')), findsNothing);
    });
  });
}
