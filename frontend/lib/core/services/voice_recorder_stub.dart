import 'voice_recording.dart';

/// Ghi âm chỉ khả dụng trên Flutter Web (MediaRecorder); nền tảng khác báo không hỗ trợ.
class StubVoiceRecorder implements VoiceRecorder {
  @override
  bool get isRecording => false;

  @override
  Future<bool> start() async => false;

  @override
  Future<VoiceRecording?> stop() async => null;

  @override
  void clear() {}

  @override
  Future<void> dispose() async {}
}

VoiceRecorder createVoiceRecorder() => StubVoiceRecorder();
