import 'package:cx_shield/core/models/rate_result_model.dart';
import 'package:cx_shield/core/models/reward_offer_model.dart';
import 'package:cx_shield/core/models/survey_init_model.dart';
import 'package:cx_shield/screens/m1_04_feedback_screen.dart';
import 'package:cx_shield/screens/m1_06_thank_you_screen.dart';
import 'package:cx_shield/screens/m2_02_voucher_screen.dart';

import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:cx_shield/core/services/survey_api_service.dart';

void main() {
  const surveyData = SurveyInitModel(
    sessionId: 'test-session-123',
    qrCode: 'MC-B04',
    businessName: 'Maison Coffee & Bistro',
    branchName: 'Chi nhánh Quận 1 - Đồng Khởi',
    branchAddress: '123 Đồng Khởi, Q1',
    tableOrAreaCode: 'Bàn 04',
    primaryColor: '#2C1810',
    hotline: '02838221122',
  );

  const rateResult2Stars = RateResultModel(
    responseId: 'test-response-123',
    sessionId: 'test-session-123',
    starRating: 2,
    sentimentGroup: 'NEGATIVE',
    targetScreen: 'M1-04',
    allowUrgentCall: false,
    message: 'Rất tiếc vì bạn chưa hài lòng',
    hotline: '02838221122',
  );

  testWidgets(
    'E1.3: M1-04 hiển thị đầy đủ form góp ý, chủ đề, SĐT, checkbox consent và link Google',
    (tester) async {
      tester.view.physicalSize = const Size(800, 1600);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final mockApi = SurveyApiService(
        client: MockClient((request) async {
          if (request.url.path.endsWith('/api/v1/feedbacks/topics')) {
            // Chủ đề phải lấy theo đúng cơ sở của phiên khảo sát, không dùng danh sách gắn cứng.
            expect(request.url.queryParameters['sessionId'], 'test-session-123');
            return http.Response.bytes(
              utf8.encode(jsonEncode({
                'success': true,
                'data': [
                  {'id': 't-1', 'name': 'Món ăn / Đồ uống'},
                  {'id': 't-2', 'name': 'Thái độ phục vụ'},
                  {'id': 't-3', 'name': 'Thời gian chờ đợi'},
                  {'id': 't-4', 'name': 'Không gian & Vệ sinh'},
                  {'id': 't-5', 'name': 'Giá cả & Hóa đơn'},
                ],
              })),
              200,
            );
          }
          return http.Response.bytes(
            utf8.encode(
              jsonEncode({
                'success': true,
                'data': {
                  'feedbackId': 'fb-1',
                  'responseId': 'resp-002',
                  'status': 'NEW',
                  'targetScreen': 'M1-06',
                  'message':
                      'Góp ý của bạn đã được gửi trực tiếp tới Ban Quản lý.',
                  'submittedAt': '2026-12-01T00:00:00Z',
                },
              }),
            ),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: M104FeedbackScreen(
            surveyData: surveyData,
            rateResult: rateResult2Stars,
            apiService: mockApi,
          ),
        ),
      );

      await tester.pumpAndSettle();

      expect(find.text('M1-04: Góp ý riêng cho cơ sở'), findsOneWidget);
      expect(find.textContaining('Bạn đã đánh giá 2 sao'), findsOneWidget);
      expect(find.text('Món ăn / Đồ uống'), findsOneWidget);
      expect(find.text('Thái độ phục vụ'), findsOneWidget);
      expect(
        find.textContaining('Tôi đồng ý cho cơ sở liên hệ'),
        findsOneWidget,
      );
      expect(find.text('Gửi Góp Ý Riêng Tới Quản Lý'), findsOneWidget);
      expect(find.text('Đăng đánh giá công khai lên Google'), findsOneWidget);
    },
  );

  testWidgets(
    'E1.4: Lối đi đánh giá công khai không bắt điền form trước và luôn sẵn sàng bấm',
    (tester) async {
      tester.view.physicalSize = const Size(800, 1600);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final mockApi = SurveyApiService(
        client: MockClient((request) async {
          if (request.url.path.endsWith('/api/v1/feedbacks/topics')) {
            return http.Response(
              jsonEncode({'success': true, 'data': []}),
              200,
            );
          }
          // Lối đi công khai trả link Google Maps riêng, không phải payload của form góp ý.
          if (request.url.path.endsWith('/api/v1/surveys/public-review')) {
            return http.Response.bytes(
              utf8.encode(
                jsonEncode({
                  'success': true,
                  'data': {'reviewDirectUrl': 'https://maps.google.com/?cid=public'},
                }),
              ),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          return http.Response.bytes(
            utf8.encode(
              jsonEncode({
                'success': true,
                'data': {
                  'feedbackId': 'fb-1',
                  'responseId': 'resp-002',
                  'status': 'NEW',
                  'targetScreen': 'M1-06',
                  'message':
                      'Góp ý của bạn đã được gửi trực tiếp tới Ban Quản lý.',
                  'submittedAt': '2026-12-01T00:00:00Z',
                },
              }),
            ),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: M104FeedbackScreen(
            surveyData: surveyData,
            rateResult: rateResult2Stars,
            apiService: mockApi,
          ),
        ),
      );

      // Không cần điền bất kỳ thông tin nào trong form
      final publicReviewLink = find.text('Đăng đánh giá công khai lên Google');
      expect(publicReviewLink, findsOneWidget);

      await tester.ensureVisible(publicReviewLink);
      await tester.tap(publicReviewLink);
      await tester.pumpAndSettle();

      // Xác nhận hiển thị thông báo chuyển tiếp Google Maps của cơ sở
      expect(
        find.textContaining(
          'Đang mở trang đánh giá chính thức của Maison Coffee & Bistro',
        ),
        findsOneWidget,
      );

      // E1.4: Xác nhận có nhãn bảo vệ reCAPTCHA ẩn tuân thủ Google Review Gating
      expect(find.textContaining('Bảo vệ bởi reCAPTCHA ẩn'), findsOneWidget);
    },
  );

  testWidgets(
    'E1.3: Kiểm tra dữ liệu - Bắt buộc nhập nội dung góp ý khi bấm Gửi góp ý riêng',
    (tester) async {
      tester.view.physicalSize = const Size(800, 1600);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final mockApi = SurveyApiService(
        client: MockClient((request) async {
          if (request.url.path.endsWith('/api/v1/feedbacks/topics')) {
            return http.Response(
              jsonEncode({'success': true, 'data': []}),
              200,
            );
          }
          return http.Response.bytes(
            utf8.encode(
              jsonEncode({
                'success': true,
                'data': {
                  'feedbackId': 'fb-1',
                  'responseId': 'resp-002',
                  'status': 'NEW',
                  'targetScreen': 'M1-06',
                  'message':
                      'Góp ý của bạn đã được gửi trực tiếp tới Ban Quản lý.',
                  'submittedAt': '2026-12-01T00:00:00Z',
                },
              }),
            ),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: M104FeedbackScreen(
            surveyData: surveyData,
            rateResult: rateResult2Stars,
            apiService: mockApi,
          ),
        ),
      );

      // Bấm nút gửi ngay mà chưa nhập nội dung
      final submitButton = find.text('Gửi Góp Ý Riêng Tới Quản Lý');
      await tester.ensureVisible(submitButton);
      await tester.tap(submitButton);
      await tester.pumpAndSettle();

      expect(
        find.text('Vui lòng nhập nội dung góp ý để cơ sở cải thiện'),
        findsOneWidget,
      );
    },
  );

  testWidgets('E1.3: Kiểm tra dữ liệu - SĐT sai định dạng Việt Nam báo lỗi', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(800, 1600);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    final mockApi = SurveyApiService(
      client: MockClient((request) async {
        if (request.url.path.endsWith('/api/v1/feedbacks/topics')) {
          return http.Response(jsonEncode({'success': true, 'data': []}), 200);
        }
        return http.Response.bytes(
          utf8.encode(
            jsonEncode({
              'success': true,
              'data': {
                'feedbackId': 'fb-1',
                'responseId': 'resp-002',
                'status': 'NEW',
                'targetScreen': 'M1-06',
                'message':
                    'Góp ý của bạn đã được gửi trực tiếp tới Ban Quản lý.',
                'submittedAt': '2026-12-01T00:00:00Z',
              },
            }),
          ),
          200,
          headers: {'content-type': 'application/json; charset=utf-8'},
        );
      }),
    );

    await tester.pumpWidget(
      MaterialApp(
        home: M104FeedbackScreen(
          surveyData: surveyData,
          rateResult: rateResult2Stars,
          apiService: mockApi,
        ),
      ),
    );

    // Nhập nội dung hợp lệ
    final textFields = find.byType(TextFormField);
    await tester.enterText(textFields.at(0), 'Món ăn lên hơi chậm.');

    // Nhập SĐT sai định dạng
    await tester.enterText(textFields.at(1), '012345');

    final submitButton = find.text('Gửi Góp Ý Riêng Tới Quản Lý');
    await tester.ensureVisible(submitButton);
    await tester.tap(submitButton);
    await tester.pumpAndSettle();

    expect(
      find.text('Số điện thoại không đúng định dạng VN (ví dụ: 0901234567)'),
      findsOneWidget,
    );
  });

  testWidgets('E1.3: Gửi góp ý thành công -> chuyển sang màn cảm ơn M1-06', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(800, 1600);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    const awardedRateResult = RateResultModel(
      responseId: 'test-response-123',
      sessionId: 'test-session-123',
      starRating: 2,
      sentimentGroup: 'NEGATIVE',
      targetScreen: 'M1-04',
      allowUrgentCall: false,
      message: 'Rất tiếc vì bạn chưa hài lòng',
      hotline: '02838221122',
      rewardAward: RewardOffer(
        rewardId: 'test-reward-123',
        name: 'Voucher cảm ơn',
        type: 'DISCOUNT_PERCENT',
        value: 20,
        voucherCode: 'TEST20CODE',
      ),
    );

    final mockApi = SurveyApiService(
      client: MockClient((request) async {
        if (request.url.path.endsWith('/api/v1/feedbacks/topics')) {
          return http.Response(jsonEncode({'success': true, 'data': []}), 200);
        }
        return http.Response.bytes(
          utf8.encode(
            jsonEncode({
              'success': true,
              'data': {
                'feedbackId': 'fb-1',
                'responseId': 'resp-002',
                'status': 'NEW',
                'targetScreen': 'M1-06',
                'message':
                    'Góp ý của bạn đã được gửi trực tiếp tới Ban Quản lý.',
                'submittedAt': '2026-12-01T00:00:00Z',
              },
            }),
          ),
          200,
          headers: {'content-type': 'application/json; charset=utf-8'},
        );
      }),
    );

    await tester.pumpWidget(
      MaterialApp(
        home: M104FeedbackScreen(
          surveyData: surveyData,
          rateResult: awardedRateResult,
          apiService: mockApi,
        ),
      ),
    );

    final textFields = find.byType(TextFormField);
    await tester.enterText(
      textFields.at(0),
      'Nhân viên phục vụ nước uống hơi lâu, cần khắc phục.',
    );
    await tester.enterText(textFields.at(1), '0901234567');

    final submitButton = find.text('Gửi Góp Ý Riêng Tới Quản Lý');
    await tester.ensureVisible(submitButton);
    await tester.tap(submitButton);
    await tester.pumpAndSettle();

    // Xác nhận đã chuyển sang màn hình cảm ơn M1-06
    expect(find.byType(M106ThankYouScreen), findsOneWidget);
    expect(find.text('Cảm ơn bạn đã góp ý!'), findsOneWidget);
    expect(find.text('Quà tri ân đã được cấp'), findsOneWidget);
    expect(find.text('Mã quà: TEST20CODE'), findsOneWidget);

    final openVoucher = find.text('Mở voucher (M2-02)');
    await tester.ensureVisible(openVoucher);
    await tester.tap(openVoucher);
    await tester.pumpAndSettle();

    expect(find.byType(M202VoucherScreen), findsOneWidget);
    expect(find.text('TEST20CODE'), findsOneWidget);
  });

  testWidgets(
    'E19.3: Backend từ chối CAPTCHA (400) -> không chuyển M1-06, giữ nội dung và cho phép gửi lại',
    (tester) async {
      tester.view.physicalSize = const Size(800, 1600);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final mockApi = SurveyApiService(
        client: MockClient((request) async {
          if (request.url.path.endsWith('/api/v1/feedbacks/topics')) {
            return http.Response(
              jsonEncode({'success': true, 'data': []}),
              200,
            );
          }
          return http.Response.bytes(
            utf8.encode(
              jsonEncode({
                'success': false,
                'message': 'Xác minh reCAPTCHA không hợp lệ',
              }),
            ),
            400,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: M104FeedbackScreen(
            surveyData: surveyData,
            rateResult: rateResult2Stars,
            apiService: mockApi,
          ),
        ),
      );

      final textFields = find.byType(TextFormField);
      const comment = 'Đồ ăn ra hơi chậm so với bình thường.';
      await tester.enterText(textFields.at(0), comment);

      final submitButton = find.text('Gửi Góp Ý Riêng Tới Quản Lý');
      await tester.ensureVisible(submitButton);
      await tester.tap(submitButton);
      await tester.pumpAndSettle();

      expect(find.byType(M106ThankYouScreen), findsNothing);
      expect(find.text('Xác minh reCAPTCHA không hợp lệ'), findsOneWidget);
      expect(find.text(comment), findsOneWidget);
      expect(submitButton, findsOneWidget);
    },
  );

  testWidgets(
    'E19.3: API timeout / mất kết nối -> không giả lập thành công, hiển thị lỗi',
    (tester) async {
      tester.view.physicalSize = const Size(800, 1600);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final mockApi = SurveyApiService(
        client: MockClient((request) async {
          if (request.url.path.endsWith('/api/v1/feedbacks/topics')) {
            return http.Response(
              jsonEncode({'success': true, 'data': []}),
              200,
            );
          }
          throw TimeoutException('Request timeout');
        }),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: M104FeedbackScreen(
            surveyData: surveyData,
            rateResult: rateResult2Stars,
            apiService: mockApi,
          ),
        ),
      );

      final textFields = find.byType(TextFormField);
      await tester.enterText(
        textFields.at(0),
        'Cần cải thiện vệ sinh khu vực bàn.',
      );

      final submitButton = find.text('Gửi Góp Ý Riêng Tới Quản Lý');
      await tester.ensureVisible(submitButton);
      await tester.tap(submitButton);
      await tester.pumpAndSettle();

      expect(find.byType(M106ThankYouScreen), findsNothing);
      expect(find.byType(SnackBar), findsOneWidget);
    },
  );
}
