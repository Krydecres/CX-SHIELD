import 'dart:async';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d3_06_brand_settings/brand_settings_api.dart';
import 'package:cx_shield/features/d3_06_brand_settings/brand_settings_models.dart';
import 'package:cx_shield/features/d3_06_brand_settings/brand_settings_page.dart';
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

class _FakeBrandApi extends BrandSettingsApi {
  _FakeBrandApi(this.current) : super(ApiClient(baseUrl: 'http://api.test', accessToken: () => 't'));

  BrandSettingsModel current;
  int updateCalls = 0;

  @override
  Future<BrandSettingsModel> getBrandSettings(String businessId) async => current;

  @override
  Future<BrandSettingsModel> updateBrandSettings({
    required String businessId,
    String? logoUrl,
    required String primaryColor,
    String? thankYouMessage,
  }) async {
    updateCalls++;
    current = BrandSettingsModel(
      businessId: businessId,
      logoUrl: logoUrl,
      primaryColor: primaryColor,
      thankYouMessage: thankYouMessage,
    );
    return current;
  }
}

/// SCRUM-364: [E4.2] Kiểm thử tự động (qa-auto) màn D3-06 Tùy biến thương hiệu (Frontend).
/// Story cha: SCRUM-132 | Task code: SCRUM-276.
void main() {
  SessionController createSession(String role) {
    final controller = SessionController(
      api: ApiClient(
        baseUrl: 'http://api.test',
        accessToken: () => 'test-jwt',
        httpClient: MockClient((_) async => http.Response('{}', 200, headers: {'content-type': 'application/json'})),
      ),
      auth: _FakeAuth(),
    );
    controller.me = Me.fromJson({
      'userId': 'u-qa-364',
      'onboarded': true,
      'memberships': [
        {
          'membershipId': 'm-qa-364',
          'role': role,
          'business': {'id': 'biz-1', 'brandName': 'Maison Coffee QA'},
        },
      ],
    });
    controller.branches = const [
      Branch(id: 'br-1', businessId: 'biz-1', code: 'CN01', name: 'Quận 1'),
    ];
    controller.selectedBranch = controller.branches.first;
    controller.status = SessionStatus.ready;
    return controller;
  }

  testWidgets('TC-03: Smoke OWNER mở D3-06, cập nhật màu chủ đạo & lời cảm ơn và lưu thành công', (tester) async {
    tester.view.physicalSize = const Size(1440, 1400);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final api = _FakeBrandApi(
      const BrandSettingsModel(businessId: 'biz-1', primaryColor: '#1E40AF', thankYouMessage: 'Cảm ơn!'),
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: BrandSettingsPage(session: createSession('OWNER'), api: api)),
      ),
    );
    await tester.pumpAndSettle();

    final fields = find.byType(TextFormField);
    await tester.enterText(fields.at(0), '#0F766E');
    await tester.enterText(fields.at(1), 'Cảm ơn bạn đã ghé Maison Coffee!');

    final saveBtn = find.textContaining('Lưu').first;
    await tester.ensureVisible(saveBtn);
    await tester.tap(saveBtn);
    await tester.pumpAndSettle();

    expect(api.updateCalls, 1);
    expect(api.current.primaryColor, '#0F766E');
    expect(api.current.thankYouMessage, 'Cảm ơn bạn đã ghé Maison Coffee!');
  });

  testWidgets('TC-04: Automation D3-06 chặn lưu khi nhập mã màu hex không hợp lệ', (tester) async {
    tester.view.physicalSize = const Size(1440, 1400);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final api = _FakeBrandApi(
      const BrandSettingsModel(businessId: 'biz-1', primaryColor: '#1E40AF'),
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: BrandSettingsPage(session: createSession('OWNER'), api: api)),
      ),
    );
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextFormField).at(0), 'INVALID');
    final saveBtn = find.textContaining('Lưu').first;
    await tester.ensureVisible(saveBtn);
    await tester.tap(saveBtn);
    await tester.pumpAndSettle();

    expect(api.updateCalls, 0);
  });
}
