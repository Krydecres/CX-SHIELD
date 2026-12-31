import 'package:cx_shield/core/models/rate_result_model.dart';
import 'package:cx_shield/core/models/survey_init_model.dart';
import 'package:cx_shield/core/services/survey_api_service.dart';
import 'package:cx_shield/core/services/voice_recognition_service.dart';
import 'package:cx_shield/core/services/voice_recording.dart';
import 'package:cx_shield/screens/m1_04_feedback_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

class _FakeSurveyApi extends SurveyApiService {
  @override
  Future<List<Map<String, dynamic>>> getFeedbackTopics({String? sessionId}) async => const [
        {'id': 't-1', 'name': 'Món ăn / Đồ uống'},
        {'id': 't-2', 'name': 'Thái độ phục vụ'},
      ];
}

class _FakeVoiceService extends VoiceRecognitionService {
  bool throwPlatformException = false;
  String? errorToEmit;
  int startCalls = 0;
  int stopCalls = 0;
  VoiceResultCallback? onResultCb;

  @override
  Future<bool> startListening({
    required VoiceResultCallback onResult,
    required VoiceErrorCallback onError,
    required VoiceEndCallback onEnd,
  }) async {
    startCalls++;
    onResultCb = onResult;
    if (throwPlatformException) {
      throw PlatformException(code: 'MIC_DENIED', message: 'Không có quyền truy cập micro.');
    }
    if (errorToEmit != null) {
      onError(errorToEmit!);
      return false;
    }
    return true;
  }

  @override
  Future<bool> startTranscription({
    required VoiceResultCallback onResult,
    required VoiceErrorCallback onError,
    required VoiceEndCallback onEnd,
  }) =>
      startListening(onResult: onResult, onError: onError, onEnd: onEnd);

  @override
  Future<void> stopTranscription() async {
    stopCalls++;
  }

  @override
  Future<VoiceRecording?> stopListening() async {
    stopCalls++;
    return null;
  }
}

/// SCRUM-322: [E20.1] Kiểm thử tự động (qa-auto) nút ghi âm góp ý trên M1-04 (Frontend).
/// Story cha: SCRUM-169 | Task code: SCRUM-262.
void main() {
  const surveyData = SurveyInitModel(
    sessionId: 'session-auto-322',
    qrCode: 'MC-B04',
    businessName: 'Maison Coffee QA',
    branchName: 'Chi nhánh Q1',
    branchAddress: '123 Đồng Khởi',
    tableOrAreaCode: 'Bàn 04',
    logoUrl: null,
    primaryColor: '#1E3A8A',
    hotline: '02838221122',
  );

  const rateResult = RateResultModel(
    responseId: 'resp-auto-322',
    sessionId: 'session-auto-322',
    starRating: 2,
    sentimentGroup: 'NEGATIVE',
    targetScreen: 'M1-04',
    allowUrgentCall: false,
    message: 'Xin lỗi về trải nghiệm của bạn',
    hotline: '02838221122',
    publicReviewEnabled: true,
    googleReviewUrl: 'https://maps.google.com/?cid=123',
  );

  Future<void> pumpM104(WidgetTester tester, _FakeVoiceService voice) async {
    tester.view.physicalSize = const Size(1080, 1920);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(
      MaterialApp(
        home: M104FeedbackScreen(
          surveyData: surveyData,
          rateResult: rateResult,
          apiService: _FakeSurveyApi(),
          voiceService: voice,
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets('TC-01: Smoke bấm Micro, nhận văn bản tiếng Việt và hiển thị trạng thái đang ghi âm', (tester) async {
    final voice = _FakeVoiceService();
    await pumpM104(tester, voice);

    await tester.tap(find.byIcon(Icons.mic_none_rounded));
    await tester.pump(const Duration(milliseconds: 200));
    expect(voice.startCalls, 1);

    voice.onResultCb?.call('Bàn hơi dơ và đợi nước lâu');
    await tester.pump(const Duration(milliseconds: 200));
    expect(find.text('Bàn hơi dơ và đợi nước lâu'), findsOneWidget);
  });

  testWidgets('TC-02: Automation bật -> dừng -> bật lại ghi âm nhiều lần ổn định', (tester) async {
    final voice = _FakeVoiceService();
    await pumpM104(tester, voice);

    await tester.tap(find.byIcon(Icons.mic_none_rounded));
    await tester.pump(const Duration(milliseconds: 200));
    await tester.tap(find.byIcon(Icons.mic_rounded).first);
    await tester.pump(const Duration(milliseconds: 200));
    await tester.tap(find.byIcon(Icons.mic_none_rounded));
    await tester.pump(const Duration(milliseconds: 200));

    expect(voice.startCalls, 2);
    expect(voice.stopCalls, greaterThanOrEqualTo(1));
  });

  testWidgets('TC-03: Automation khôi phục UI khi từ chối quyền micro và vẫn cho nhập tay bình thường', (tester) async {
    final voice = _FakeVoiceService()..throwPlatformException = true;
    await pumpM104(tester, voice);

    await tester.tap(find.byIcon(Icons.mic_none_rounded));
    await tester.pump(const Duration(milliseconds: 200));
    expect(find.text('Không có quyền truy cập micro.'), findsOneWidget);
    expect(find.byIcon(Icons.mic_none_rounded), findsOneWidget);

    await tester.enterText(find.byType(TextFormField).first, 'Nhập tay dự phòng thành công');
    await tester.pump();
    expect(find.text('Nhập tay dự phòng thành công'), findsOneWidget);
  });

  testWidgets('TC-04: Automation M1-04 giữ nguyên lối đi đánh giá công khai (chống review gating) khi dùng ghi âm',
      (tester) async {
    final voice = _FakeVoiceService();
    await pumpM104(tester, voice);

    await tester.tap(find.byIcon(Icons.mic_none_rounded));
    await tester.pump(const Duration(milliseconds: 200));
    voice.onResultCb?.call('Góp ý nhanh qua giọng nói');
    await tester.pump(const Duration(milliseconds: 200));
    await tester.tap(find.byIcon(Icons.mic_rounded).first);
    await tester.pump(const Duration(milliseconds: 200));

    expect(find.textContaining('chia sẻ trải nghiệm công khai'), findsOneWidget);
    expect(find.text('Góp ý nhanh qua giọng nói'), findsOneWidget);
  });
}
