import 'dart:typed_data';

export 'voice_file_picker_stub.dart'
    if (dart.library.html) 'voice_file_picker_web.dart';

/// Tệp âm thanh được người dùng chọn từ thiết bị để đính kèm vào hồ sơ CRM.
class PickedVoiceFile {
  const PickedVoiceFile({
    required this.bytes,
    required this.fileName,
    required this.contentType,
  });

  final Uint8List bytes;
  final String fileName;
  final String contentType;
}
