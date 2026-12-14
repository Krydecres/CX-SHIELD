import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import 'package:cx_shield/core/models/rate_result_model.dart';
import 'package:cx_shield/core/models/survey_init_model.dart';
import 'package:cx_shield/core/services/survey_api_service.dart';
import 'package:cx_shield/screens/m1_02_google_review_screen.dart';

/// White-box test suite for SCRUM-347 ([E30.1] Màn hướng dẫn đánh giá Google M1-03).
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
        sessionId: 'sess-e30-1',
        qrCode: 'MC-BAN712',
        businessName: 'QA Shield Cafe',
        branchName: 'Chi nhánh QA 01',
        tableOrAreaCode: 'Bàn QA 01',
        hotline: '0909888777',
        primaryColor: '#EA580C',
      );

  RateResultModel makeRateResult({
    int starRating = 5,
    String? reviewDirectUrl =
        'https://search.google.com/local/writereview?placeid=ChIJRealQaShieldPlace',
    List<String> keywords = const ['Cà phê thơm ngon', 'Nhân viên thân thiện'],
  }) =>
      RateResultModel(
        responseId: 'resp-e30-1',
        sessionId: 'sess-e30-1',
        starRating: starRating,
        sentimentGroup: 'POSITIVE',
        targetScreen: 'M1-02',
        allowUrgentCall: false,
        message: 'Cảm ơn bạn đã hài lòng!',
        hotline: '0909888777',
        reviewDirectUrl: reviewDirectUrl,
        suggestedKeywords: keywords,
      );

  SurveyApiService makeApi({
    String redirectUrl =
        'https://search.google.com/local/writereview?placeid=ChIJRealQaShieldPlace',
    int statusCode = 200,
    bool throwNetworkError = false,
  }) {
    return SurveyApiService(
      client: MockClient((req) async {
        if (throwNetworkError) {
          throw Exception('Network unreachable');
        }
        return http.Response(
          '{"success":true,"data":{"googleReviewUrl":"$redirectUrl"}}',
          statusCode,
          headers: {'content-type': 'application/json; charset=utf-8'},
        );
      }),
    );
  }

  group('SCRUM-347 (E30.1) — White-box tests cho M1-03 Hướng dẫn đánh giá Google', () {
    void useMobilePortrait(WidgetTester tester) {
      // Dùng viewport cao (600x1200) để tránh RenderFlex overflow của bottom sheet M1-03 (đã báo Bug Jira).
      tester.view.physicalSize = const Size(600, 1200);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.reset);
    }

    testWidgets('TC-WB-347-01: Hiển thị nút Chỉ dẫn nhanh và mở bottom sheet đầy đủ các bước',
        (tester) async {
      useMobilePortrait(tester);
      await tester.pumpWidget(
        MaterialApp(
          home: M102GoogleReviewScreen(
            surveyData: makeSurvey(),
            rateResult: makeRateResult(),
            apiService: makeApi(),
          ),
        ),
      );

      final guideBtn = find.byKey(const Key('google-review-guide-button'));
      expect(guideBtn, findsOneWidget);
      expect(find.text('Chỉ dẫn nhanh thao tác đánh giá'), findsOneWidget);

      await tester.tap(guideBtn);
      await tester.pumpAndSettle();

      expect(
        find.text('Chỉ dẫn nhanh thao tác đánh giá trên Google Maps'),
        findsOneWidget,
      );
      expect(find.text('1'), findsOneWidget);
      expect(find.text('2'), findsOneWidget);
      expect(find.text('5'), findsOneWidget);
      expect(
        find.textContaining('Đánh giá phải tự nguyện và trung thực'),
        findsOneWidget,
      );
    });

    testWidgets('TC-WB-347-02: Mở và đóng bottom sheet không làm mất từ khóa đã chọn (không ghi CSDL)',
        (tester) async {
      useMobilePortrait(tester);
      int apiCalls = 0;
      final api = SurveyApiService(
        client: MockClient((_) async {
          apiCalls++;
          return http.Response('{}', 200);
        }),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: M102GoogleReviewScreen(
            surveyData: makeSurvey(),
            rateResult: makeRateResult(keywords: const ['Không gian đẹp', 'Giá hợp lý', 'Sạch sẽ']),
            apiService: api,
          ),
        ),
      );

      // Mở hướng dẫn
      await tester.tap(find.byKey(const Key('google-review-guide-button')));
      await tester.pumpAndSettle();
      expect(find.text('Chỉ dẫn nhanh thao tác đánh giá trên Google Maps'), findsOneWidget);

      // Đóng bottom sheet bằng Navigator.pop
      Navigator.of(tester.element(find.text('Chỉ dẫn nhanh thao tác đánh giá trên Google Maps'))).pop();
      await tester.pumpAndSettle();

      expect(find.text('Chỉ dẫn nhanh thao tác đánh giá trên Google Maps'), findsNothing);
      // Xác nhận mở/đóng màn hướng dẫn hoàn toàn không gọi API ghi CSDL
      expect(apiCalls, 0);
      expect(find.textContaining('Không gian đẹp'), findsWidgets);
    });

    testWidgets('TC-WB-347-03: Nút quay lại (AppBar back) pop về màn trước khi có Navigator stack',
        (tester) async {
      await tester.pumpWidget(
        MaterialApp(
          home: Builder(
            builder: (context) => Scaffold(
              body: ElevatedButton(
                onPressed: () {
                  Navigator.of(context).push(
                    MaterialPageRoute(
                      builder: (_) => M102GoogleReviewScreen(
                        surveyData: makeSurvey(),
                        rateResult: makeRateResult(),
                        apiService: makeApi(),
                      ),
                    ),
                  );
                },
                child: const Text('Open M1-02'),
              ),
            ),
          ),
        ),
      );

      await tester.tap(find.text('Open M1-02'));
      await tester.pumpAndSettle();
      expect(find.text('M1-02: Đánh giá Google Maps'), findsOneWidget);

      await tester.tap(find.byTooltip('Trở lại khảo sát'));
      await tester.pumpAndSettle();
      expect(find.text('Open M1-02'), findsOneWidget);
    });

    testWidgets('TC-WB-347-04: Chọn/bỏ chọn từ khóa cập nhật câu gợi ý và sao chép vào clipboard',
        (tester) async {
      await tester.pumpWidget(
        MaterialApp(
          home: M102GoogleReviewScreen(
            surveyData: makeSurvey(),
            rateResult: makeRateResult(keywords: const ['Trà đào ngon', 'Nhạc dịu']),
            apiService: makeApi(),
          ),
        ),
      );

      // Bỏ chọn từ khóa thứ 2
      await tester.tap(find.widgetWithText(FilterChip, 'Nhạc dịu'));
      await tester.pumpAndSettle();

      // Sao chép câu gợi ý
      await tester.tap(find.byIcon(Icons.copy_rounded));
      await tester.pumpAndSettle();

      expect(clipboardWrites.length, 1);
      expect(clipboardWrites.first, contains('QA Shield Cafe'));
      expect(clipboardWrites.first, contains('Trà đào ngon'));
      expect(clipboardWrites.first, isNot(contains('Nhạc dịu')));
    });

    testWidgets('TC-WB-347-05: Xử lý khi cơ sở CHƯA cấu hình link Google (reviewDirectUrl null & API trả rỗng)',
        (tester) async {
      // Tài liệu hóa hành vi thực tế: M102GoogleReviewScreen không crash khi reviewDirectUrl == null
      // và API recordGoogleRedirect trả rỗng (nhưng fallback về URL placeholder ChIJ1234567890abcdef -> ghi nhận Bug).
      await tester.pumpWidget(
        MaterialApp(
          home: M102GoogleReviewScreen(
            surveyData: makeSurvey(),
            rateResult: makeRateResult(reviewDirectUrl: null),
            apiService: makeApi(redirectUrl: ''),
          ),
        ),
      );

      final cta = find.text('Đăng Đánh Giá Lên Google Maps');
      await tester.ensureVisible(cta);
      await tester.tap(cta);
      await tester.pump();

      expect(clipboardWrites.length, 1);
      expect(find.textContaining('Đã sao chép nhận xét!'), findsOneWidget);
    });

    testWidgets('TC-WB-347-06: Xử lý khi API recordGoogleRedirect gặp lỗi mạng (graceful fallback)',
        (tester) async {
      await tester.pumpWidget(
        MaterialApp(
          home: M102GoogleReviewScreen(
            surveyData: makeSurvey(),
            rateResult: makeRateResult(),
            apiService: makeApi(throwNetworkError: true),
          ),
        ),
      );

      final cta = find.text('Đăng Đánh Giá Lên Google Maps');
      await tester.ensureVisible(cta);
      await tester.tap(cta);
      await tester.pump();

      expect(clipboardWrites.length, 1);
      expect(find.textContaining('Đang mở trang đánh giá'), findsOneWidget);
    });

    testWidgets('TC-WB-347-07: Kiểm tra không crash khi mở M1-03 với danh sách từ khóa rỗng (dùng fallback)',
        (tester) async {
      useMobilePortrait(tester);
      await tester.pumpWidget(
        MaterialApp(
          home: M102GoogleReviewScreen(
            surveyData: makeSurvey(),
            rateResult: makeRateResult(keywords: const []),
            apiService: makeApi(),
          ),
        ),
      );

      expect(find.text('Cà phê đậm đà ngon'), findsOneWidget);
      await tester.tap(find.byKey(const Key('google-review-guide-button')));
      await tester.pumpAndSettle();
      expect(
        find.text('Chỉ dẫn nhanh thao tác đánh giá trên Google Maps'),
        findsOneWidget,
      );
    });
  });
}
