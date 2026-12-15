typedef VoiceResultCallback = void Function(String text);
typedef VoiceErrorCallback = void Function(String error);
typedef VoiceEndCallback = void Function();

/// Thông báo “không hỗ trợ” — chỉ dùng khi trình duyệt thật sự không có
/// `SpeechRecognition`/`webkitSpeechRecognition` (cả hai constructor đều null),
/// không dùng cho lỗi runtime.
const String speechRecognitionUnsupportedMessage =
    'Trình duyệt không hỗ trợ chuyển giọng nói thành chữ. '
    'Bạn vẫn có thể ghi âm hoặc nhập văn bản trực tiếp.';

/// Ánh xạ `SpeechRecognitionErrorEvent.error` sang thông điệp tiếng Việt cụ thể.
/// Luôn kèm mã lỗi gốc trong ngoặc để minh bạch khi gỡ lỗi.
/// Trả về null với `aborted` (người dùng tự dừng — không phải lỗi cần báo).
String? mapSpeechRecognitionErrorMessage(String code) {
  final normalized = code.trim().toLowerCase();
  switch (normalized) {
    case 'aborted':
      return null;
    case 'no-speech':
      return 'Không nghe thấy giọng nói (no-speech). '
          'Hãy nói vào micro rồi thử lại.';
    case 'audio-capture':
      return 'Không thu được giọng nói từ micro (audio-capture). '
          'Vui lòng kiểm tra micro rồi thử lại.';
    case 'network':
      return 'Không kết nối được dịch vụ nhận dạng giọng nói (network). '
          'Vui lòng kiểm tra mạng rồi thử lại.';
    case 'not-allowed':
      return 'Trình duyệt đã từ chối quyền truy cập micro (not-allowed). '
          'Vui lòng cho phép sử dụng micro trên trang này rồi thử lại.';
    case 'service-not-allowed':
      return 'Dịch vụ nhận dạng giọng nói không được phép trên trang này '
          '(service-not-allowed). Hãy thử lại sau hoặc nhập văn bản trực tiếp.';
    case 'language-not-supported':
      return 'Ngôn ngữ nhận dạng không được hỗ trợ (language-not-supported). '
          'Hãy thử lại hoặc nhập văn bản trực tiếp.';
    case 'bad-grammar':
      return 'Ngữ pháp giọng nói không hợp lệ (bad-grammar). '
          'Hãy thử nói lại hoặc nhập văn bản trực tiếp.';
    default:
      final shown = normalized.isEmpty ? 'unknown' : normalized;
      return 'Lỗi nhận dạng giọng nói ($shown). '
          'Vui lòng thử lại hoặc nhập văn bản trực tiếp.';
  }
}

/// Kênh chuyển giọng nói thành chữ của trình duyệt (Web Speech API trên web).
abstract class SpeechTranscriber {
  /// Chỉ true khi trình duyệt có SpeechRecognition hoặc webkitSpeechRecognition.
  bool get isSupported;

  bool get isListening;

  /// Bắt đầu lắng nghe. Trả về false khi không khởi động được;
  /// [onError] nhận thông điệp đã được dịch (kèm mã lỗi gốc nếu có).
  Future<bool> start({
    required VoiceResultCallback onResult,
    required VoiceErrorCallback onError,
    required VoiceEndCallback onEnd,
  });

  Future<void> stop();
}
