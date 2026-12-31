import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/core/theme/theme_controller.dart';
import 'package:cx_shield/features/d5_13_api_keys/api_keys_api.dart';
import 'package:cx_shield/features/d5_13_api_keys/api_keys_models.dart';
import 'package:cx_shield/features/d5_13_api_keys/api_keys_page.dart';

class _FakeAuth extends GoTrueClient {
  _FakeAuth() : super(url: 'http://localhost', headers: const {}, autoRefreshToken: false);

  @override
  User? get currentUser => null;
}

class _FakeApiKeysApi extends ApiKeysApi {
  _FakeApiKeysApi() : super();

  List<ApiKeyItem> keys = [
    ApiKeyItem(
      id: 'k1',
      businessId: 'biz-1',
      branchId: 'br-1',
      name: 'CRM Sync',
      keyPrefix: 'cxs_live_1234567',
      status: 'ACTIVE',
      createdAt: DateTime.parse('2026-12-01T10:00:00Z'),
    ),
  ];

  List<ApiRequestLogItem> logs = [
    ApiRequestLogItem(
      id: 'l1',
      apiKeyId: 'k1',
      businessId: 'biz-1',
      branchId: 'br-1',
      httpMethod: 'GET',
      endpoint: '/api/v1/external/reviews',
      httpStatus: 200,
      isSuccess: true,
      ipAddress: '127.0.0.1',
      createdAt: DateTime.parse('2026-12-01T10:05:00Z'),
    ),
  ];

  bool shouldFail = false;

  @override
  Future<List<ApiKeyItem>> listKeys({
    required String businessId,
    required String branchId,
  }) async {
    if (shouldFail) throw Exception('network error');
    return keys;
  }

  @override
  Future<List<ApiRequestLogItem>> listLogs({
    required String businessId,
    required String branchId,
    int limit = 50,
  }) async {
    if (shouldFail) throw Exception('network error');
    return logs;
  }

  @override
  Future<CreatedApiKey> createKey({
    required String businessId,
    required String branchId,
    required String name,
  }) async {
    final created = CreatedApiKey(
      id: 'k2',
      businessId: businessId,
      branchId: branchId,
      name: name,
      keyPrefix: 'cxs_live_newkey1',
      plainKey: 'cxs_live_newkey1_full_secret_value',
      status: 'ACTIVE',
      createdAt: DateTime.parse('2026-12-02T01:00:00Z'),
    );
    keys = [
      ApiKeyItem(
        id: created.id,
        businessId: businessId,
        branchId: branchId,
        name: name,
        keyPrefix: created.keyPrefix,
        status: 'ACTIVE',
        createdAt: created.createdAt,
      ),
      ...keys,
    ];
    return created;
  }

  @override
  Future<ApiKeyItem> revokeKey({
    required String businessId,
    required String branchId,
    required String keyId,
  }) async {
    keys = keys
        .map((k) => k.id == keyId
            ? ApiKeyItem(
                id: k.id,
                businessId: k.businessId,
                branchId: k.branchId,
                name: k.name,
                keyPrefix: k.keyPrefix,
                status: 'REVOKED',
                createdAt: k.createdAt,
                revokedAt: DateTime.parse('2026-12-02T01:05:00Z'),
              )
            : k)
        .toList();
    return keys.firstWhere((k) => k.id == keyId);
  }
}

SessionController _buildSession() {
  final client = MockClient((_) async => http.Response('{}', 200));
  final auth = _FakeAuth();
  addTearDown(auth.stopAutoRefresh);
  final controller = SessionController(
    api: ApiClient(baseUrl: 'http://api', accessToken: () => 'token', httpClient: client),
    auth: auth,
  );
  controller.me = Me.fromJson({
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
  const branch = Branch(
    id: 'br-1',
    businessId: 'biz-1',
    name: 'Chi nhánh Q1',
    code: 'cn-q1',
    address: 'Q1, HCM',
    status: 'ACTIVE',
  );
  controller.branches = [branch];
  controller.selectedBranch = branch;
  controller.status = SessionStatus.ready;
  return controller;
}

void main() {
  testWidgets('D5-13 hiển thị danh sách API Key, logs và cho phép tạo/thu hồi key', (tester) async {
    tester.view.physicalSize = const Size(1400, 1200);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    SharedPreferences.setMockInitialValues({});
    final prefs = await SharedPreferences.getInstance();
    final fakeApi = _FakeApiKeysApi();
    final session = _buildSession();

    await tester.pumpWidget(
      ThemeScope(
        controller: ThemeController(prefs),
        child: MaterialApp(
          theme: AppTheme.light(),
          home: Scaffold(body: ApiKeysPage(session: session, api: fakeApi)),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('CRM Sync (cxs_live_1234567...)'), findsOneWidget);
    expect(find.text('GET /api/v1/external/reviews (200)'), findsOneWidget);

    await tester.tap(find.text('Tạo API Key'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField), 'ERP Sync');
    await tester.tap(find.text('Tạo key'));
    await tester.pumpAndSettle();

    expect(find.text('API Key đã được tạo'), findsOneWidget);
    expect(find.text('cxs_live_newkey1_full_secret_value'), findsOneWidget);

    await tester.tap(find.text('Đã lưu'));
    await tester.pumpAndSettle();

    expect(find.text('ERP Sync (cxs_live_newkey1...)'), findsOneWidget);

    await tester.tap(find.text('Thu hồi').first);
    await tester.pumpAndSettle();

    await tester.tap(find.text('Xác nhận thu hồi'));
    await tester.pumpAndSettle();

    expect(find.textContaining('Trạng thái: Đã thu hồi'), findsOneWidget);
  });

  testWidgets('D5-13 hiển thị trạng thái lỗi khi tải dữ liệu thất bại', (tester) async {
    tester.view.physicalSize = const Size(1400, 1200);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    SharedPreferences.setMockInitialValues({});
    final prefs = await SharedPreferences.getInstance();
    final fakeApi = _FakeApiKeysApi()..shouldFail = true;
    final session = _buildSession();

    await tester.pumpWidget(
      ThemeScope(
        controller: ThemeController(prefs),
        child: MaterialApp(
          theme: AppTheme.light(),
          home: Scaffold(body: ApiKeysPage(session: session, api: fakeApi)),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.textContaining('Không thể tải dữ liệu API Key'), findsOneWidget);
    expect(find.text('Thử lại'), findsOneWidget);
  });
}
