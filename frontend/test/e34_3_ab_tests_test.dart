import 'dart:async';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d6_09_ab_tests/ab_test_api.dart';
import 'package:cx_shield/features/d6_09_ab_tests/ab_tests_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final _events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => _events.stream;
}

class _FakeAbTestApi extends AbTestApi {
  _FakeAbTestApi() : super(ApiClient(baseUrl: 'http://localhost:8080'));

  final List<AbTestModel> _tests = [
    const AbTestModel(
      id: 'ab-1',
      businessId: 'biz-1',
      name: 'Thử nghiệm lời mời nhận voucher vs lời mời chân thành',
      status: 'RUNNING',
      recommendedWinner: 'B',
      variantA: AbTestVariantModel(
        id: 'va',
        variantKey: 'A',
        trafficWeight: 50,
        headlineText: 'Chia sẻ cảm nhận trong 15 giây',
        ctaText: 'Đánh giá Google',
        buttonPosition: 'BOTTOM',
        impressions: 200,
        surveyCompletions: 120,
        googleClicks: 48,
        completionRatePct: 60.0,
        googleCtrPct: 24.0,
      ),
      variantB: AbTestVariantModel(
        id: 'vb',
        variantKey: 'B',
        trafficWeight: 50,
        headlineText: 'Nhận ngay Voucher giảm 20%',
        ctaText: 'Nhận quà & Đánh giá',
        bannerImageUrl: 'https://images.cxshield.local/gift.png',
        buttonPosition: 'STICKY_BOTTOM',
        impressions: 200,
        surveyCompletions: 156,
        googleClicks: 74,
        completionRatePct: 78.0,
        googleCtrPct: 37.0,
      ),
    ),
  ];

  String? chosenWinner;
  bool createCalled = false;

  @override
  Future<AbTestListModel> listTests(String businessId) async {
    return AbTestListModel(
      items: List.of(_tests),
      runningCount: _tests.where((e) => e.status == 'RUNNING').length,
      canManage: true,
    );
  }

  @override
  Future<AbTestModel> selectWinner(
    String businessId,
    String testId,
    String variantKey,
  ) async {
    chosenWinner = variantKey;
    final old = _tests.first;
    final updated = AbTestModel(
      id: old.id,
      businessId: old.businessId,
      name: old.name,
      status: 'CONCLUDED',
      winnerVariantKey: variantKey,
      variantA: old.variantA,
      variantB: old.variantB,
    );
    _tests[0] = updated;
    return updated;
  }

  @override
  Future<AbTestModel> createTest(
    String businessId,
    Map<String, dynamic> body,
  ) async {
    createCalled = true;
    final created = AbTestModel(
      id: 'ab-2',
      businessId: businessId,
      name: body['name'] as String,
      status: 'RUNNING',
      variantA: const AbTestVariantModel(
        id: 'va2',
        variantKey: 'A',
        trafficWeight: 50,
        headlineText: 'Bản A mới',
        ctaText: 'CTA A',
        buttonPosition: 'BOTTOM',
        impressions: 0,
        surveyCompletions: 0,
        googleClicks: 0,
        completionRatePct: 0,
        googleCtrPct: 0,
      ),
      variantB: const AbTestVariantModel(
        id: 'vb2',
        variantKey: 'B',
        trafficWeight: 50,
        headlineText: 'Bản B mới',
        ctaText: 'CTA B',
        buttonPosition: 'STICKY_BOTTOM',
        impressions: 0,
        surveyCompletions: 0,
        googleClicks: 0,
        completionRatePct: 0,
        googleCtrPct: 0,
      ),
    );
    _tests.add(created);
    return created;
  }
}

void main() {
  testWidgets(
    'SCRUM-490 (E34.3): D6-09 compares Variant A vs Variant B conversion rates, selects winner, and creates A/B test',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 1500);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.reset);

      final session = SessionController(
        api: ApiClient(baseUrl: 'http://localhost:8080', accessToken: () => 't'),
        auth: _FakeAuth(),
      );
      session.me = const Me(
        userId: 'u1',
        onboarded: true,
        memberships: [
          Membership(
            id: 'm1',
            role: 'OWNER',
            business: Business(id: 'biz-1', brandName: "Pizza 4P's"),
          ),
        ],
      );

      final api = _FakeAbTestApi();
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: Scaffold(body: AbTestsPage(session: session, api: api)),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.textContaining('78.0%'), findsOneWidget);
      expect(find.textContaining('37.0%'), findsOneWidget);

      // Keep Variant B as winner
      await tester.tap(find.byKey(const Key('ab_select_winner_ab-1_B')));
      await tester.pumpAndSettle();
      expect(api.chosenWinner, 'B');
      expect(find.text('ĐÃ GIỮ LẠI'), findsOneWidget);

      // Create new A/B test
      await tester.tap(find.byKey(const Key('ab_test_create_btn')));
      await tester.pumpAndSettle();
      await tester.enterText(
        find.byKey(const Key('ab_name_field')),
        'Test nút TOP vs BOTTOM',
      );
      await tester.tap(find.byKey(const Key('ab_dialog_save_btn')));
      await tester.pumpAndSettle();

      expect(api.createCalled, isTrue);
      expect(find.text('Test nút TOP vs BOTTOM'), findsOneWidget);
    },
  );
}
