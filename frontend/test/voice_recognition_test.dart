import 'package:cx_shield/core/models/rate_result_model.dart';
import 'package:cx_shield/core/models/survey_init_model.dart';
import 'package:cx_shield/core/services/voice_recognition_service.dart';
import 'package:cx_shield/screens/m1_04_feedback_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('VoiceRecognitionService & M104FeedbackScreen (SCRUM-569)', () {
    test('VoiceRecognitionService initializes with isListening = false', () {
      final service = VoiceRecognitionService();
      expect(service.isListening, isFalse);
      expect(service.hasRecording, isFalse);
      expect(service.lastRecording, isNull);
    });

    testWidgets('M104FeedbackScreen renders mic record button', (tester) async {
      tester.view.physicalSize = const Size(800, 1600);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      await tester.pumpWidget(
        const MaterialApp(
          home: M104FeedbackScreen(
            surveyData: SurveyInitModel(
              sessionId: 'test-session',
              qrCode: 'MC-B04',
              businessName: 'Test Bistro',
              branchName: 'Chi nhánh 1',
              branchAddress: '123 Đồng Khởi',
              tableOrAreaCode: 'Bàn 04',
              primaryColor: '#2C1810',
              hotline: '02838221122',
            ),
            rateResult: RateResultModel(
              responseId: 'test-response',
              sessionId: 'test-session',
              starRating: 2,
              sentimentGroup: 'NEGATIVE',
              targetScreen: 'M1-04',
              allowUrgentCall: false,
              message: 'Rất tiếc vì bạn chưa hài lòng',
              hotline: '02838221122',
            ),
          ),
        ),
      );

      expect(find.byIcon(Icons.mic_rounded), findsOneWidget);
      expect(find.byKey(const Key('voice-record-button')), findsOneWidget);
      // Nút chuyển giọng nói thành chữ nằm riêng trong ô góp ý.
      expect(find.byKey(const Key('voice-stt-button')), findsOneWidget);
      expect(find.byIcon(Icons.mic_none_rounded), findsOneWidget);
    });
  });
}
