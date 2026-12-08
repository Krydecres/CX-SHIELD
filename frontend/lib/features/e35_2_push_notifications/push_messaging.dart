import 'dart:async';

import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart';

import 'push_deep_link.dart';
import 'push_notification_api.dart';

/// E35.2 / X6-01 — nhận thông báo đẩy từ Firebase Cloud Messaging.
///
/// Chỉ chạy trên Android/iOS. Bản web và desktop bỏ qua hoàn toàn, nên build web
/// không cần cấu hình Firebase. Nếu máy thiếu Google Play services hoặc app chưa
/// có `google-services.json`, mọi lỗi đều bị nuốt: ứng dụng vẫn mở bình thường và
/// thông báo nằm lại trong hộp thư.
class PushMessaging {
  const PushMessaging._();

  static bool _started = false;

  /// Token FCM gần nhất. FCM chỉ cấp token một lần rồi giữ nguyên, nên phải nhớ
  /// lại: lần lấy đầu tiên xảy ra lúc mở app, khi người dùng **chưa** đăng nhập,
  /// và lệnh gọi API lúc đó thất bại. Sau khi đăng nhập, `PushDeviceRegistrar`
  /// đọc lại giá trị này để ghi token vào đúng dòng thiết bị.
  static String? _token;

  static String? get currentToken => _token;

  static bool get supported =>
      !kIsWeb &&
      (defaultTargetPlatform == TargetPlatform.android || defaultTargetPlatform == TargetPlatform.iOS);

  /// Khởi động FCM và nối deep link vào điều hướng của app.
  ///
  /// [openLink] nhận đường dẫn nội bộ (`/complaints/<id>`) để mở đúng màn hình.
  /// [onToken] nhận FCM token để ghi vào `push_devices`.
  static Future<void> start({
    required Future<void> Function(String path) openLink,
    required Future<void> Function(String token) onToken,
  }) async {
    if (!supported || _started) return;
    _started = true;
    try {
      await Firebase.initializeApp();
      final messaging = FirebaseMessaging.instance;
      // Android 13+ và iOS: xin quyền hiện thông báo.
      await messaging.requestPermission(alert: true, badge: true, sound: true);

      // `getToken()`/`onTokenRefresh` đã bị đánh dấu deprecated từ
      // firebase_messaging 17, nhưng cặp thay thế `register()`/`onRegistered`
      // trả về Firebase Installation ID (FID), không phải FCM registration
      // token. Backend gửi bằng `message.token` của FCM HTTP v1 nên vẫn phải
      // dùng registration token. Đổi sang FID sẽ làm hỏng việc gửi.
      // ignore: deprecated_member_use
      final token = await messaging.getToken();
      if (token != null && token.isNotEmpty) {
        _token = token;
        await onToken(token);
      }
      // ignore: deprecated_member_use
      messaging.onTokenRefresh.listen((refreshed) {
        if (refreshed.isEmpty) return;
        _token = refreshed;
        unawaited(onToken(refreshed));
      });

      // Bấm vào banner khi app đang chạy nền.
      FirebaseMessaging.onMessageOpenedApp.listen((message) {
        unawaited(_handle(message, openLink));
      });
      // Bấm vào banner khi app đã bị đóng hẳn.
      final initial = await messaging.getInitialMessage();
      if (initial != null) {
        await _handle(initial, openLink);
      }
    } catch (_) {
      // Thiếu cấu hình Firebase hoặc máy không có Google Play services.
      _started = false;
    }
  }

  /// Đọc deep link từ payload và mở màn hình tương ứng.
  static Future<void> _handle(RemoteMessage message, Future<void> Function(String path) openLink) async {
    final data = message.data;
    final item = PushNotificationItem(
      id: data['notificationId'] ?? '',
      title: message.notification?.title ?? data['title'] ?? '',
      body: message.notification?.body ?? data['body'] ?? '',
      category: data['category'] ?? 'COMPLAINT',
      priority: data['priority'] ?? 'NORMAL',
      deepLink: data['deepLink'],
      sourceType: data['sourceType'],
      sourceId: data['sourceId'],
    );
    final path = PushDeepLink.resolve(item);
    if (path != null) {
      await openLink(path);
    }
  }
}
