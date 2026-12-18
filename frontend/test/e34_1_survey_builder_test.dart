import 'dart:async';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d6_07_survey_builder/m6_01_multi_survey_page.dart';
import 'package:cx_shield/features/d6_07_survey_builder/survey_builder_api.dart';
import 'package:cx_shield/features/d6_07_survey_builder/survey_builder_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final _events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => _events.stream;
}

class _FakeSurveyBuilderApi extends SurveyBuilderApi {
  _FakeSurveyBuilderApi() : super(ApiClient(baseUrl: 'http://localhost:8080'));

  final List<SurveyTemplateModel> _templates = [];
  Map<String, dynamic>? lastSubmission;

  static const _dentalTemplate = SurveyTemplateModel(
    id: 'tpl-dental',
    businessId: 'biz-1',
    title: 'Khảo sát Trải nghiệm Phòng khám Nha khoa',
    industry: 'DENTAL',
    npsEnabled: true,
    npsPrompt: 'Bạn sẵn sàng giới thiệu phòng khám cho người thân (0–10)?',
    active: true,
    responseCount: 0,
    questions: [
      SurveyQuestionModel(
        id: 'q1',
        sortOrder: 1,
        questionText: 'Mức độ êm ái khi điều trị?',
        questionType: 'RATING_SCALE',
        scaleMin: 1,
        scaleMax: 5,
        required: true,
      ),
      SurveyQuestionModel(
        id: 'q2',
        sortOrder: 2,
        questionText: 'Điểm nào khiến bạn chưa thoải mái?',
        questionType: 'TEXT',
        required: true,
        conditionQuestionOrder: 1,
        conditionOperator: 'LTE',
        conditionValue: '3',
      ),
    ],
  );

  @override
  Future<SurveyTemplateListModel> listTemplates(String businessId) async {
    return SurveyTemplateListModel(
      items: List.of(_templates),
      presets: const [
        IndustryPresetModel(
          industry: 'DENTAL',
          label: 'Nha khoa',
          title: 'Khảo sát Trải nghiệm Phòng khám Nha khoa',
          description: 'Mẫu chuẩn ngành nha khoa',
          questions: [
            SurveyQuestionModel(
              sortOrder: 1,
              questionText: 'Mức độ êm ái?',
              questionType: 'RATING_SCALE',
            ),
          ],
        ),
      ],
      canManage: true,
    );
  }

  @override
  Future<SurveyTemplateModel> createFromPreset(
    String businessId,
    String industry, {
    String? branchId,
  }) async {
    _templates.add(_dentalTemplate);
    return _dentalTemplate;
  }

  @override
  Future<SurveyTemplateModel> getPublicForm(String templateId) async =>
      _dentalTemplate;

  @override
  Future<SubmitSurveyResultModel> submitPublicForm(
    String templateId,
    Map<String, dynamic> body,
  ) async {
    lastSubmission = body;
    return const SubmitSurveyResultModel(
      submissionId: 'sub-1',
      templateId: 'tpl-dental',
      npsScore: 9,
      npsGroup: 'PROMOTER',
      answeredCount: 2,
    );
  }
}

void main() {
  testWidgets(
    'SCRUM-488 (E34.1): D6-07 creates survey from industry preset',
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
            business: Business(id: 'biz-1', brandName: 'Nha Khoa Tâm Đức'),
          ),
        ],
      );

      final api = _FakeSurveyBuilderApi();
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: Scaffold(body: SurveyBuilderPage(session: session, api: api)),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Nha khoa'), findsOneWidget);
      await tester.tap(find.byKey(const Key('preset_use_DENTAL')));
      await tester.pumpAndSettle();

      expect(find.textContaining('Đã khởi tạo khảo sát mẫu ngành Nha khoa'), findsOneWidget);
    },
  );

  testWidgets(
    'SCRUM-488 (E34.1): M6-01 dynamically reveals conditional question and submits with NPS 0-10',
    (tester) async {
      tester.view.physicalSize = const Size(800, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.reset);

      final api = _FakeSurveyBuilderApi();
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: M601MultiSurveyPage(templateId: 'tpl-dental', api: api),
        ),
      );
      await tester.pumpAndSettle();

      // Initially Q1 is visible, conditional Q2 (only when Q1 <= 3) is hidden
      expect(find.byKey(const Key('m601_question_1')), findsOneWidget);
      expect(find.byKey(const Key('m601_question_2')), findsNothing);

      // Select rating 5 -> Q2 stays hidden
      await tester.tap(find.byKey(const Key('m601_q1_scale_5')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('m601_question_2')), findsNothing);

      // Select rating 2 (<= 3) -> Q2 immediately appears!
      await tester.tap(find.byKey(const Key('m601_q1_scale_2')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('m601_question_2')), findsOneWidget);

      await tester.enterText(
        find.byKey(const Key('m601_q2_text')),
        'Phòng chờ hơi lạnh',
      );
      await tester.tap(find.byKey(const Key('m601_nps_9')));
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const Key('m601_submit_btn')));
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('m601_thank_you_title')), findsOneWidget);
      expect(api.lastSubmission?['npsScore'], 9);
    },
  );
}
