import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/e35_1_mobile_app/mobile_nav_bar.dart';
import 'package:cx_shield/features/e35_1_mobile_app/push_device_api.dart';
import 'package:cx_shield/features/e35_1_mobile_app/review_inbox_page.dart';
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

void main() {
  group('SCRUM-527 E35.1 Mobile App & PushDeviceApi Automation', () {
    test('TC01 mobileNavIndexFor anh xa dung 3 tab chinh tren mobile', () {
      expect(mobileNavIndexFor('/today'), 0);
      expect(mobileNavIndexFor('/complaints'), 1);
      expect(mobileNavIndexFor('/complaints/fb-99'), 1);
      expect(mobileNavIndexFor('/reviews'), 2);
      expect(mobileNavIndexFor('/settings'), -1);
    });

    testWidgets('TC02 MobileNavBar hien du 4 muc dieu huong va phan hoi bam tab', (tester) async {
      String? selected;
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: Scaffold(
            bottomNavigationBar: MobileNavBar(
              location: '/today',
              onSelect: (path) => selected = path,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Hôm nay'), findsOneWidget);
      expect(find.text('Khiếu nại'), findsOneWidget);
      expect(find.text('Đánh giá'), findsOneWidget);

      await tester.tap(find.text('Đánh giá'));
      await tester.pump();
      expect(selected, '/reviews');
    });

    test('TC03 PushDeviceApi register va revoke gui dung endpoint /push/devices', () async {
      final calls = <String>[];
      final api = PushDeviceApi(
        ApiClient(
          baseUrl: 'http://api.test',
          accessToken: () => 'jwt',
          httpClient: MockClient((req) async {
            calls.add('${req.method} ${req.url.path}');
            if (req.method == 'POST') {
              return http.Response.bytes(
                utf8.encode(jsonEncode({
                  'data': {
                    'id': 'd1',
                    'deviceId': 'qa-dev-1',
                    'platform': 'ANDROID',
                    'appVersion': '1.0.0',
                    'hasPushToken': true,
                  },
                })),
                200,
              );
            }
            return http.Response.bytes(utf8.encode(jsonEncode({'data': null})), 200);
          }),
        ),
      );

      final dev = await api.register(deviceId: 'qa-dev-1', platform: 'ANDROID', appVersion: '1.0.0', pushToken: 'tok');
      expect(dev.deviceId, 'qa-dev-1');
      expect(dev.hasPushToken, isTrue);

      await api.revoke('qa-dev-1');
      expect(calls, [
        'POST /api/v1/push/devices',
        'DELETE /api/v1/push/devices/qa-dev-1',
      ]);
    });

    testWidgets('TC04 ReviewInboxPage tai danh sach danh gia va hien thi trang thai rong an toan', (tester) async {
      tester.view.physicalSize = const Size(430, 900);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);

      final client = MockClient((req) async {
        if (req.url.path.endsWith('/reviews/templates')) {
          return http.Response.bytes(utf8.encode(jsonEncode({'data': []})), 200);
        }
        return http.Response.bytes(
          utf8.encode(jsonEncode({'data': {'available': true, 'total': 0, 'items': []}})),
          200,
        );
      });
      final session = SessionController(
        api: ApiClient(baseUrl: 'http://api.test', accessToken: () => 'jwt', httpClient: client),
        auth: _FakeAuth(),
      );
      session.applyProfileForTesting(
        Me.fromJson({
          'userId': 'u1',
          'email': 'owner@cxshield.test',
          'onboarded': true,
          'memberships': [
            {'membershipId': 'm1', 'role': 'OWNER', 'business': {'id': 'biz1', 'brandName': 'QA Cafe'}},
          ],
        }),
        loadedBranches: const [Branch(id: 'br1', businessId: 'biz1', code: 'CN01', name: 'Chi nhanh 1')],
      );

      await tester.pumpWidget(
        MaterialApp(theme: AppTheme.light(), home: Scaffold(body: ReviewInboxPage(session: session))),
      );
      await tester.pumpAndSettle();

      expect(find.text('Đánh giá Google'), findsOneWidget);
    });
  });
}
