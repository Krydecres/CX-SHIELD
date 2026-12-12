import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:cx_shield_frontend/core/services/voice_recognition_service.dart';
import 'package:cx_shield_frontend/screens/m1_04_feedback_screen.dart';

void main() {
  group('VoiceRecognitionService & M104FeedbackScreen (SCRUM-569)', () {
    test('VoiceRecognitionService initializes with isListening = false', () {
      final service = VoiceRecognitionService();
      expect(service.isListening, isFalse);
    });

    testWidgets('M104FeedbackScreen renders mic button', (tester) async {
      await tester.pumpWidget(
        const MaterialApp(
          home: M104FeedbackScreen(
            sessionId: 'test-session',
            businessName: 'Test Bistro',
            branchName: 'Chi nhánh 1',
            stars: 2,
          ),
        ),
      );
      expect(find.byIcon(Icons.mic_none_rounded), findsOneWidget);
    });
  });
}
