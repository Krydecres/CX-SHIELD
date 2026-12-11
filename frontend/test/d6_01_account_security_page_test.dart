import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d6_01_account_security/account_security_page.dart';
import 'package:cx_shield/features/d6_01_account_security/security_api.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

/// SCRUM-534 / SCRUM-540 — widget test cho D6-01 (2FA, mật khẩu) và D6-02 (SSO domain).
/// Trước đây hai tab này chưa có test nào nên lỗi hiển thị chỉ được phát hiện bằng tay.
class FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => events.stream;
}

void main() {
  const me = {
    'userId': 'u1',
    'email': 'chu@example.com',
    'onboarded': true,
    'memberships': [
      {
        'membershipId': 'm1',
        'role': 'OWNER',
        'business': {'id': 'biz', 'brandName': 'Maison'},
      },
    ],
  };

  const twoFactorOff = {'enabled': false, 'method': 'TOTP', 'remainingRecoveryCodes': 0};
  const twoFactorOn = {'enabled': true, 'method': 'TOTP', 'remainingRecoveryCodes': 5};
  const sessions = {
    'activeSessions': [
      {
        'id': 's1',
        'deviceName': 'Chrome · Windows',
        'ipAddress': '113.161.10.2',
        'loginMethod': 'PASSWORD_2FA',
        'current': true,
      },
    ],
    'recentHistory': <Object>[],
  };
  const policy = {
    'daysRemaining': 30,
    'expired': false,
    'warning': false,
    'maxAgeDays': 90,
  };
  const ssoDomains = {
    'enforceSso': false,
    'domains': [
      {
        'id': 'd1',
        'businessId': 'biz',
        'provider': 'GOOGLE',
        'allowedDomain': 'maison.vn',
        'enforceSso': false,
        'status': 'VERIFIED',
      },
    ],
  };

  /// Dựng trang với API giả; [overrides] cho phép thay một endpoint cụ thể.
  (SessionController, SecurityApi, List<String>) build({
    Map<String, Object> overrides = const {},
    int? status,
  }) {
    final calls = <String>[];
    final routes = <String, Object>{
      '/api/v1/security/2fa': twoFactorOff,
      '/api/v1/security/sessions': sessions,
      '/api/v1/security/password-policy': policy,
      '/api/v1/businesses/biz/security/sso-domains': ssoDomains,
      ...overrides,
    };
    final client = MockClient((request) async {
      calls.add('${request.method} ${request.url.path}');
      if (status != null) {
        return http.Response.bytes(
          utf8.encode(jsonEncode({'code': 'ERROR', 'message': 'Đã có lỗi xảy ra.'})),
          status,
        );
      }
      final body = routes[request.url.path];
      if (body == null) {
        return http.Response.bytes(utf8.encode(jsonEncode({'message': 'x'})), 404);
      }
      return http.Response.bytes(utf8.encode(jsonEncode(body)), 200);
    });
    final apiClient = ApiClient(baseUrl: 'http://api.test', accessToken: () => 'token', httpClient: client);
    final session = SessionController(api: apiClient, auth: FakeAuth());
    session.applyProfileForTesting(Me.fromJson(me));
    return (session, SecurityApi(apiClient), calls);
  }

  Future<void> pumpPage(WidgetTester tester, SessionController session, SecurityApi api,
      {int tab = 0}) async {
    tester.view.physicalSize = const Size(1200, 1600);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: AccountSecurityPage(session: session, api: api, initialTab: tab)),
      ),
    );
    await tester.pumpAndSettle();
  }

  group('D6-01 · 2FA và mật khẩu', () {
    testWidgets('chưa bật 2FA thì hiện chip "Chưa bật 2FA" và nút bật', (tester) async {
      final (session, api, _) = build();
      await pumpPage(tester, session, api);

      expect(tester.takeException(), isNull);
      expect(find.text('Xác thực hai lớp (2FA)'), findsOneWidget);
      expect(find.text('Chưa bật 2FA'), findsOneWidget);
      expect(find.text('Bật 2FA'), findsOneWidget);
      expect(find.text('2FA đang bật'), findsNothing);
    });

    testWidgets('đã bật 2FA thì hiện số mã dự phòng còn lại', (tester) async {
      final (session, api, _) = build(overrides: {'/api/v1/security/2fa': twoFactorOn});
      await pumpPage(tester, session, api);

      expect(find.text('2FA đang bật'), findsOneWidget);
      expect(find.textContaining('5 mã dự phòng'), findsOneWidget);
      expect(find.text('Bật 2FA'), findsNothing);
    });

    testWidgets('tải đủ 4 endpoint khi mở trang', (tester) async {
      final (session, api, calls) = build();
      await pumpPage(tester, session, api);

      expect(calls, contains('GET /api/v1/security/2fa'));
      expect(calls, contains('GET /api/v1/security/sessions'));
      expect(calls, contains('GET /api/v1/security/password-policy'));
      expect(calls, contains('GET /api/v1/businesses/biz/security/sso-domains'));
    });

    testWidgets('API lỗi thì hiện thông báo lỗi, không crash', (tester) async {
      final (session, api, _) = build(status: 500);
      await pumpPage(tester, session, api);

      expect(tester.takeException(), isNull);
      expect(find.textContaining('Đã có lỗi xảy ra'), findsOneWidget);
    });
  });

  group('D6-02 · Google Workspace SSO', () {
    testWidgets('tab SSO liệt kê domain đã cấu hình', (tester) async {
      final (session, api, _) = build();
      await pumpPage(tester, session, api, tab: 1);

      expect(tester.takeException(), isNull);
      expect(find.text('Google Workspace · Domain được phép đăng nhập'), findsOneWidget);
      expect(find.text('maison.vn'), findsOneWidget);
      expect(find.text('Thêm domain'), findsOneWidget);
    });

    testWidgets('chưa cấu hình domain thì hiện trạng thái rỗng', (tester) async {
      final (session, api, _) = build(overrides: {
        '/api/v1/businesses/biz/security/sso-domains': {'enforceSso': false, 'domains': <Object>[]},
      });
      await pumpPage(tester, session, api, tab: 1);

      expect(find.text('Chưa cấu hình domain doanh nghiệp nào.'), findsOneWidget);
    });
  });

  group('D6-03 · Phiên đăng nhập', () {
    testWidgets('tab phiên hiển thị thiết bị đang dùng', (tester) async {
      final (session, api, _) = build();
      await pumpPage(tester, session, api, tab: 2);

      expect(tester.takeException(), isNull);
      expect(find.text('Chrome · Windows'), findsOneWidget);
      expect(find.textContaining('IP: 113.161.10.2'), findsOneWidget);
      expect(find.text('Thiết bị này'), findsOneWidget);
    });
  });
}
