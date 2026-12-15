import 'dart:js_interop';
import 'dart:js_interop_unsafe';

import 'speech_transcriber.dart';

@JS('SpeechRecognition')
external JSFunction? get _speechRecognitionCtor;

@JS('webkitSpeechRecognition')
external JSFunction? get _webkitSpeechRecognitionCtor;

/// Web Speech API transcription trên Flutter Web, bind trực tiếp hai constructor
/// của trình duyệt bằng dart:js_interop.
///
/// Trên Chrome, `window.webkitSpeechRecognition` là một `'function'` hợp lệ;
/// việc kiểm tra tồn tại phải dựa vào chính các constructor này (null khi không có),
/// không dựa vào kiểm tra chuỗi thuộc tính mong manh.
class WebSpeechTranscriber implements SpeechTranscriber {
  JSObject? _recognition;
  bool _isListening = false;
  VoiceResultCallback? _onResult;
  VoiceErrorCallback? _onError;
  VoiceEndCallback? _onEnd;

  @override
  bool get isSupported =>
      _speechRecognitionCtor != null || _webkitSpeechRecognitionCtor != null;

  @override
  bool get isListening => _isListening;

  @override
  Future<bool> start({
    required VoiceResultCallback onResult,
    required VoiceErrorCallback onError,
    required VoiceEndCallback onEnd,
  }) async {
    if (_isListening) return true;
    _onResult = onResult;
    _onError = onError;
    _onEnd = onEnd;

    // Chỉ báo “không hỗ trợ” khi cả hai constructor đều không tồn tại.
    final ctor = _speechRecognitionCtor ?? _webkitSpeechRecognitionCtor;
    if (ctor == null) {
      _onError?.call(speechRecognitionUnsupportedMessage);
      _onEnd?.call();
      _clearCallbacks();
      return false;
    }

    try {
      final recognition = ctor.callAsConstructor<JSObject>();
      _recognition = recognition;

      recognition.setProperty('lang'.toJS, 'vi-VN'.toJS);
      recognition.setProperty('continuous'.toJS, true.toJS);
      recognition.setProperty('interimResults'.toJS, true.toJS);
      recognition.setProperty('maxAlternatives'.toJS, 1.toJS);

      recognition.setProperty(
        'onresult'.toJS,
        ((JSObject event) => _handleResult(event)).toJS,
      );
      recognition.setProperty(
        'onerror'.toJS,
        ((JSObject event) => _handleError(event)).toJS,
      );
      recognition.setProperty(
        'onend'.toJS,
        ((JSObject event) => _handleEnd()).toJS,
      );

      recognition.callMethod<JSAny?>('start'.toJS);
      _isListening = true;
      return true;
    } catch (error) {
      // Lỗi runtime khi tạo/khởi động recognition KHÔNG phải “không hỗ trợ”:
      // hiển thị nguyên nhân gốc để minh bạch khi gỡ lỗi.
      _isListening = false;
      _recognition = null;
      _onError?.call(
        'Không thể bắt đầu nhận dạng giọng nói ($error). '
        'Vui lòng thử lại hoặc nhập văn bản trực tiếp.',
      );
      _onEnd?.call();
      _clearCallbacks();
      return false;
    }
  }

  void _handleResult(JSObject event) {
    try {
      // SpeechRecognitionResultList / SpeechRecognitionResult là JS object array-like
      // (LegacyJavaScriptObject), không phải JS Array — không cast sang JSArray/List.
      // Đọc chúng như JSObject qua `length` và `item(index)` (fallback: thuộc tính số).
      final results = event.getProperty('results'.toJS) as JSObject?;
      if (results == null) return;

      final resultsLength = _jsArrayLikeLength(results);
      final parts = <String>[];
      for (var i = 0; i < resultsLength; i++) {
        final result = _jsArrayLikeItem(results, i);
        if (result == null) continue;

        final resultLength = _jsArrayLikeLength(result);
        if (resultLength == 0) continue;

        final alternative = _jsArrayLikeItem(result, 0);
        if (alternative == null) continue;

        final transcript =
            (alternative.getProperty('transcript'.toJS) as JSString?)
                ?.toDart
                .trim();
        // Đọc isFinal theo Web Speech API; cả kết quả tạm và cuối đều được hiển
        // thị trực tiếp (cơ chế thay thế đoạn giọng nói cũ trong ô góp ý giữ nguyên).
        (result.getProperty('isFinal'.toJS) as JSBoolean?)?.toDart;

        if (transcript != null && transcript.isNotEmpty) {
          parts.add(transcript);
        }
      }
      final fullText = parts.join(' ').trim();
      if (fullText.isNotEmpty) {
        _onResult?.call(fullText);
      }
    } catch (error) {
      _onError?.call('Không đọc được kết quả nhận dạng giọng nói ($error).');
    }
  }

  /// Đọc thuộc tính `length` của JS object array-like.
  int _jsArrayLikeLength(JSObject arrayLike) {
    final raw = arrayLike.getProperty('length'.toJS)?.dartify();
    return raw is num ? raw.toInt() : 0;
  }

  /// Lấy phần tử thứ [index] của JS object array-like (ResultList/Result):
  /// ưu tiên phương thức `item(index)` của Web Speech API, fallback thuộc tính số.
  JSObject? _jsArrayLikeItem(JSObject arrayLike, int index) {
    try {
      final item = arrayLike.callMethod<JSAny?>('item'.toJS, index.toJS);
      if (item != null) return item as JSObject;
    } catch (_) {
      // Rơi xuống cách đọc theo thuộc tính số bên dưới.
    }
    try {
      return arrayLike.getProperty(index.toJS) as JSObject?;
    } catch (_) {
      return null;
    }
  }

  void _handleError(JSObject event) {
    _isListening = false;
    final code =
        (event.getProperty('error'.toJS) as JSString?)?.toDart ?? 'unknown';
    final message = mapSpeechRecognitionErrorMessage(code);
    // aborted (người dùng tự dừng) không báo lỗi; onend phía sau sẽ đóng phiên.
    if (message != null) {
      _onError?.call(message);
    }
    _onError = null;
  }

  void _handleEnd() {
    _isListening = false;
    _recognition = null;
    final onEnd = _onEnd;
    _clearCallbacks();
    onEnd?.call();
  }

  void _clearCallbacks() {
    _onResult = null;
    _onError = null;
    _onEnd = null;
  }

  @override
  Future<void> stop() async {
    final recognition = _recognition;
    if (recognition == null) {
      _isListening = false;
      return;
    }
    try {
      recognition.callMethod<JSAny?>('stop'.toJS);
    } catch (_) {
      try {
        recognition.callMethod<JSAny?>('abort'.toJS);
      } catch (_) {
        // Phiên có thể đã tự đóng qua onend.
      }
    }
    _isListening = false;
  }
}

SpeechTranscriber createSpeechTranscriber() => WebSpeechTranscriber();
