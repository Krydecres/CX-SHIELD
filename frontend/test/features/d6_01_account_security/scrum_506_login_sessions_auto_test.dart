import 'dart:async';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d6_01_account_security/account_security_page.dart';
import 'package:cx_shield/features/d6_01_account_security/security_api.dart';
import 'package:cx_shield/features/d6_01_account_security/security_models.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => events.stream;

  @override
  User? get currentUser => null;

  @override
  Session? get currentSession => null;
}

class _FakeSecurityApi extends SecurityApi {
  _FakeSecurityApi(super.client);

  final List<String> revokedIds = [];
  int revokeOthersCalls = 0;

  List<LoginSessionItem> active = [
    LoginSessionItem(
      id: 'sess-current',
      deviceName: 'Chrome · Windows',
      ipAddress: '113.161.10.2',
      loginMethod: 'PASSWORD_2FA',
      createdAt: DateTime.utc(2026, 12, 10, 8, 0),
      lastSeenAt: DateTime.utc(2026, 12, 10, 9, 0),
      current: true,
    ),
    LoginSessionItem(
      id: 'sess-other-1',
      deviceName: 'Safari · iOS',
      ipAddress: '14.187.22.5',
      loginMethod: 'GOOGLE_OAUTH',
      createdAt: DateTime.utc(2026, 12, 10, 7, 30),
      lastSeenAt: DateTime.utc(2026, 12, 10, 8, 45),
      current: false,
    ),
    LoginSessionItem(
      id: 'sess-other-2',
      deviceName: 'Firefox · Linux',
      ipAddress: '14.187.22.9',
      loginMethod: 'PASSWORD',
      createdAt: DateTime.utc(2026, 12, 9, 10, 0),
      lastSeenAt: DateTime.utc(2026, 12, 9, 11, 0),
      current: false,
    ),
  ];

  @override
  Future<TwoFactorStatus> getTwoFactorStatus() async => const TwoFactorStatus(
    enabled: false,
    method: 'TOTP',
    remainingRecoveryCodes: 0,
  );

  @override
  Future<PasswordPolicy> getPasswordPolicy() async => const PasswordPolicy(
    changedAt: null,
    expiresAt: null,
    daysRemaining: 90,
    expired: false,
    warning: false,
    maxAgeDays: 90,
  );

  @override
  Future<LoginSessionsData> listSessions() async => LoginSessionsData(
    activeSessions: List.of(active),
    recentHistory: List.of(active),
    anomalyWarning: active.length >= 2
        ? 'Phát hiện đăng nhập từ nhiều địa chỉ IP khác nhau (113.161.10.2, 14.187.22.5).'
        : null,
  );

  @override
  Future<void> revokeSession(String sessionId) async {
    revokedIds.add(sessionId);
    active.removeWhere((s) => s.id == sessionId);
  }

  @override
  Future<void> revokeOtherSessions() async {
    revokeOthersCalls++;
    active.removeWhere((s) => !s.current);
  }
}

void main() {
  group('SCRUM-506 (E32.3 qa-auto) — AccountSecurityPage D6-03 Sessions UI', () {
    late _FakeAuth fakeAuth;
    late ApiClient apiClient;
    late SessionController session;
    late _FakeSecurityApi fakeApi;

    setUp(() {
      fakeAuth = _FakeAuth();
      apiClient = ApiClient(
        baseUrl: 'http://localhost:8080/api/v1',
        accessToken: () => 'fake-token',
        httpClient: MockClient((_) async => http.Response('{}', 200)),
      );
      session = SessionController(api: apiClient, auth: fakeAuth);
      fakeApi = _FakeSecurityApi(apiClient);
    });

    tearDown(() async {
      session.dispose();
      await fakeAuth.events.close();
    });

    Widget buildApp() {
      return MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(
          body: AccountSecurityPage(
            session: session,
            api: fakeApi,
            auth: fakeAuth,
            initialTab: 2,
          ),
        ),
      );
    }

    testWidgets('TC-AUTO-506-04: renders active devices, current badge, anomaly banner and 7-day history', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(1280, 1400);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      await tester.pumpWidget(buildApp());
      await tester.pumpAndSettle();

      expect(find.text('Đang đăng nhập (3)'), findsOneWidget);
      expect(find.text('Thiết bị này'), findsOneWidget);
      expect(find.textContaining('Chrome · Windows'), findsWidgets);
      expect(find.textContaining('Safari · iOS'), findsWidgets);
      expect(find.textContaining('Phát hiện đăng nhập từ nhiều địa chỉ IP khác nhau'), findsOneWidget);
      expect(find.text('Lịch sử đăng nhập thành công (7 ngày)'), findsOneWidget);
      expect(find.text('Thu hồi'), findsNWidgets(2));
    });

    testWidgets('TC-AUTO-506-05: revokes single foreign device and revokes all other devices', (tester) async {
      tester.view.physicalSize = const Size(1280, 1400);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      await tester.pumpWidget(buildApp());
      await tester.pumpAndSettle();

      // Revoke first foreign device
      await tester.tap(find.text('Thu hồi').first);
      await tester.pumpAndSettle();

      expect(fakeApi.revokedIds, ['sess-other-1']);
      expect(find.text('Đang đăng nhập (2)'), findsOneWidget);
      expect(find.text('Đã thu hồi phiên đăng nhập từ xa.'), findsOneWidget);

      // Revoke all remaining foreign devices
      await tester.tap(find.text('Đăng xuất tất cả thiết bị khác'));
      await tester.pumpAndSettle();

      expect(fakeApi.revokeOthersCalls, 1);
      expect(find.text('Đang đăng nhập (1)'), findsOneWidget);
      expect(find.text('Đã đăng xuất khỏi tất cả các thiết bị khác.'), findsOneWidget);
    });
  });
}
