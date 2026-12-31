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
  bool startReturnValue = true;
  bool throwPlatformException = false;
  String? errorToEmit;
  int startCalls = 0;
  int stopCalls = 0;
  VoiceResultCallback? capturedOnResult;
  VoiceErrorCallback? capturedOnError;
  VoiceEndCallback? capturedOnEnd;

  @override
  Future<bool> startListening({
    required VoiceResultCallback onResult,
    required VoiceErrorCallback onError,
    required VoiceEndCallback onEnd,
  }) async {
    startCalls++;
    capturedOnResult = onResult;
    capturedOnError = onError;
    capturedOnEnd = onEnd;
    if (throwPlatformException) {
      throw PlatformException(code: 'MIC_DENIED', message: 'Chưa cấp quyền micro.');
    }
    if (errorToEmit != null) {
      onError(errorToEmit!);
      return false;
    }
    return startReturnValue;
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

/// SCRUM-320: [E20.1] Kiểm thử mã nguồn nút ghi âm góp ý (Frontend).
/// Story cha: SCRUM-169 | Task code: SCRUM-262.
void main() {
  const surveyData = SurveyInitModel(
    sessionId: 'session-e20-1',
    qrCode: 'MC-B04',
    businessName: 'Maison Coffee',
    branchName: 'Chi nhánh Q1',
    branchAddress: '123 Đồng Khởi',
    tableOrAreaCode: 'Bàn 04',
    logoUrl: null,
    primaryColor: '#1E3A8A',
    hotline: '02838221122',
  );

  const rateResult = RateResultModel(
    responseId: 'resp-e20-1',
    sessionId: 'session-e20-1',
    starRating: 2,
    sentimentGroup: 'NEGATIVE',
    targetScreen: 'M1-04',
    allowUrgentCall: false,
    message: 'Xin lỗi về trải nghiệm của bạn',
    hotline: '02838221122',
  );

  Future<void> pumpFeedbackScreen(WidgetTester tester, _FakeVoiceService voice) async {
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

  testWidgets('TC-02: Bật ghi âm hiện snackbar hướng dẫn và điền văn bản giọng nói vào ô góp ý', (tester) async {
    final voice = _FakeVoiceService();
    await pumpFeedbackScreen(tester, voice);

    await tester.tap(find.byIcon(Icons.mic_none_rounded));
    await tester.pump(const Duration(milliseconds: 200));

    expect(voice.startCalls, 1);
    expect(find.text('Đang chuyển giọng nói thành chữ. Hãy nói vào micro.'), findsOneWidget);

    voice.capturedOnResult?.call('Phục vụ hơi chậm nhưng đồ uống ổn');
    await tester.pump(const Duration(milliseconds: 200));

    expect(find.text('Phục vụ hơi chậm nhưng đồ uống ổn'), findsOneWidget);
  });

  testWidgets('TC-03: Giữ nguyên nội dung khách đã nhập tay trước đó khi nói bổ sung (đã fix SCRUM-553)', (tester) async {
    final voice = _FakeVoiceService();
    await pumpFeedbackScreen(tester, voice);

    final commentField = find.byType(TextFormField).first;
    await tester.enterText(commentField, 'Cà phê ngon nhưng');
    await tester.pumpAndSettle();

    await tester.tap(find.byIcon(Icons.mic_none_rounded));
    await tester.pump(const Duration(milliseconds: 200));
    voice.capturedOnResult?.call('chờ hơi lâu');
    await tester.pump(const Duration(milliseconds: 200));

    final ctrl = tester.widget<TextFormField>(commentField).controller!;
    expect(ctrl.text, contains('Cà phê ngon nhưng'));
    expect(ctrl.text, contains('chờ hơi lâu'));
  });

  testWidgets('TC-04: Dừng ghi âm thủ công và tự động gọi stopListening khi dispose màn hình', (tester) async {
    final voice = _FakeVoiceService();
    await pumpFeedbackScreen(tester, voice);

    await tester.tap(find.byIcon(Icons.mic_none_rounded));
    await tester.pump(const Duration(milliseconds: 200));

    // Bấm lại nút micro để dừng STT
    await tester.tap(find.byIcon(Icons.mic_rounded).first);
    await tester.pump(const Duration(milliseconds: 300));

    expect(voice.stopCalls, greaterThanOrEqualTo(1));
    expect(find.byIcon(Icons.mic_none_rounded), findsOneWidget);

    // Unmount widget -> dispose phải gọi stopListening()
    final stopsBeforeDispose = voice.stopCalls;
    await tester.pumpWidget(const MaterialApp(home: SizedBox.shrink()));
    await tester.pumpAndSettle();
    expect(voice.stopCalls, greaterThan(stopsBeforeDispose));
  });

  testWidgets('TC-05: Xử lý an toàn PlatformException khi bị từ chối quyền micro', (tester) async {
    final voice = _FakeVoiceService()..throwPlatformException = true;
    await pumpFeedbackScreen(tester, voice);

    await tester.tap(find.byIcon(Icons.mic_none_rounded));
    await tester.pumpAndSettle();

    expect(find.text('Chưa cấp quyền micro.'), findsOneWidget);
    expect(find.byIcon(Icons.mic_none_rounded), findsOneWidget);
  });

  test('TC-06: VoiceRecognitionService.stopListening() an toàn khi chưa khởi động', () async {
    final service = VoiceRecognitionService();
    await service.stopListening();
    expect(service.isListening, isFalse);
  });
}
