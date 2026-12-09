import 'dart:async';
import 'dart:convert';

import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';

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

  /// Trùng với kênh đã tạo trong `MainActivity.kt`. Dùng lại đúng hai kênh này
  /// thì thông báo hiện khi app đang mở có cùng âm thanh, rung và mức ưu tiên
  /// như khi app đã đóng.
  static const String urgentChannelId = 'cx_urgent';
  static const String defaultChannelId = 'cx_default';

  static final FlutterLocalNotificationsPlugin _local = FlutterLocalNotificationsPlugin();

  static bool _started = false;
  static bool _localReady = false;

  /// Token FCM gần nhất. FCM chỉ cấp token một lần rồi giữ nguyên, nên phải nhớ
  /// lại: lần lấy đầu tiên xảy ra lúc mở app, khi người dùng **chưa** đăng nhập,
  /// và lệnh gọi API lúc đó thất bại. Sau khi đăng nhập, `PushDeviceRegistrar`
  /// đọc lại giá trị này để ghi token vào đúng dòng thiết bị.
  static String? _token;

  /// Hàm điều hướng của app. Giữ lại ở mức static vì callback bấm thông báo được
  /// gọi từ ngoài vòng đời widget.
  static Future<void> Function(String path)? _openLink;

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
    _openLink = openLink;
    try {
      await Firebase.initializeApp();
      await _initLocalNotifications();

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

      // App đang mở trước màn hình: FCM **không** tự hiện banner, nó chỉ đẩy
      // vào đây. Phải tự dựng thông báo bằng plugin cục bộ, nếu không người
      // dùng đang thao tác trong app sẽ không biết có ca khẩn.
      FirebaseMessaging.onMessage.listen((message) {
        unawaited(_showForeground(message));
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
      // Bấm vào thông báo do chính app dựng (trường hợp app bị hệ thống thu hồi
      // sau khi đã hiện thông báo nền trước).
      final launch = await _local.getNotificationAppLaunchDetails();
      if (launch?.didNotificationLaunchApp ?? false) {
        _onLocalTap(launch!.notificationResponse);
      }
    } catch (_) {
      // Thiếu cấu hình Firebase hoặc máy không có Google Play services.
      _started = false;
    }
  }

  /// Icon nhỏ của thông báo. Plugin chỉ nhận resource trong `drawable`, không
  /// nhận `@mipmap/...`, nên phải có `res/drawable-*/ic_notification.png`.
  /// Dùng icon riêng thay vì icon ứng dụng vì Android vẽ icon nhỏ bằng kênh
  /// alpha — icon launcher sẽ thành một ô vuông trắng.
  static const String notificationIcon = 'ic_notification';

  /// Chuẩn bị kênh thông báo cục bộ. Chỉ cần một lần cho mỗi lần chạy app.
  static Future<void> _initLocalNotifications() async {
    if (_localReady) return;
    const android = AndroidInitializationSettings(notificationIcon);
    // Quyền đã xin qua FCM ở trên, không xin lại để tránh hai hộp thoại.
    const darwin = DarwinInitializationSettings(
      requestAlertPermission: false,
      requestBadgePermission: false,
      requestSoundPermission: false,
    );
    final ok = await _local.initialize(
      settings: const InitializationSettings(android: android, iOS: darwin),
      onDidReceiveNotificationResponse: _onLocalTap,
    );
    _localReady = ok ?? false;
  }

  /// Dựng banner khi app đang mở.
  ///
  /// Nội dung lấy từ `notification` của FCM, nhưng vẫn có phương án dự phòng đọc
  /// trong `data` vì backend gửi kèm cả hai.
  static Future<void> _showForeground(RemoteMessage message) async {
    if (!_localReady) return;

    final data = <String, String>{};
    message.data.forEach((key, value) {
      if (value != null) data[key] = value.toString();
    });

    final title = message.notification?.title ?? data['title'] ?? 'CX-SHIELD';
    final body = message.notification?.body ?? data['body'] ?? '';
    if (title.isEmpty && body.isEmpty) return;

    // Payload phải tự chứa đủ thông tin: khi người dùng bấm vào thông báo, app
    // chỉ nhận lại đúng chuỗi này, không có `RemoteMessage` nào kèm theo.
    data['title'] = title;
    data['body'] = body;

    final urgent = (data['priority'] ?? 'NORMAL').toUpperCase() == 'URGENT';
    final android = AndroidNotificationDetails(
      urgent ? urgentChannelId : defaultChannelId,
      urgent ? 'Thông báo khẩn' : 'Thông báo thường',
      channelDescription:
          urgent ? 'Góp ý dưới 4 sao và việc cần xử lý ngay' : 'Cập nhật chung về đánh giá và khiếu nại',
      importance: urgent ? Importance.max : Importance.defaultImportance,
      priority: urgent ? Priority.high : Priority.defaultPriority,
      playSound: true,
      enableVibration: urgent,
      enableLights: true,
      icon: notificationIcon,
      ticker: title,
      styleInformation: BigTextStyleInformation(body),
      category: AndroidNotificationCategory.message,
      visibility: NotificationVisibility.public,
    );
    const darwin = DarwinNotificationDetails(
      presentAlert: true,
      presentBadge: true,
      presentSound: true,
    );

    try {
      await _local.show(
        id: _notificationId(data['notificationId']),
        title: title,
        body: body,
        notificationDetails: NotificationDetails(android: android, iOS: darwin),
        payload: jsonEncode(data),
      );
    } catch (_) {
      // Máy chặn quyền thông báo: bỏ qua, thông báo vẫn nằm trong hộp thư.
    }
  }

  /// Mã thông báo dạng số nguyên, ổn định theo `notificationId`.
  ///
  /// Cùng một thông báo hiện lại sẽ ghi đè lên banner cũ thay vì xếp chồng.
  static int _notificationId(String? rawId) {
    if (rawId == null || rawId.isEmpty) {
      return DateTime.now().millisecondsSinceEpoch.remainder(100000);
    }
    var hash = 0;
    for (final unit in rawId.codeUnits) {
      hash = (hash * 31 + unit) & 0x7fffffff;
    }
    return hash;
  }

  /// Người dùng bấm vào thông báo do app tự dựng.
  static void _onLocalTap(NotificationResponse? response) {
    final path = pathFromPayload(response?.payload);
    final open = _openLink;
    if (path != null && open != null) {
      unawaited(open(path));
    }
  }

  /// Đường dẫn cần mở từ payload của thông báo cục bộ.
  ///
  /// Tách riêng khỏi callback để kiểm thử được: payload là thứ duy nhất còn lại
  /// khi người dùng bấm banner, nên nó cũng là bề mặt bị sửa để lừa app mở URL
  /// ngoài. Trả `null` với JSON hỏng hoặc đường dẫn không nằm trong danh sách
  /// cho phép của [PushDeepLink].
  static String? pathFromPayload(String? payload) {
    if (payload == null || payload.isEmpty) return null;

    Map<String, dynamic> data;
    try {
      final decoded = jsonDecode(payload);
      if (decoded is! Map<String, dynamic>) return null;
      data = decoded;
    } catch (_) {
      return null;
    }

    final item = PushNotificationItem(
      id: data['notificationId']?.toString() ?? '',
      title: data['title']?.toString() ?? '',
      body: data['body']?.toString() ?? '',
      category: data['category']?.toString() ?? 'COMPLAINT',
      priority: data['priority']?.toString() ?? 'NORMAL',
      deepLink: data['deepLink']?.toString(),
      sourceType: data['sourceType']?.toString(),
      sourceId: data['sourceId']?.toString(),
    );
    return PushDeepLink.resolve(item);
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
