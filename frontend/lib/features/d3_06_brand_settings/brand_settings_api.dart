import 'dart:typed_data';

import 'package:supabase_flutter/supabase_flutter.dart';

import '../../core/api/api_client.dart';
import '../../core/config/app_config.dart';
import 'brand_settings_models.dart';

class BrandSettingsApi {
  BrandSettingsApi(this._api);

  final ApiClient _api;

  Future<BrandSettingsModel> getBrandSettings(String businessId) async {
    final data = await _api.get('/api/v1/businesses/$businessId/brand-settings') as Map<String, dynamic>;
    return BrandSettingsModel.fromJson(data);
  }

  Future<BrandSettingsModel> updateBrandSettings({
    required String businessId,
    String? logoUrl,
    required String primaryColor,
    String? thankYouMessage,
  }) async {
    final data = await _api.put('/api/v1/businesses/$businessId/brand-settings', {
      'logoUrl': logoUrl,
      'primaryColor': primaryColor,
      'thankYouMessage': thankYouMessage,
    }) as Map<String, dynamic>;
    return BrandSettingsModel.fromJson(data);
  }

  /// Tải logo lên Supabase Storage vào thư mục riêng của người dùng, trả về URL công khai.
  Future<String> uploadLogo({
    required Uint8List bytes,
    required String extension,
    required String contentType,
  }) async {
    final client = Supabase.instance.client;
    final userId = client.auth.currentUser?.id;
    if (userId == null) {
      throw const StorageException('Phiên đăng nhập đã hết hạn.');
    }
    final path = '$userId/logo-${DateTime.now().millisecondsSinceEpoch}.$extension';
    final bucket = client.storage.from(AppConfig.logoBucket);
    await bucket.uploadBinary(path, bytes, fileOptions: FileOptions(contentType: contentType, upsert: true));
    return bucket.getPublicUrl(path);
  }
}
