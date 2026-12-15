import 'dart:typed_data';

/// Bản ghi âm giọng nói đã thu từ micro (browser MediaRecorder ở Flutter Web).
class VoiceRecording {
  const VoiceRecording({
    required this.bytes,
    required this.mimeType,
    required this.extension,
    this.durationSeconds = 0,
    this.objectUrl,
  });

  /// Nội dung audio dạng bytes để upload lên Spring Boot backend.
  final Uint8List bytes;

  /// MIME type của bản ghi, ví dụ `audio/webm` hoặc `audio/ogg`.
  final String mimeType;

  /// Đuôi file suy ra từ MIME type, ví dụ `webm`, `ogg`, `mp4`.
  final String extension;

  /// Thời lượng đã ghi (giây).
  final int durationSeconds;

  /// Object URL của Blob trên trình duyệt để phát lại bằng `<audio controls>`.
  /// Null trên nền tảng không phải web / khi ghi âm trong test.
  final String? objectUrl;

  String get fileName => 'voice.$extension';

  VoiceRecording withDurationSeconds(int seconds) => VoiceRecording(
        bytes: bytes,
        mimeType: mimeType,
        extension: extension,
        durationSeconds: seconds,
        objectUrl: objectUrl,
      );
}

/// Bộ ghi âm micro phía trình duyệt/nền tảng, chạy song song với Web Speech STT.
abstract class VoiceRecorder {
  bool get isRecording;

  /// Bắt đầu ghi âm. Trả về false nếu nền tảng không hỗ trợ ghi âm.
  Future<bool> start();

  /// Dừng ghi âm và trả về bản ghi (null nếu chưa từng ghi).
  Future<VoiceRecording?> stop();

  /// Xóa bản ghi hiện tại (bao gồm thu hồi object URL trên web).
  void clear();

  /// Dừng ghi âm nếu đang chạy rồi xóa toàn bộ tài nguyên.
  Future<void> dispose();
}
