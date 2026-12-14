import 'speech_transcriber.dart';

/// Ngoài Flutter Web không có Web Speech API — báo không hỗ trợ thật.
class StubSpeechTranscriber implements SpeechTranscriber {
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

SpeechTranscriber createSpeechTranscriber() => StubSpeechTranscriber();
