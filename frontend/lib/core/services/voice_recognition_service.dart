import 'package:flutter/services.dart';

import 'speech_transcriber.dart';
import 'voice_recorder.dart';
import 'voice_recording.dart';
import 'voice_transcription.dart';

export 'speech_transcriber.dart';
export 'voice_recording.dart';

/// SCRUM-601/604: Ghi âm giọng nói bằng browser MediaRecorder và nhận dạng giọng nói
/// của trình duyệt (Web Speech API). Hai kênh có thể chạy độc lập (nút STT trong
/// ô nhập liệu / nút ghi âm tách riêng trên M1-04) hoặc cùng lúc qua
/// [startListening] tương thích cũ.
///
/// - MediaRecorder giữ lại file audio (bytes + object URL) để upload lên Spring Boot
///   backend và phát lại bằng `<audio controls>`.
/// - Web Speech API chuyển giọng nói thành chữ trực tiếp trên trình duyệt
///   (xem WebSpeechTranscriber ở voice_recognition_service_web.dart).
/// - Thông báo “không hỗ trợ” chỉ xuất hiện khi trình duyệt thật sự không có
///   SpeechRecognition/webkitSpeechRecognition. Lỗi runtime (mở quyền micro,
///   mạng, không có tiếng nói...) luôn được báo bằng nguyên nhân cụ thể,
///   không bao giờ bị gán nhãn “không hỗ trợ”.
class VoiceRecognitionService {
  VoiceRecognitionService({
    SpeechTranscriber? transcriber,
    VoiceRecorder? recorder,
  })  : _transcriber = transcriber ?? createSpeechTranscriber(),
        _recorder = recorder ?? createVoiceRecorder();

  final SpeechTranscriber _transcriber;
  final VoiceRecorder _recorder;

  bool _isStarting = false;
  bool _recorderActive = false;
  bool _transcriberActive = false;
  DateTime? _recorderStartedAt;
  VoiceRecording? _lastRecording;
  VoiceResultCallback? _onResult;
  VoiceErrorCallback? _onError;
  VoiceEndCallback? _onEnd;

  bool get isListening =>
      _transcriberActive || _recorderActive || _transcriber.isListening;

  bool get isRecordingAudio => _recorderActive || _recorder.isRecording;

  bool get isTranscribing => _transcriberActive || _transcriber.isListening;

  VoiceRecording? get lastRecording => _lastRecording;

  bool get hasRecording =>
      _lastRecording != null && _lastRecording!.bytes.isNotEmpty;

  /// Chỉ bắt đầu ghi âm file audio (MediaRecorder), không bật chuyển giọng nói thành chữ.
  Future<bool> startAudioRecording({VoiceErrorCallback? onError}) async {
    if (_recorderActive || _recorder.isRecording) return true;
    try {
      final started = await _recorder.start();
      if (started) {
        _recorderActive = true;
        _lastRecording = null;
        _recorderStartedAt = DateTime.now();
      }
      return started;
    } catch (error) {
      onError?.call(_friendlyRecorderError(error));
      return false;
    }
  }

  /// Dừng ghi âm file audio và trả về bản ghi âm gần nhất (null nếu không ghi được).
  Future<VoiceRecording?> stopAudioRecording() async {
    VoiceRecording? recording;
    try {
      recording = await _recorder.stop();
    } catch (_) {
      recording = null;
    }
    _recorderActive = false;

    if (recording != null) {
      final seconds = recording.durationSeconds > 0
          ? recording.durationSeconds
          : (_recorderStartedAt == null
              ? recording.durationSeconds
              : DateTime.now().difference(_recorderStartedAt!).inSeconds);
      _lastRecording = recording.withDurationSeconds(seconds);
    }
    _recorderStartedAt = null;
    return _lastRecording;
  }

  /// Chỉ bắt đầu chuyển giọng nói thành chữ (Web Speech API), không ghi file audio.
  Future<bool> startTranscription({
    required VoiceResultCallback onResult,
    required VoiceErrorCallback onError,
    required VoiceEndCallback onEnd,
  }) async {
    if (_transcriberActive || _transcriber.isListening) return true;
    _onResult = onResult;
    _onError = onError;
    _onEnd = onEnd;

    // Unsupported thật sự: trình duyệt không có SpeechRecognition/webkitSpeechRecognition.
    // (Trên web, isSupported dựa trực tiếp vào hai constructor này — xem WebSpeechTranscriber.)
    if (!_transcriber.isSupported) {
      if (!_recorderActive) {
        _onError?.call(speechRecognitionUnsupportedMessage);
      }
      _finishTranscription();
      return false;
    }

    var started = false;
    try {
      started = await _transcriber.start(
        onResult: (text) => _onResult?.call(text),
        onError: (message) {
          _transcriberActive = false;
          // Đang ghi âm song song: nuốt lỗi STT im lặng, không dừng phiên ghi âm.
          if (!_recorderActive) {
            _onError?.call(message);
          }
          _finishTranscription();
        },
        onEnd: () {
          _transcriberActive = false;
          _finishTranscription();
        },
      );
    } catch (error) {
      // Lỗi runtime khi khởi động STT không phải “không hỗ trợ” — giữ nguyên nguyên nhân.
      if (!_recorderActive) {
        _onError?.call(
          'Không thể bắt đầu chuyển giọng nói thành chữ ($error). '
          'Vui lòng thử lại hoặc nhập văn bản trực tiếp.',
        );
      }
      _finishTranscription();
      return false;
    }

    _transcriberActive = started;
    if (!started) {
      _finishTranscription();
    }
    return started;
  }

  /// Dừng chuyển giọng nói thành chữ (giữ nguyên file ghi âm đang chạy nếu có).
  Future<void> stopTranscription() async {
    try {
      await _transcriber.stop();
    } catch (_) {
      // Bỏ qua lỗi dừng phiên cũ trên trình duyệt nếu phiên đã tự đóng.
    }
    _transcriberActive = false;
    _finishTranscription();
  }

  /// Bắt đầu ghi âm + nhận dạng giọng nói song song trong một luồng Record/Stop.
  /// Trả về true nếu ít nhất một trong hai kênh hoạt động.
  Future<bool> startListening({
    required VoiceResultCallback onResult,
    required VoiceErrorCallback onError,
    required VoiceEndCallback onEnd,
  }) async {
    if (_isStarting) return false;
    if (isListening) {
      await stopListening();
    }

    _isStarting = true;
    try {
      String? recorderError;
      final recorderStarted = await startAudioRecording(
        onError: (error) => recorderError = error,
      );

      final speechStarted = await startTranscription(
        onResult: onResult,
        onError: (error) {
          if (!_recorderActive) onError(error);
        },
        onEnd: onEnd,
      );

      if (!recorderStarted && !speechStarted) {
        onError(
          recorderError ??
              'Không thể truy cập micro hoặc trình duyệt không hỗ trợ ghi âm/nhận dạng giọng nói.',
        );
        return false;
      }
      return recorderStarted || speechStarted;
    } finally {
      _isStarting = false;
    }
  }

  /// Dừng cả STT lẫn ghi âm, trả về bản ghi âm gần nhất (null nếu không ghi được).
  Future<VoiceRecording?> stopListening() async {
    await stopTranscription();
    return stopAudioRecording();
  }

  /// Xóa bản ghi hiện tại (audio blob + preview object URL).
  void clearRecording() {
    _lastRecording = null;
    _recorder.clear();
  }

  Future<void> dispose() async {
    await stopListening();
    clearRecording();
    await _recorder.dispose();
  }

  String _friendlyRecorderError(Object error) {
    if (error is PlatformException) {
      return error.message ?? 'Không thể truy cập micro.';
    }
    final text = error.toString();
    if (text.contains('NotAllowedError') || text.contains('Permission')) {
      return 'Trình duyệt đã từ chối quyền truy cập micro. Vui lòng cấp quyền micro rồi thử lại.';
    }
    if (text.contains('NotFoundError')) {
      return 'Không tìm thấy micro trên thiết bị này.';
    }
    return 'Không thể khởi động ghi âm giọng nói trên trình duyệt này.';
  }

  void _finishTranscription() {
    final onEnd = _onEnd;
    _onEnd = null;
    _onResult = null;
    _onError = null;
    onEnd?.call();
  }
}
