export 'voice_audio_player_stub.dart'
    if (dart.library.html) 'voice_audio_player_web.dart';

import '../constants/api_constants.dart';

/// Giải quyết URL bản ghi âm: URL tuyệt đối giữ nguyên; URL tương đối
/// (`/uploads/voices/...`) ghép với origin của backend — tức [ApiConstants.baseUrl]
/// sau khi bỏ hậu tố `/api/v1` để tránh trùng `/api/v1/uploads/...`.
String resolveVoiceRecordUrl(String? url) {
  final trimmed = url?.trim() ?? '';
  if (trimmed.isEmpty) return '';
  if (trimmed.startsWith('http://') || trimmed.startsWith('https://')) {
    return trimmed;
  }
  var base = ApiConstants.baseUrl.trim();
  if (base.endsWith('/api/v1')) {
    base = base.substring(0, base.length - '/api/v1'.length);
  }
  while (base.endsWith('/')) {
    base = base.substring(0, base.length - 1);
  }
  final path = trimmed.startsWith('/') ? trimmed : '/$trimmed';
  return '$base$path';
}
