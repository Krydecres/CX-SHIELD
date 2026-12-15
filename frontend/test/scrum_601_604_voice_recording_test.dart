import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/models/rate_result_model.dart';
import 'package:cx_shield/core/models/survey_init_model.dart';
import 'package:cx_shield/core/services/survey_api_service.dart';
import 'package:cx_shield/core/services/voice_recognition_service.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/core/widgets/voice_audio_player.dart';
import 'package:cx_shield/features/d4_04_complaints/complaint_detail_page.dart';
import 'package:cx_shield/screens/m1_04_feedback_screen.dart';
import 'package:cx_shield/screens/m1_06_thank_you_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeRecorder implements VoiceRecorder {
  bool _recording = false;

  @override
  bool get isRecording => _recording;

  @override
  Future<bool> start() async {
    _recording = true;
    return true;
  }

  @override
  Future<VoiceRecording?> stop() async {
    _recording = false;
    return VoiceRecording(
      bytes: Uint8List.fromList([1, 2, 3]),
      mimeType: 'audio/webm',
      extension: 'webm',
      durationSeconds: 2,
      objectUrl: 'blob:fake-voice',
    );
  }

  @override
  void clear() {}

  @override
  Future<void> dispose() async {}
}

class _UnsupportedTranscriber implements SpeechTranscriber {
  @override
  bool get isSupported => false;

  @override
  bool get isListening => false;

  @override
  Future<bool> start({
    required VoiceResultCallback onResult,
    required VoiceErrorCallback onError,
    required VoiceEndCallback onEnd,
  }) async {
    onError(speechRecognitionUnsupportedMessage);
    return false;
  }

  @override
  Future<void> stop() async {}
}

class _ThrowingTranscriber implements SpeechTranscriber {
  @override
  bool get isSupported => true;

  @override
  bool get isListening => false;

  @override
  Future<bool> start({
    required VoiceResultCallback onResult,
    required VoiceErrorCallback onError,
    required VoiceEndCallback onEnd,
  }) async {
    throw Exception('InvalidStateError: recognition has already started');
  }

  @override
  Future<void> stop() async {}
}

/// Điều khiển luồng ghi âm/STT từ test mà không cần micro thật của trình duyệt.
class _FakeDrivingVoiceService extends VoiceRecognitionService {
  _FakeDrivingVoiceService()
      : _recording = VoiceRecording(
          bytes: Uint8List.fromList([4, 5, 6]),
          mimeType: 'audio/webm',
          extension: 'webm',
          durationSeconds: 3,
          objectUrl: 'blob:fake-voice-preview',
        ),
        super(recorder: _FakeRecorder());

  final VoiceRecording _recording;
  bool _transcribing = false;
  bool _recordingActive = false;
  VoiceRecording? _stored;
  VoiceResultCallback? _resultCallback;

  void emitSpeech(String text) => _resultCallback?.call(text);

  @override
  bool get isListening => _transcribing || _recordingActive;

  @override
  bool get isTranscribing => _transcribing;

  @override
  VoiceRecording? get lastRecording => _stored;

  @override
  bool get hasRecording => _stored != null;

  @override
  Future<bool> startTranscription({
    required VoiceResultCallback onResult,
    required VoiceErrorCallback onError,
    required VoiceEndCallback onEnd,
  }) async {
    _transcribing = true;
    _resultCallback = onResult;
    return true;
  }

  @override
  Future<void> stopTranscription() async {
    _transcribing = false;
  }

  @override
  Future<bool> startAudioRecording({VoiceErrorCallback? onError}) async {
    _recordingActive = true;
    return true;
  }

  @override
  Future<VoiceRecording?> stopAudioRecording() async {
    _recordingActive = false;
    _stored = _recording;
    return _recording;
  }

  @override
  Future<VoiceRecording?> stopListening() async {
    _transcribing = false;
    return stopAudioRecording();
  }

  @override
  void clearRecording() {
    _stored = null;
  }

  @override
  Future<void> dispose() async {}
}

class _FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => events.stream;
}

const _surveyData = SurveyInitModel(
  sessionId: 'test-session-123',
  qrCode: 'MC-B04',
  businessName: 'Maison Coffee & Bistro',
  branchName: 'Chi nhánh Quận 1 - Đồng Khởi',
  branchAddress: '123 Đồng Khởi, Q1',
  tableOrAreaCode: 'Bàn 04',
  primaryColor: '#2C1810',
  hotline: '02838221122',
);

const _rateResult = RateResultModel(
  responseId: 'test-response-123',
  sessionId: 'test-session-123',
  starRating: 2,
  sentimentGroup: 'NEGATIVE',
  targetScreen: 'M1-04',
  allowUrgentCall: false,
  message: 'Rất tiếc vì bạn chưa hài lòng',
  hotline: '02838221122',
);

void main() {
  group('SCRUM-601: VoiceRecognitionService graceful degradation', () {
    test('STT không khả dụng vẫn ghi âm MediaRecorder bình thường', () async {
      final service = VoiceRecognitionService(recorder: _FakeRecorder());
      final errors = <String>[];

      final started = await service.startListening(
        onResult: (_) {},
        onError: errors.add,
        onEnd: () {},
      );

      expect(started, isTrue);
      expect(service.isRecordingAudio, isTrue);
      expect(errors, isEmpty);

      final recording = await service.stopListening();
      expect(recording, isNotNull);
      expect(recording!.bytes, [1, 2, 3]);
      expect(recording.mimeType, 'audio/webm');
      expect(service.hasRecording, isTrue);

      service.clearRecording();
      expect(service.hasRecording, isFalse);
      expect(service.lastRecording, isNull);

      await service.dispose();
    });

    test('mapSpeechRecognitionErrorMessage dịch từng mã lỗi và giữ mã gốc', () {
      expect(mapSpeechRecognitionErrorMessage('aborted'), isNull);
      expect(
        mapSpeechRecognitionErrorMessage('not-allowed'),
        contains('(not-allowed)'),
      );
      expect(
        mapSpeechRecognitionErrorMessage('service-not-allowed'),
        contains('(service-not-allowed)'),
      );
      expect(
        mapSpeechRecognitionErrorMessage('network'),
        contains('(network)'),
      );
      expect(
        mapSpeechRecognitionErrorMessage(' audio-capture '),
        contains('(audio-capture)'),
      );
      expect(
        mapSpeechRecognitionErrorMessage('no-speech'),
        contains('(no-speech)'),
      );
      // Mã lạ vẫn minh bạch mã gốc thay vì bị gán nhãn chung chung.
      expect(
        mapSpeechRecognitionErrorMessage('something-weird'),
        contains('(something-weird)'),
      );
      expect(mapSpeechRecognitionErrorMessage(''), contains('(unknown)'));
    });

    test(
        'startTranscription: unsupported thật (không có constructor) mới báo không hỗ trợ',
        () async {
      final service = VoiceRecognitionService(
        transcriber: _UnsupportedTranscriber(),
        recorder: _FakeRecorder(),
      );
      final errors = <String>[];

      final started = await service.startTranscription(
        onResult: (_) {},
        onError: errors.add,
        onEnd: () {},
      );

      expect(started, isFalse);
      expect(errors, hasLength(1));
      expect(errors.single, contains('không hỗ trợ'));
    });

    test(
        'startTranscription: lỗi runtime giữ nguyên nguyên nhân, KHÔNG báo không hỗ trợ',
        () async {
      final service = VoiceRecognitionService(
        transcriber: _ThrowingTranscriber(),
        recorder: _FakeRecorder(),
      );
      final errors = <String>[];

      final started = await service.startTranscription(
        onResult: (_) {},
        onError: errors.add,
        onEnd: () {},
      );

      expect(started, isFalse);
      expect(errors, hasLength(1));
      expect(errors.single, contains('InvalidStateError'));
      expect(errors.single.toLowerCase(), isNot(contains('không hỗ trợ')));
    });

    test('formatRecordingElapsed hiển thị mm:ss', () {
      expect(formatRecordingElapsed(0), '00:00');
      expect(formatRecordingElapsed(65), '01:05');
      expect(formatRecordingElapsed(600), '10:00');
    });

    test('resolveVoiceRecordUrl ghép origin backend cho URL tương đối', () {
      expect(
        resolveVoiceRecordUrl('/uploads/voices/abc.webm'),
        'http://localhost:8080/uploads/voices/abc.webm',
      );
      expect(
        resolveVoiceRecordUrl('uploads/voices/abc.ogg'),
        'http://localhost:8080/uploads/voices/abc.ogg',
      );
      expect(
        resolveVoiceRecordUrl('https://cdn.example.com/a.mp3'),
        'https://cdn.example.com/a.mp3',
      );
      expect(resolveVoiceRecordUrl('  '), '');
      expect(resolveVoiceRecordUrl(null), '');
    });
  });

  group('SCRUM-601/604: M1-04 recording, timer, preview, delete, upload-before-submit', () {
    testWidgets('ghi âm -> dừng -> preview -> xóa -> ghi lại -> submit kèm voiceRecordUrl/transcript/sttStatus',
        (tester) async {
      tester.view.physicalSize = const Size(800, 1600);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final calls = <String>[];
      Map<String, dynamic>? feedbackBody;
      final mockApi = SurveyApiService(
        client: MockClient((request) async {
          calls.add(request.url.path);
          if (request.url.path.endsWith('/api/v1/feedbacks/topics')) {
            return http.Response(jsonEncode({'success': true, 'data': []}), 200);
          }
          if (request.url.path.endsWith('/api/v1/feedbacks/voice-upload')) {
            return http.Response.bytes(
              utf8.encode(jsonEncode({
                'success': true,
                'data': {'voiceRecordUrl': '/uploads/voices/fake.webm'},
              })),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          if (request.url.path.endsWith('/api/v1/feedbacks')) {
            feedbackBody = jsonDecode(request.body) as Map<String, dynamic>;
            return http.Response.bytes(
              utf8.encode(jsonEncode({
                'success': true,
                'data': {
                  'feedbackId': 'fb-1',
                  'responseId': 'resp-002',
                  'status': 'NEW',
                  'targetScreen': 'M1-06',
                  'message': 'Góp ý của bạn đã được gửi trực tiếp tới Ban Quản lý.',
                  'submittedAt': '2026-12-01T00:00:00Z',
                },
              })),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          return http.Response('not found', 404);
        }),
      );

      final fakeVoice = _FakeDrivingVoiceService();

      await tester.pumpWidget(
        MaterialApp(
          home: M104FeedbackScreen(
            surveyData: _surveyData,
            rateResult: _rateResult,
            apiService: mockApi,
            voiceService: fakeVoice,
          ),
        ),
      );
      await tester.pump();

      // Nút chuyển giọng nói thành chữ nằm trong ô góp ý; nút ghi âm tách riêng phía dưới.
      final sttButton = find.byKey(const Key('voice-stt-button'));
      expect(sttButton, findsOneWidget);
      await tester.ensureVisible(sttButton);
      await tester.tap(sttButton);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));
      expect(
        find.textContaining('chữ sẽ tự động hiện lên ô góp ý'),
        findsOneWidget,
      );

      fakeVoice.emitSpeech('Món ăn phục vụ hơi chậm');
      await tester.pump();
      final commentField =
          tester.widget<TextFormField>(find.byType(TextFormField).first);
      expect(
        commentField.controller?.text,
        contains('Món ăn phục vụ hơi chậm'),
      );

      await tester.tap(sttButton);
      await tester.pump();
      expect(
        find.textContaining('chữ sẽ tự động hiện lên ô góp ý'),
        findsNothing,
      );

      final recordButton = find.byKey(const Key('voice-record-button'));
      await tester.ensureVisible(recordButton);
      await tester.tap(recordButton);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));

      expect(find.byKey(const Key('voice-stop-button')), findsOneWidget);
      expect(find.text('00:00'), findsOneWidget);

      await tester.pump(const Duration(seconds: 1));
      expect(find.text('00:01'), findsOneWidget);

      await tester.tap(find.byKey(const Key('voice-stop-button')));
      await tester.pumpAndSettle();

      expect(find.byType(VoiceAudioPlayer), findsOneWidget);
      expect(find.byKey(const Key('voice-preview')), findsOneWidget);
      expect(find.byKey(const Key('voice-delete-button')), findsOneWidget);

      await tester.tap(find.byKey(const Key('voice-delete-button')));
      await tester.pump();
      expect(find.byKey(const Key('voice-preview')), findsNothing);
      expect(find.byKey(const Key('voice-record-button')), findsOneWidget);

      // Chuyển chữ lần 2 + ghi âm lần 2 rồi submit: phải upload audio trước,
      // sau đó submit feedback kèm voice fields.
      await tester.ensureVisible(sttButton);
      await tester.tap(sttButton);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));
      fakeVoice.emitSpeech('Món ăn phục vụ hơi chậm');
      await tester.pump();
      await tester.tap(sttButton);
      await tester.pump();

      await tester.ensureVisible(recordButton);
      await tester.tap(recordButton);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 50));
      await tester.tap(find.byKey(const Key('voice-stop-button')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('voice-preview')), findsOneWidget);

      final submitButton = find.text('Gửi Góp Ý Riêng Tới Quản Lý');
      await tester.ensureVisible(submitButton);
      await tester.tap(submitButton);
      await tester.pumpAndSettle();

      final uploadIndex =
          calls.indexWhere((path) => path.endsWith('/api/v1/feedbacks/voice-upload'));
      final submitIndex =
          calls.indexWhere((path) => path.endsWith('/api/v1/feedbacks'));
      expect(uploadIndex, greaterThanOrEqualTo(0));
      expect(submitIndex, greaterThan(uploadIndex));

      expect(feedbackBody, isNotNull);
      expect(feedbackBody!['voiceRecordUrl'], '/uploads/voices/fake.webm');
      expect(feedbackBody!['transcriptText'], 'Món ăn phục vụ hơi chậm');
      expect(feedbackBody!['sttStatus'], 'COMPLETED');
      expect(find.byType(M106ThankYouScreen), findsOneWidget);
    });
  });

  group('SCRUM-604: D4-05 complaint detail audio playback', () {
    SessionController buildSession(http.Client client) {
      final session = SessionController(
        api: ApiClient(
          baseUrl: 'http://api.test',
          accessToken: () => 'jwt',
          httpClient: client,
        ),
        auth: _FakeAuth(),
      );
      session.status = SessionStatus.ready;
      session.me = const Me(
        userId: 'u-1',
        email: 'owner@example.com',
        onboarded: true,
        memberships: [
          Membership(
            id: 'm-1',
            role: 'OWNER',
            business: Business(
              id: 'b-1',
              brandName: 'Phở Demo',
              displayName: 'Phở Demo',
              industry: 'F&B',
            ),
          ),
        ],
      );
      session.selectedBranch = const Branch(
        id: 'br-1',
        businessId: 'b-1',
        code: 'CN01',
        name: 'Chi nhánh Q1',
      );
      return session;
    }

    Map<String, dynamic> itemJson({required bool withVoice}) => {
          'id': 'fb-1',
          'branchId': 'br-1',
          'responseId': 'resp-1',
          'starRating': 2,
          'urgentCallback': false,
          'status': 'NEW',
          'commentText': 'Món ăn phục vụ hơi chậm',
          'transcriptText': 'Món ăn phục vụ hơi chậm',
          'sttStatus': 'COMPLETED',
          'voiceRecordUrl': withVoice ? '/uploads/voices/abc.webm' : null,
        };

    // ApiClient trả toàn bộ body JSON (không unwrap envelope) nên mock trả payload thô.
    MockClient mockClient({required bool withVoice}) => MockClient((request) async {
          if (request.url.path.endsWith('/staff')) {
            return http.Response.bytes(utf8.encode(jsonEncode([])), 200);
          }
          return http.Response.bytes(
            utf8.encode(jsonEncode(itemJson(withVoice: withVoice))),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        });

    testWidgets('có voiceRecordUrl -> render audio player + transcript + badge COMPLETED từ URL đã resolve',
        (tester) async {
      final session = buildSession(mockClient(withVoice: true));

      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: Scaffold(
            body: ComplaintDetailPage(session: session, feedbackId: 'fb-1'),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final playerFinder = find.byKey(const Key('complaint-voice-player'));
      expect(playerFinder, findsOneWidget);
      expect(find.byType(VoiceAudioPlayer), findsOneWidget);
      final player = tester.widget<VoiceAudioPlayer>(playerFinder);
      expect(player.url, 'http://localhost:8080/uploads/voices/abc.webm');
      // SCRUM-608: badge STT hiển thị nhãn tiếng Việt, không lộ enum thô COMPLETED.
      expect(find.text('Đã chuyển giọng nói'), findsOneWidget);
      expect(find.text('COMPLETED'), findsNothing);
      expect(find.text('Món ăn phục vụ hơi chậm'), findsWidgets);
      expect(find.text('Ghi âm của khách'), findsOneWidget);
    });

    testWidgets('không có voiceRecordUrl -> không render audio player', (tester) async {
      final session = buildSession(mockClient(withVoice: false));

      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: Scaffold(
            body: ComplaintDetailPage(session: session, feedbackId: 'fb-1'),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byKey(const Key('complaint-voice-player')), findsNothing);
      expect(find.byType(VoiceAudioPlayer), findsNothing);
      expect(find.text('Ghi âm của khách'), findsNothing);
    });
  });
}
