import 'package:flutter/services.dart';
import 'package:speech_to_text/speech_to_text.dart';

import 'voice_recorder.dart';
import 'voice_recording.dart';

export 'voice_recording.dart';

typedef VoiceResultCallback = void Function(String text);
typedef VoiceErrorCallback = void Function(String error);
typedef VoiceEndCallback = void Function();

/// SCRUM-601/604: Ghi âm giọng nói bằng browser MediaRecorder chạy song song với
/// nhận dạng giọng nói của trình duyệt (Web Speech API qua speech_to_text).
///
/// - MediaRecorder giữ lại file audio (bytes + object URL) để upload lên Spring Boot
///   backend và phát lại bằng `<audio controls>`.
/// - Web Speech API chuyển giọng nói thành chữ trực tiếp trên trình duyệt.
/// - Nếu Web Speech API lỗi/không được hỗ trợ, lỗi được nuốt im lặng và MediaRecorder
///   vẫn ghi âm bình thường (graceful degradation), không chặn người dùng.
class VoiceRecognitionService {
  VoiceRecognitionService({
    SpeechToText? speechToText,
    VoiceRecorder? recorder,
  })  : _speech = speechToText ?? SpeechToText(),
        _recorder = recorder ?? createVoiceRecorder();

  final SpeechToText _speech;
  final VoiceRecorder _recorder;

  bool _isListening = false;
  bool _isStarting = false;
  bool _recorderActive = false;
  DateTime? _startedAt;
  VoiceRecording? _lastRecording;
  VoiceResultCallback? _onResult;
  VoiceErrorCallback? _onError;
  VoiceEndCallback? _onEnd;

  bool get isListening =>
      _isListening || _recorderActive || _speech.isListening;

  bool get isRecordingAudio => _recorderActive || _recorder.isRecording;

  VoiceRecording? get lastRecording => _lastRecording;

  bool get hasRecording =>
      _lastRecording != null && _lastRecording!.bytes.isNotEmpty;

  /// Bắt đầu ghi âm + nhận dạng giọng nói song song trong một luồng Record/Stop.
  /// Trả về true nếu ít nhất một trong hai kênh hoạt động.
  Future<bool> startListening({
    required VoiceResultCallback onResult,
    required VoiceErrorCallback onError,
    required VoiceEndCallback onEnd,
  }) async {
    if (_isStarting) return false;
    if (_isListening || _recorderActive || _speech.isListening) {
      await stopListening();
    }

    _isStarting = true;
    _onResult = onResult;
    _onError = onError;
    _onEnd = onEnd;

    String? recorderError;
    var recorderStarted = false;
    try {
      recorderStarted = await _recorder.start();
    } catch (error) {
      recorderError = _friendlyRecorderError(error);
    }
    _recorderActive = recorderStarted;

    var speechStarted = false;
    try {
      speechStarted = await _startSpeechRecognition();
    } catch (_) {
      // Nuốt lỗi Web Speech API: MediaRecorder vẫn tiếp tục ghi âm nếu đã khởi động.
      speechStarted = false;
    }

    try {
      if (!recorderStarted && !speechStarted) {
        _onError?.call(
          recorderError ??
              'Không thể truy cập micro hoặc trình duyệt không hỗ trợ ghi âm/nhận dạng giọng nói.',
        );
        _finishListening();
        return false;
      }
      if (recorderStarted) {
        _lastRecording = null;
        _startedAt = DateTime.now();
      }
      _isListening = true;
      return true;
    } finally {
      _isStarting = false;
    }
  }

  Future<bool> _startSpeechRecognition() async {
    final available = await _speech.initialize(
      onError: (error) {
        if (!_recorderActive) {
          _onError?.call(error.errorMsg);
          _finishListening();
        }
        // Đang ghi âm MediaRecorder: bỏ qua lỗi STT, không dừng phiên ghi âm.
      },
      onStatus: (status) {
        if ((status == 'done' || status == 'notListening') && !_recorderActive) {
          _finishListening();
        }
      },
    );

    if (!available) {
      return false;
    }

    if (_speech.isListening) {
      await _speech.stop();
    }

    await _speech.listen(
      onResult: (result) {
        final text = result.recognizedWords.trim();
        if (text.isNotEmpty) _onResult?.call(text);
      },
      listenOptions: SpeechListenOptions(
        localeId: 'vi-VN',
        listenFor: const Duration(minutes: 2),
        pauseFor: const Duration(seconds: 5),
        partialResults: true,
        cancelOnError: true,
        listenMode: ListenMode.dictation,
      ),
    );
    return _speech.isListening;
  }

  /// Dừng cả STT lẫn ghi âm, trả về bản ghi âm gần nhất (null nếu không ghi được).
  Future<VoiceRecording?> stopListening() async {
    try {
      if (_speech.isListening) {
        await _speech.stop();
      }
    } catch (_) {
      // Bỏ qua lỗi dừng phiên cũ trên trình duyệt nếu phiên đã tự đóng.
    }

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
          : (_startedAt == null
              ? recording.durationSeconds
              : DateTime.now().difference(_startedAt!).inSeconds);
      _lastRecording = recording.withDurationSeconds(seconds);
    }
    _startedAt = null;
    _finishListening();
    return _lastRecording;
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

  void _finishListening() {
    if (!_isListening && _onEnd == null) return;
    _isListening = false;
    final onEnd = _onEnd;
    _onEnd = null;
    _onResult = null;
    _onError = null;
    onEnd?.call();
  }
}
