import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:cx_shield/app/router.dart';
import 'package:cx_shield/core/models/rate_result_model.dart';
import 'package:cx_shield/core/models/referral_model.dart';
import 'package:cx_shield/core/models/survey_init_model.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/services/survey_api_service.dart';
import 'package:cx_shield/screens/m1_01_rating_screen.dart';
import 'package:cx_shield/screens/m1_02_google_review_screen.dart';
import 'package:cx_shield/screens/m1_06_thank_you_screen.dart';
import 'package:cx_shield/screens/m2_03_referral_screen.dart';

class FakeReferralSurveyApiService extends SurveyApiService {
  final Future<ReferralModel> Function(String sessionId) onGetReferral;

  FakeReferralSurveyApiService({required this.onGetReferral});

  @override
  Future<ReferralModel> getOrCreateReferral({required String sessionId}) {
    return onGetReferral(sessionId);
  }
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const sampleSurvey = SurveyInitModel(
    sessionId: '11111111-1111-1111-1111-111111111111',
    businessName: 'Cà Phê Demo',
    branchName: 'Chi nhánh Q1',
    tableOrAreaCode: 'B04',
    primaryColor: '#1E3A8A',
    qrCode: 'MC-B04',
  );

  const sampleRateResult = RateResultModel(
    sessionId: '11111111-1111-1111-1111-111111111111',
    responseId: '22222222-2222-2222-2222-222222222222',
    starRating: 5,
    sentimentGroup: 'SATISFIED',
    targetScreen: 'M1-02',
    allowUrgentCall: false,
    message: 'Cảm ơn bạn!',
    hotline: '0909000111',
    reviewDirectUrl: 'https://g.page/r/demo/review',
  );

  testWidgets('M203ReferralScreen shows loading then referral link and copies to clipboard', (tester) async {
    final completer = Completer<ReferralModel>();
    final api = FakeReferralSurveyApiService(onGetReferral: (_) => completer.future);

    String? copiedText;
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      SystemChannels.platform,
      (call) async {
        if (call.method == 'Clipboard.setData') {
          copiedText = (call.arguments as Map)['text'] as String?;
        }
        return null;
      },
    );
    addTearDown(() => tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(SystemChannels.platform, null));

    await tester.pumpWidget(
      MaterialApp(
        home: M203ReferralScreen(
          sessionId: sampleSurvey.sessionId,
          businessName: sampleSurvey.businessName,
          apiService: api,
        ),
      ),
    );

    expect(find.byType(CircularProgressIndicator), findsOneWidget);
    expect(find.text('Đang tạo link giới thiệu...'), findsOneWidget);

    completer.complete(const ReferralModel(
      referralCode: 'ABC123XYZ9',
      referralUrl: 'https://cxshield.app/s/MC-B04?ref=ABC123XYZ9',
    ));
    await tester.pumpAndSettle();

    expect(find.text('https://cxshield.app/s/MC-B04?ref=ABC123XYZ9'), findsOneWidget);
    expect(find.text('Sao chép link'), findsOneWidget);

    await tester.tap(find.text('Sao chép link'));
    await tester.pumpAndSettle();

    expect(copiedText, 'https://cxshield.app/s/MC-B04?ref=ABC123XYZ9');
    expect(find.text('Đã sao chép link'), findsOneWidget);
    expect(find.text('Đã sao chép link giới thiệu!'), findsOneWidget);
  });

  testWidgets('M203ReferralScreen shows error state and retries successfully', (tester) async {
    int attempts = 0;
    final api = FakeReferralSurveyApiService(onGetReferral: (_) async {
      attempts++;
      if (attempts == 1) {
        throw Exception('Lỗi kết nối máy chủ');
      }
      return const ReferralModel(
        referralCode: 'RETRY99999',
        referralUrl: 'https://cxshield.app/s/MC-B04?ref=RETRY99999',
      );
    });

    await tester.pumpWidget(
      MaterialApp(
        home: M203ReferralScreen(
          sessionId: sampleSurvey.sessionId,
          businessName: sampleSurvey.businessName,
          apiService: api,
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Lỗi kết nối máy chủ'), findsOneWidget);
    expect(find.text('Thử lại'), findsOneWidget);

    await tester.tap(find.text('Thử lại'));
    await tester.pumpAndSettle();

    expect(find.text('https://cxshield.app/s/MC-B04?ref=RETRY99999'), findsOneWidget);
  });

  testWidgets('Router preserves ref query parameter when opening /s/:code?ref=...', (tester) async {
    final uri = Uri.parse('/s/MC-B04?ref=REF12345');
    expect(sessionRedirect(SessionStatus.signedOut, false, uri), isNull);

    await tester.pumpWidget(
      MaterialApp(
        home: M101RatingScreen(
          qrCode: uri.pathSegments.last,
          refCode: uri.queryParameters['ref'],
        ),
      ),
    );

    final ratingScreen = tester.widget<M101RatingScreen>(find.byType(M101RatingScreen));
    expect(ratingScreen.qrCode, 'MC-B04');
    expect(ratingScreen.refCode, 'REF12345');
  });

  testWidgets('Both 4-5 star (M102) and 1-3 star (M106) branches navigate to M203ReferralScreen', (tester) async {
    await tester.pumpWidget(
      const MaterialApp(
        key: ValueKey('m102_branch'),
        home: M102GoogleReviewScreen(
          surveyData: sampleSurvey,
          rateResult: sampleRateResult,
        ),
      ),
    );

    await tester.ensureVisible(find.text('Giới thiệu bạn bè (M2-03)'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Giới thiệu bạn bè (M2-03)'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));
    expect(find.byType(M203ReferralScreen), findsOneWidget);

    await tester.pumpWidget(
      const MaterialApp(
        key: ValueKey('m106_branch'),
        home: M106ThankYouScreen(
          surveyData: sampleSurvey,
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.ensureVisible(find.text('Giới thiệu bạn bè (M2-03)'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Giới thiệu bạn bè (M2-03)'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));
    expect(find.byType(M203ReferralScreen), findsOneWidget);
  });
}
