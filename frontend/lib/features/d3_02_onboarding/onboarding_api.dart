import 'dart:typed_data';

import '../../core/api/api_client.dart';

class OnboardingApi {
  OnboardingApi(this._api);

  final ApiClient _api;

  /// Tải logo lên backend (lưu trong CSDL), trả về URL công khai.
  Future<String> uploadLogo({required Uint8List bytes, required String extension, required String contentType}) {
    return _api.uploadFile(
      bytes: bytes,
      fileName: 'logo-${DateTime.now().millisecondsSinceEpoch}.$extension',
      contentType: contentType,
    );
  }

  Future<void> submit({
    required String brandName,
    required String branchName,
    required String industry,
    required String phone,
    required String primaryColor,
    String? logoUrl,
  }) async {
    await _api.post('/onboarding', {
      'brandName': brandName,
      'branchName': branchName,
      'industry': industry,
      'phone': phone.isEmpty ? null : phone,
      'primaryColor': primaryColor,
      'logoUrl': logoUrl,
    });
  }
}
