import 'dart:typed_data';

import '../../core/api/api_client.dart';
import 'brand_settings_models.dart';

class BrandSettingsApi {
  BrandSettingsApi(this._api);

  final ApiClient _api;

  Future<BrandSettingsModel> getBrandSettings(String businessId) async {
    final data = await _api.get('/businesses/$businessId/brand-settings') as Map<String, dynamic>;
    return BrandSettingsModel.fromJson(data);
  }

  Future<BrandSettingsModel> updateBrandSettings({
    required String businessId,
    String? logoUrl,
    required String primaryColor,
    String? thankYouMessage,
  }) async {
    final data = await _api.put('/businesses/$businessId/brand-settings', {
      'logoUrl': logoUrl,
      'primaryColor': primaryColor,
      'thankYouMessage': thankYouMessage,
    }) as Map<String, dynamic>;
    return BrandSettingsModel.fromJson(data);
  }

  /// Tải logo lên backend (lưu trong CSDL), trả về URL công khai.
  Future<String> uploadLogo({
    required Uint8List bytes,
    required String extension,
    required String contentType,
  }) {
    return _api.uploadFile(
      bytes: bytes,
      fileName: 'logo-${DateTime.now().millisecondsSinceEpoch}.$extension',
      contentType: contentType,
    );
  }
}
