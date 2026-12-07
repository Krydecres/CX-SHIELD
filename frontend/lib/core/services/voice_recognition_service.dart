import 'package:flutter/services.dart';
import 'package:speech_to_text/speech_to_text.dart';

typedef VoiceResultCallback = void Function(String text);
typedef VoiceErrorCallback = void Function(String error);
typedef VoiceEndCallback = void Function();

/// Uses the platform/browser speech recognizer so audio stays outside the app backend.
class VoiceRecognitionService {
  VoiceRecognitionService({SpeechToText? speechToText})
      : _speech = speechToText ?? SpeechToText();

  final SpeechToText _speech;
  bool _isListening = false;
  bool _isStarting = false;
  VoiceResultCallback? _onResult;
  VoiceErrorCallback? _onError;
  VoiceEndCallback? _onEnd;

  bool get isListening => _isListening || _speech.isListening;

  Future<bool> startListening({
    required VoiceResultCallback onResult,
    required VoiceErrorCallback onError,
    required VoiceEndCallback onEnd,
  }) async {
    if (_isStarting) return false;
    if (_isListening || _speech.isListening) {
      await stopListening();
    }

    _isStarting = true;
    _onResult = onResult;
    _onError = onError;
    _onEnd = onEnd;

    try {
      final available = await _speech.initialize(
        onError: (error) {
          _onError?.call(error.errorMsg);
          _finishListening();
        },
        onStatus: (status) {
          if (status == 'done' || status == 'notListening') {
            _finishListening();
          }
        },
      );

      if (!available) {
        _onError?.call(
            'Không thể khởi động nhận dạng giọng nói trên thiết bị hoặc trình duyệt này.');
        _finishListening();
        return false;
      }

      if (_speech.isListening) {
        await _speech.stop();
      }

      _isListening = true;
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

      if (!_speech.isListening) {
        _finishListening();
        return false;
      }
      return true;
    } on PlatformException catch (error) {
      _onError?.call(error.message ?? 'Không thể truy cập micro.');
      _finishListening();
      return false;
    } catch (error) {
      _onError?.call('Lỗi nhận dạng giọng nói: $error');
      _finishListening();
      return false;
    } finally {
      _isStarting = false;
    }
  }

  Future<void> stopListening() async {
    if (!_isListening && !_speech.isListening) return;
    try {
      if (_speech.isListening) {
        await _speech.stop();
      }
    } catch (_) {
      // Bỏ qua lỗi dừng phiên cũ trên trình duyệt nếu phiên đã tự đóng
    } finally {
      _finishListening();
    }
  }

  void _finishListening() {
    if (!_isListening && !_onEnd_has_value()) return;
    _isListening = false;
    final onEnd = _onEnd;
    _onEnd = null;
    onEnd?.call();
  }

  bool _onEnd_has_value() => _onEnd != null;
}