import 'dart:math';

import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'push_device_api.dart';

/// E35.1 / SCRUM-475 — đăng ký thiết bị di động với backend.
///
/// Mã cài đặt (install id) được sinh một lần cho mỗi lần cài app và lưu cục bộ,
/// nên đăng nhập lại trên cùng máy chỉ cập nhật đúng dòng cũ thay vì tạo thêm.
/// Push token FCM/APNs do E35.2 cấp sau và được ghi vào cùng dòng đó.
class PushDeviceRegistrar {
  PushDeviceRegistrar(this.api);

  final PushDeviceApi api;

  static const installIdKey = 'cxshield.mobile.install_id';

  /// Giữ đồng bộ với `version:` trong pubspec.yaml.
  static const appVersion = '0.1.0';

  String? _deviceId;
  bool _registered = false;

  /// Chỉ Android/iOS mới đăng ký thiết bị; bản web và desktop dùng menu thường.
  static bool get isMobilePlatform =>
      !kIsWeb &&
      (defaultTargetPlatform == TargetPlatform.android ||
          defaultTargetPlatform == TargetPlatform.iOS);

  static String platformName() => switch (defaultTargetPlatform) {
    TargetPlatform.android => 'ANDROID',
    TargetPlatform.iOS => 'IOS',
    _ => 'WEB',
  };

  Future<String> installId() async {
    final cached = _deviceId;
    if (cached != null) return cached;
    final prefs = await SharedPreferences.getInstance();
    var id = prefs.getString(installIdKey);
    if (id == null || id.isEmpty) {
      id = newInstallId();
      await prefs.setString(installIdKey, id);
    }
    _deviceId = id;
    return id;
  }

  /// Gọi sau khi đăng nhập xong; lỗi mạng không được chặn luồng đăng nhập.
  Future<void> registerCurrentDevice() async {
    if (!isMobilePlatform || _registered) return;
    try {
      await api.register(
        deviceId: await installId(),
        platform: platformName(),
        appVersion: appVersion,
      );
      _registered = true;
    } catch (_) {
      // Thiết bị chỉ phục vụ thông báo đẩy (E35.2); bỏ qua khi backend chưa sẵn sàng.
    }
  }

  /// Gọi khi đăng xuất để thiết bị không tiếp tục nhận thông báo của tài khoản cũ.
  Future<void> revokeCurrentDevice() async {
    if (!isMobilePlatform || !_registered) return;
    _registered = false;
    try {
      await api.revoke(await installId());
    } catch (_) {
      // Bỏ qua: lần đăng nhập sau sẽ đăng ký lại.
    }
  }

  @visibleForTesting
  static String newInstallId() {
    final random = Random.secure();
    final bytes = List<int>.generate(16, (_) => random.nextInt(256));
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    final hex = bytes.map((b) => b.toRadixString(16).padLeft(2, '0')).join();
    return '${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-'
        '${hex.substring(16, 20)}-${hex.substring(20)}';
  }
}
