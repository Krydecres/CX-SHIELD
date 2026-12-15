import 'package:cx_shield/core/models/feedback_response_model.dart';
import 'package:cx_shield/core/models/survey_init_model.dart';
import 'package:cx_shield/core/services/survey_api_service.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/screens/m1_05_urgent_call_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

class _FakeSurveyApi extends SurveyApiService {
  String? lastResponseId;
  String? lastPhone;
  Exception? errorToThrow;

  @override
  Future<FeedbackResponseModel> requestUrgentCallback({
    required String responseId,
    required String customerPhone,
  }) async {
    if (errorToThrow != null) throw errorToThrow!;
    lastResponseId = responseId;
    lastPhone = customerPhone;
    return FeedbackResponseModel(
      feedbackId: 'fb-1',
      responseId: responseId,
      status: 'NEW',
      targetScreen: 'M1-05',
      message: 'OK',
      submittedAt: '2026-12-15T14:00:00Z',
    );
  }
}

SurveyInitModel _survey({String? hotline = '0909777666'}) => SurveyInitModel(
      sessionId: 'sess-1',
      qrCode: 'MC-BAN846',
      businessName: 'QA Retest Cafe',
      branchName: 'Chi nhanh Quan 1',
      tableOrAreaCode: 'Ban 01',
      primaryColor: '#1E40AF',
      hotline: hotline,
    );

void main() {
  group('SCRUM-328 E26.1 M105UrgentCallScreen Automation', () {
    testWidgets('TC01 hien thi hotline khan cap va goi tel: URI khi bam Goi Truc Tiep', (tester) async {
      Uri? launchedUri;
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: M105UrgentCallScreen(
            surveyData: _survey(hotline: '0909 777 666'),
            responseId: 'resp-1',
            apiService: _FakeSurveyApi(),
            launchPhoneCall: (uri) async {
              launchedUri = uri;
              return true;
            },
          ),
        ),
      );

      expect(find.text('0909 777 666'), findsOneWidget);
      await tester.tap(find.text('Bấm Gọi Trực Tiếp Ngay'));
      await tester.pump();

      expect(launchedUri, Uri(scheme: 'tel', path: '0909777666'));
    });

    testWidgets('TC02 gui yeu cau goi lai voi SDT VN hop le thanh cong', (tester) async {
      final api = _FakeSurveyApi();
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: M105UrgentCallScreen(
            surveyData: _survey(),
            responseId: 'resp-42',
            apiService: api,
          ),
        ),
      );

      await tester.enterText(find.byType(TextFormField), '0909888777');
      await tester.ensureVisible(find.text('Yêu cầu quản lý gọi lại trong 5 phút'));
      await tester.tap(find.text('Yêu cầu quản lý gọi lại trong 5 phút'));
      await tester.pumpAndSettle();

      expect(api.lastResponseId, 'resp-42');
      expect(api.lastPhone, '0909888777');
      expect(find.text('Đã gửi yêu cầu khẩn cấp!'), findsOneWidget);
    });

    testWidgets('TC03 chan SDT sai dinh dang hoac bo trong va hien thong bao loi', (tester) async {
      final api = _FakeSurveyApi();
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: M105UrgentCallScreen(
            surveyData: _survey(),
            responseId: 'resp-42',
            apiService: api,
          ),
        ),
      );

      await tester.enterText(find.byType(TextFormField), '12345');
      await tester.ensureVisible(find.text('Yêu cầu quản lý gọi lại trong 5 phút'));
      await tester.tap(find.text('Yêu cầu quản lý gọi lại trong 5 phút'));
      await tester.pump();

      expect(find.text('Số điện thoại Việt Nam không hợp lệ.'), findsOneWidget);
      expect(api.lastResponseId, isNull);
    });

    testWidgets('TC04 vo hieu nut goi lai khi chua co responseId va an nut goi khi thieu hotline', (tester) async {
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: M105UrgentCallScreen(
            surveyData: _survey(hotline: ''),
            responseId: null,
            apiService: _FakeSurveyApi(),
          ),
        ),
      );

      expect(find.text('Chưa có hotline được cấu hình'), findsOneWidget);
      expect(find.text('Vui lòng hoàn tất đánh giá trước khi gửi yêu cầu gọi lại.'), findsOneWidget);
      final cbBtn = tester.widget<ElevatedButton>(
        find.widgetWithText(ElevatedButton, 'Yêu cầu quản lý gọi lại trong 5 phút'),
      );
      expect(cbBtn.onPressed, isNull);
    });
  });
}
