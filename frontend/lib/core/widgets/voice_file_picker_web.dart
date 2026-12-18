// ignore_for_file: deprecated_member_use, avoid_web_libraries_in_flutter
import 'dart:async';
import 'dart:html' as html;
import 'dart:typed_data';

import 'voice_file_picker.dart';

/// Mở hộp thoại chọn tệp âm thanh trên Flutter Web (tối đa 10MB).
Future<PickedVoiceFile?> pickVoiceAudioFile() async {
  final input = html.FileUploadInputElement()
    ..accept = 'audio/*,.webm,.ogg,.mp4,.m4a,.mp3,.wav';
  final completer = Completer<PickedVoiceFile?>();

  input.onChange.first.then((_) {
    final files = input.files;
    if (files == null || files.isEmpty) {
      if (!completer.isCompleted) completer.complete(null);
      return;
    }
    final file = files.first;
    final reader = html.FileReader();
    reader.onLoadEnd.first.then((_) {
      final result = reader.result;
      if (result is Uint8List) {
        if (!completer.isCompleted) {
          completer.complete(
            PickedVoiceFile(
              bytes: result,
              fileName: file.name,
              contentType: _normalizeMime(file.type, file.name),
            ),
          );
        }
      } else if (result is ByteBuffer) {
        if (!completer.isCompleted) {
          completer.complete(
            PickedVoiceFile(
              bytes: Uint8List.view(result),
              fileName: file.name,
              contentType: _normalizeMime(file.type, file.name),
            ),
          );
        }
      } else if (!completer.isCompleted) {
        completer.complete(null);
      }
    });
    reader.onError.first.then((_) {
      if (!completer.isCompleted) completer.complete(null);
    });
    reader.readAsArrayBuffer(file);
  });

  input.click();
  return completer.future;
}

String _normalizeMime(String rawMime, String fileName) {
  final cleaned = rawMime.split(';').first.trim().toLowerCase();
  if (cleaned.startsWith('audio/')) return cleaned;
  final lower = fileName.toLowerCase();
  if (lower.endsWith('.webm')) return 'audio/webm';
  if (lower.endsWith('.ogg')) return 'audio/ogg';
  if (lower.endsWith('.mp4') || lower.endsWith('.m4a')) return 'audio/mp4';
  if (lower.endsWith('.mp3')) return 'audio/mpeg';
  if (lower.endsWith('.wav')) return 'audio/wav';
  return 'application/octet-stream';
}
