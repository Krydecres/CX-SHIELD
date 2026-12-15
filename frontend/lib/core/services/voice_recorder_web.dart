// ignore_for_file: deprecated_member_use, avoid_web_libraries_in_flutter
import 'dart:async';
import 'dart:html' as html;
import 'dart:typed_data';

import 'voice_recording.dart';

String _extensionForMimeType(String mimeType) {
  switch (mimeType) {
    case 'audio/ogg':
      return 'ogg';
    case 'audio/mp4':
      return 'mp4';
    case 'audio/mpeg':
      return 'mp3';
    case 'audio/wav':
    case 'audio/x-wav':
      return 'wav';
    case 'audio/webm':
    default:
      return 'webm';
  }
}

/// Ghi âm bằng browser MediaRecorder + getUserMedia({ audio: true }) trên Chrome/Flutter Web.
/// Lưu Blob xuống bytes + object URL để phát lại và upload lên Spring Boot backend.
class WebVoiceRecorder implements VoiceRecorder {
  html.MediaRecorder? _recorder;
  html.MediaStream? _stream;
  final List<html.Blob> _chunks = [];
  Completer<VoiceRecording?>? _stopCompleter;
  DateTime? _startedAt;
  String? _mimeType;
  String? _objectUrl;
  bool _isRecording = false;

  @override
  bool get isRecording => _isRecording;

  @override
  Future<bool> start() async {
    if (_isRecording) return true;
    final mediaDevices = html.window.navigator.mediaDevices;
    if (mediaDevices == null) {
      throw Exception('Trình duyệt không hỗ trợ ghi âm (MediaRecorder).');
    }

    final stream = await mediaDevices.getUserMedia({'audio': true});
    _stream = stream;
    _chunks.clear();
    try {
      final recorder = html.MediaRecorder(stream);
    _recorder = recorder;
    final declaredMime = recorder.mimeType?.trim() ?? '';
    _mimeType = declaredMime.isNotEmpty ? declaredMime : 'audio/webm';

    _stopCompleter = Completer<VoiceRecording?>();
    recorder.addEventListener('dataavailable', (event) {
      try {
        final data = (event as dynamic).data as html.Blob?;
        if (data != null && data.size > 0) {
          _chunks.add(data);
        }
      } catch (_) {
        // Bỏ qua chunk không đọc được.
      }
    });
    recorder.addEventListener('stop', (_) {
      _completeStop();
    });

    recorder.start();
    _startedAt = DateTime.now();
    _isRecording = true;
    return true;
    } catch (_) {
      // Audit: MediaRecorder khởi tạo/start lỗi sau khi getUserMedia thành công
      // phải dừng track ngay, tránh giữ micro âm thầm.
      _releaseStreamAndRecorder();
      _isRecording = false;
      rethrow;
    }
  }

  Future<void> _completeStop() async {
    final completer = _stopCompleter;
    if (completer == null || completer.isCompleted) return;
    try {
      final baseMime = (_mimeType ?? 'audio/webm')
          .split(';')
          .first
          .trim()
          .toLowerCase();
      final effectiveMime = baseMime.isEmpty ? 'audio/webm' : baseMime;
      final blob = html.Blob(_chunks, effectiveMime);
      final bytes = await _blobToBytes(blob);
      if (_objectUrl != null) {
        html.Url.revokeObjectUrl(_objectUrl!);
      }
      _objectUrl = html.Url.createObjectUrlFromBlob(blob);
      final seconds = _startedAt == null
          ? 0
          : DateTime.now().difference(_startedAt!).inSeconds;
      completer.complete(
        VoiceRecording(
          bytes: bytes,
          mimeType: effectiveMime,
          extension: _extensionForMimeType(effectiveMime),
          durationSeconds: seconds,
          objectUrl: _objectUrl,
        ),
      );
    } catch (_) {
      completer.complete(null);
    }
  }

  Future<Uint8List> _blobToBytes(html.Blob blob) {
    final completer = Completer<Uint8List>();
    final reader = html.FileReader();
    reader.onLoad.listen((_) {
      try {
        final result = reader.result;
        if (result is ByteBuffer) {
          completer.complete(Uint8List.fromList(result.asUint8List()));
        } else if (result is Uint8List) {
          completer.complete(result);
        } else {
          completer.complete(Uint8List(0));
        }
      } catch (error) {
        completer.completeError(error);
      }
    });
    reader.onError.listen((_) {
      completer.completeError(Exception('Không đọc được dữ liệu ghi âm.'));
    });
    reader.readAsArrayBuffer(blob);
    return completer.future;
  }

  @override
  Future<VoiceRecording?> stop() async {
    final recorder = _recorder;
    if (recorder == null && !_isRecording) {
      return null;
    }
    _isRecording = false;
    try {
      recorder?.stop();
    } catch (_) {
      // Recorder có thể đã tự dừng.
    }
    VoiceRecording? recording;
    final completer = _stopCompleter;
    if (completer != null && !completer.isCompleted) {
      try {
        recording = await completer.future
            .timeout(const Duration(seconds: 5), onTimeout: () => null);
      } catch (_) {
        recording = null;
      }
    }
    _releaseStreamAndRecorder();
    return recording;
  }

  void _releaseStreamAndRecorder() {
    try {
      _stream?.getTracks().forEach((track) => track.stop());
    } catch (_) {
      // Bỏ qua lỗi dừng track đã đóng.
    }
    _stream = null;
    _recorder = null;
    _stopCompleter = null;
  }

  @override
  void clear() {
    if (_objectUrl != null) {
      html.Url.revokeObjectUrl(_objectUrl!);
      _objectUrl = null;
    }
    _chunks.clear();
  }

  @override
  Future<void> dispose() async {
    if (_isRecording) {
      await stop();
    }
    _releaseStreamAndRecorder();
    clear();
  }
}

VoiceRecorder createVoiceRecorder() => WebVoiceRecorder();
