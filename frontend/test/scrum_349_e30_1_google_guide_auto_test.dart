import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import 'package:cx_shield/core/models/rate_result_model.dart';
import 'package:cx_shield/core/models/reward_offer_model.dart';
import 'package:cx_shield/core/models/survey_init_model.dart';
import 'package:cx_shield/core/services/survey_api_service.dart';
import 'package:cx_shield/screens/m1_02_google_review_screen.dart';

/// Automation & Regression test suite for SCRUM-349 ([E30.1] M1-03 Hướng dẫn đánh giá Google).
void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  final List<String> clipboardWrites = [];

  setUp(() {
    clipboardWrites.clear();
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(SystemChannels.platform, (call) async {
      if (call.method == 'Clipboard.setData') {
        final args = call.arguments as Map<dynamic, dynamic>?;
        clipboardWrites.add((args?['text'] ?? '').toString());
        return null;
      }
      return null;
    });
  });

  tearDown(() {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(SystemChannels.platform, null);
  });

  SurveyInitModel makeSurvey() => SurveyInitModel(
        sessionId: 'auto-sess-349',
        qrCode: 'QR-AUTO-349',
        businessName: 'QA Automation Cafe',
        branchName: 'Chi nhánh Auto 01',
        tableOrAreaCode: 'Bàn Auto 01',
        hotline: '0909111222',
        primaryColor: '#1E3A8A',
      );

  group('SCRUM-349 (E30.1) — Automation & Regression Smoke Tests cho M1-03', () {
    void useMobilePortrait(WidgetTester tester) {
      // Dùng viewport cao (600x1200) để tránh RenderFlex overflow của bottom sheet M1-03 (đã báo Bug Jira).
      tester.view.physicalSize = const Size(600, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.reset);
    }

    testWidgets('AUTO-349-01: Smoke luồng chính 5 sao -> mở chỉ dẫn nhanh -> đóng -> copy & chuyển Google Maps',
        (tester) async {
      useMobilePortrait(tester);
      bool redirectCalled = false;
      final api = SurveyApiService(
        client: MockClient((req) async {
          if (req.url.path.contains('/google-redirect')) {
            redirectCalled = true;
          }
          return http.Response(
            '{"success":true,"data":{"googleReviewUrl":"https://search.google.com/local/writereview?placeid=ChIJAutoTestPlace"}}',
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: M102GoogleReviewScreen(
            surveyData: makeSurvey(),
            rateResult: RateResultModel(
              responseId: 'resp-auto-5',
              sessionId: 'auto-sess-349',
              starRating: 5,
              sentimentGroup: 'POSITIVE',
              targetScreen: 'M1-02',
              allowUrgentCall: false,
              message: 'Cảm ơn bạn đã hài lòng!',
              hotline: '0909111222',
              reviewDirectUrl:
                  'https://search.google.com/local/writereview?placeid=ChIJAutoTestPlace',
              suggestedKeywords: const ['Đồ uống ngon', 'Phục vụ nhanh'],
            ),
            apiService: api,
          ),
        ),
      );

      // 1. Xác nhận lời cảm ơn 5 sao và nút chỉ dẫn nhanh
      expect(find.text('Cảm ơn bạn đã chấm 5 sao!'), findsOneWidget);
      await tester.tap(find.byKey(const Key('google-review-guide-button')));
      await tester.pumpAndSettle();

      // 2. Xác nhận nội dung chỉ dẫn nhanh hiển thị đầy đủ
      expect(
        find.text('Chỉ dẫn nhanh thao tác đánh giá trên Google Maps'),
        findsOneWidget,
      );
      expect(find.textContaining('Bấm Gửi/Đăng'), findsOneWidget);

      // 3. Đóng bottom sheet và bấm Đăng Đánh Giá Lên Google Maps
      Navigator.of(tester.element(find.text('Chỉ dẫn nhanh thao tác đánh giá trên Google Maps'))).pop();
      await tester.pumpAndSettle();

      final cta = find.text('Đăng Đánh Giá Lên Google Maps');
      await tester.ensureVisible(cta);
      await tester.tap(cta);
      await tester.pumpAndSettle();

      expect(redirectCalled, isTrue);
      expect(clipboardWrites, isNotEmpty);
      expect(clipboardWrites.last, contains('QA Automation Cafe'));
    });

    testWidgets('AUTO-349-02: Luồng 4 sao hiển thị lời cảm ơn phù hợp và vẫn mở được chỉ dẫn M1-03',
        (tester) async {
      useMobilePortrait(tester);
      await tester.pumpWidget(
        MaterialApp(
          home: M102GoogleReviewScreen(
            surveyData: makeSurvey(),
            rateResult: RateResultModel(
              responseId: 'resp-auto-4',
              sessionId: 'auto-sess-349',
              starRating: 4,
              sentimentGroup: 'POSITIVE',
              targetScreen: 'M1-02',
              allowUrgentCall: false,
              message: 'Cảm ơn bạn đã đánh giá 4 sao!',
              hotline: '0909111222',
              reviewDirectUrl:
                  'https://search.google.com/local/writereview?placeid=ChIJAutoTestPlace',
              suggestedKeywords: const ['Không gian sạch sẽ'],
            ),
            apiService: SurveyApiService(
              client: MockClient((_) async => http.Response('{}', 200)),
            ),
          ),
        ),
      );

      expect(find.text('Cảm ơn bạn đã đánh giá 4 sao!'), findsOneWidget);
      await tester.tap(find.byKey(const Key('google-review-guide-button')));
      await tester.pumpAndSettle();
      expect(
        find.text('Chỉ dẫn nhanh thao tác đánh giá trên Google Maps'),
        findsOneWidget,
      );
    });

    testWidgets('AUTO-349-03: Hồi quy M1-02 có kèm thẻ quà tri ân (E6.2) và nút M2-03 vẫn hoạt động cùng M1-03',
        (tester) async {
      useMobilePortrait(tester);
      await tester.pumpWidget(
        MaterialApp(
          home: M102GoogleReviewScreen(
            surveyData: makeSurvey(),
            rateResult: RateResultModel(
              responseId: 'resp-auto-reward',
              sessionId: 'auto-sess-349',
              starRating: 5,
              sentimentGroup: 'POSITIVE',
              targetScreen: 'M1-02',
              allowUrgentCall: false,
              message: 'Cảm ơn bạn!',
              hotline: '0909111222',
              reviewDirectUrl:
                  'https://search.google.com/local/writereview?placeid=ChIJAutoTestPlace',
              rewardAward: const RewardOffer(
                rewardId: 'rew-1',
                name: 'Trà đào miễn phí',
                type: 'DISCOUNT_PERCENT',
                value: 15,
                voucherCode: 'AUTOVOUCH1',
              ),
            ),
            apiService: SurveyApiService(
              client: MockClient((_) async => http.Response('{}', 200)),
            ),
          ),
        ),
      );

      expect(find.byKey(const Key('google-review-guide-button')), findsOneWidget);
      expect(find.textContaining('Trà đào miễn phí'), findsOneWidget);
      expect(find.textContaining('Giới thiệu bạn bè'), findsOneWidget);

      await tester.tap(find.byKey(const Key('google-review-guide-button')));
      await tester.pumpAndSettle();
      expect(
        find.text('Chỉ dẫn nhanh thao tác đánh giá trên Google Maps'),
        findsOneWidget,
      );
    });
  });
}
