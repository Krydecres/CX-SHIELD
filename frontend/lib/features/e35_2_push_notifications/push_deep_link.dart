import 'push_notification_api.dart';

/// E35.2 / X6-01 — biến nội dung một thông báo thành đường dẫn nội bộ.
///
/// Chỉ chấp nhận đường dẫn trong ứng dụng. Một thông báo bị sửa để trỏ ra ngoài
/// (`https://…`, `//host`, `javascript:`) sẽ bị bỏ qua — deep link đến từ dữ liệu,
/// không được tin tuyệt đối.
class PushDeepLink {
  const PushDeepLink._();

  /// Các tiền tố màn hình được phép mở từ thông báo.
  static const List<String> allowedPrefixes = [
    '/complaints/',
    '/reviews',
    '/today',
    '/dashboard',
    '/alerts',
    '/notifications',
  ];

  /// Đường dẫn để `context.go` sau khi bấm thông báo, hoặc `null` nếu không mở được.
  static String? resolve(PushNotificationItem item) {
    final direct = _sanitize(item.deepLink);
    if (direct != null) return direct;

    // Không có deep link: suy ra từ nguồn.
    final sourceType = item.sourceType?.toUpperCase();
    final sourceId = item.sourceId;
    if (sourceId != null && sourceId.isNotEmpty) {
      if (sourceType == 'COMPLAINT' || sourceType == 'ALERT') return '/complaints/$sourceId';
      if (sourceType == 'REVIEW') return '/reviews';
    }
    return null;
  }

  static String? _sanitize(String? raw) {
    if (raw == null) return null;
    final path = raw.trim();
    if (path.isEmpty) return null;
    // Phải là đường dẫn tuyệt đối nội bộ, không phải URL ra ngoài.
    if (!path.startsWith('/') || path.startsWith('//')) return null;
    if (path.contains('://') || path.toLowerCase().startsWith('/javascript')) return null;
    final base = path.split('?').first;
    final allowed = allowedPrefixes.any(
      (prefix) => prefix.endsWith('/') ? base.startsWith(prefix) : base == prefix || base.startsWith('$prefix/'),
    );
    return allowed ? path : null;
  }
}
