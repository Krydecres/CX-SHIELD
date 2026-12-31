import 'dart:async';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d6_08_nps_analytics/m6_01_nps_survey_page.dart';
import 'package:cx_shield/features/d6_08_nps_analytics/nps_analytics_page.dart';
import 'package:cx_shield/features/d6_08_nps_analytics/nps_api.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final _events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => _events.stream;
}

class _FakeNpsApi extends NpsApi {
  _FakeNpsApi() : super(ApiClient(baseUrl: 'http://localhost:8080'));

  bool enabled = true;
  int lastRequestedDays = 30;
  Map<String, dynamic>? lastSubmitted;

  @override
  Future<NpsAnalyticsModel> getAnalytics(
    String businessId, {
    int periodDays = 30,
    String? branchId,
  }) async {
    lastRequestedDays = periodDays;
    return NpsAnalyticsModel(
      npsEnabled: enabled,
      questionPrompt:
          'Bạn sẵn sàng giới thiệu chúng tôi cho bạn bè ở mức độ nào (0–10)?',
      periodDays: periodDays,
      npsScore: 42,
      previousNpsScore: 30,
      deltaNps: 12,
      avgCsat: 4.5,
      totalResponses: 20,
      promoters: 12,
      passives: 4,
      detractors: 4,
      promoterPct: 60,
      passivePct: 20,
      detractorPct: 20,
      branches: const [
        BranchNpsComparisonModel(
          branchId: 'br-1',
          branchName: 'Chi nhánh Quận 1',
          npsScore: 65,
          avgCsat: 4.8,
          totalResponses: 12,
          promoters: 9,
          passives: 2,
          detractors: 1,
        ),
        BranchNpsComparisonModel(
          branchId: 'br-2',
          branchName: 'Chi nhánh Quận 3',
          npsScore: 0,
          avgCsat: 4.0,
          totalResponses: 8,
          promoters: 3,
          passives: 2,
          detractors: 3,
        ),
      ],
      trend: const [],
      canManage: true,
    );
  }

  @override
  Future<NpsConfigModel> updateSettings(
    String businessId, {
    required bool npsEnabled,
    String? questionPrompt,
  }) async {
    enabled = npsEnabled;
    return NpsConfigModel(
      businessId: businessId,
      npsEnabled: enabled,
      questionPrompt: 'Câu hỏi NPS',
    );
  }

  @override
  Future<NpsConfigModel> getPublicConfig(String businessId) async {
    return NpsConfigModel(
      businessId: businessId,
      npsEnabled: enabled,
      questionPrompt:
          'Bạn sẵn sàng giới thiệu chúng tôi cho bạn bè ở mức độ nào (0–10)?',
    );
  }

  @override
  Future<SubmitNpsResultModel> submitPublicNps(
    String businessId,
    Map<String, dynamic> body,
  ) async {
    lastSubmitted = body;
    return const SubmitNpsResultModel(
      id: 'resp-1',
      npsScore: 10,
      csatRating: 5,
      segment: 'PROMOTER',
    );
  }
}

void main() {
  testWidgets(
    'SCRUM-489 (E34.2): D6-08 displays NPS score, branch comparison, period filter and toggle',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 1400);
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
            business: Business(id: 'biz-1', brandName: 'The Coffee House'),
          ),
        ],
      );

      final api = _FakeNpsApi();
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: Scaffold(body: NpsAnalyticsPage(session: session, api: api)),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('+42'), findsOneWidget);
      expect(find.text('Chi nhánh Quận 1'), findsOneWidget);
      expect(find.text('Chi nhánh Quận 3'), findsOneWidget);

      await tester.tap(find.byKey(const Key('nps_period_90')));
      await tester.pumpAndSettle();
      expect(api.lastRequestedDays, 90);

      await tester.tap(find.byKey(const Key('nps_enable_switch')));
      await tester.pumpAndSettle();
      expect(api.enabled, isFalse);
    },
  );

  testWidgets(
    'SCRUM-489 (E34.2): M6-01 submits parallel CSAT star rating and NPS 0-10 score',
    (tester) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.reset);

      final api = _FakeNpsApi();
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: M601NpsSurveyPage(businessId: 'biz-1', api: api),
        ),
      );
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const Key('csat_star_4')));
      await tester.tap(find.byKey(const Key('nps_score_10')));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const Key('nps_submit_btn')));
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('nps_thank_you_title')), findsOneWidget);
      expect(api.lastSubmitted?['npsScore'], 10);
      expect(api.lastSubmitted?['csatRating'], 4);
    },
  );
}
