import '../../core/api/api_client.dart';

/// E35.2 / X6-01 — một thông báo đẩy trong hộp thư.
class PushNotificationItem {
  const PushNotificationItem({
    required this.id,
    required this.title,
    required this.body,
    this.category = 'COMPLAINT',
    this.priority = 'NORMAL',
    this.deepLink,
    this.sourceType,
    this.sourceId,
    this.read = false,
    this.createdAt,
    this.readAt,
  });

  factory PushNotificationItem.fromJson(Map<String, dynamic> json) => PushNotificationItem(
    id: json['id'] as String? ?? '',
    title: json['title'] as String? ?? '',
    body: json['body'] as String? ?? '',
    category: json['category'] as String? ?? 'COMPLAINT',
    priority: json['priority'] as String? ?? 'NORMAL',
    deepLink: json['deepLink'] as String?,
    sourceType: json['sourceType'] as String?,
    sourceId: json['sourceId'] as String?,
    read: json['read'] == true,
    createdAt: _date(json['createdAt']),
    readAt: _date(json['readAt']),
  );

  final String id;
  final String title;
  final String body;
  final String category;
  final String priority;
  final String? deepLink;
  final String? sourceType;
  final String? sourceId;
  final bool read;
  final DateTime? createdAt;
  final DateTime? readAt;

  /// Ca khẩn: rung chuông riêng và được đẩy xuyên chế độ im lặng.
  bool get urgent => priority.toUpperCase() == 'URGENT';

  PushNotificationItem copyWith({bool? read, DateTime? readAt}) => PushNotificationItem(
    id: id,
    title: title,
    body: body,
    category: category,
    priority: priority,
    deepLink: deepLink,
    sourceType: sourceType,
    sourceId: sourceId,
    read: read ?? this.read,
    createdAt: createdAt,
    readAt: readAt ?? this.readAt,
  );

  static DateTime? _date(Object? value) => value is String ? DateTime.tryParse(value)?.toLocal() : null;
}

/// Kết quả một lần tải hộp thư.
class PushInbox {
  const PushInbox({
    required this.items,
    this.unread = 0,
    this.total = 0,
    this.pushEnabled = false,
  });

  factory PushInbox.fromJson(Map<String, dynamic> json) => PushInbox(
    items: (json['items'] as List<dynamic>? ?? const [])
        .whereType<Map<String, dynamic>>()
        .map(PushNotificationItem.fromJson)
        .toList(),
    unread: (json['unread'] as num?)?.toInt() ?? 0,
    total: (json['total'] as num?)?.toInt() ?? 0,
    pushEnabled: json['pushEnabled'] == true,
  );

  final List<PushNotificationItem> items;
  final int unread;
  final int total;

  /// Backend đã cấu hình FCM chưa. Chưa cấu hình thì thông báo chỉ nằm trong hộp thư.
  final bool pushEnabled;
}

/// E35.2 — gọi API hộp thư thông báo đẩy.
class PushNotificationApi {
  PushNotificationApi(this.client);

  final ApiClient client;

  static dynamic _unwrap(dynamic json) {
    if (json is Map<String, dynamic> && json['data'] != null) return json['data'];
    return json;
  }

  Future<PushInbox> inbox({String? filter, int? limit}) async {
    final query = <String, String>{
      if (filter != null && filter.isNotEmpty && filter != 'all') 'filter': filter,
      if (limit != null) 'limit': '$limit',
    };
    final path = Uri(path: '/push/notifications', queryParameters: query).toString();
    final data = _unwrap(await client.get(path));
    return PushInbox.fromJson(data as Map<String, dynamic>? ?? const {});
  }

  Future<int> unreadCount() async {
    final data = _unwrap(await client.get('/push/notifications/unread-count'));
    return (data is Map<String, dynamic> ? (data['unread'] as num?)?.toInt() : null) ?? 0;
  }

  Future<PushNotificationItem> markRead(String id) async {
    final data = _unwrap(await client.post('/push/notifications/$id/read', const {}));
    return PushNotificationItem.fromJson(data as Map<String, dynamic>);
  }

  Future<int> markAllRead() async {
    final data = _unwrap(await client.post('/push/notifications/read-all', const {}));
    return (data is Map<String, dynamic> ? (data['changed'] as num?)?.toInt() : null) ?? 0;
  }

  /// Xoá một thông báo khỏi hộp thư của người đang đăng nhập.
  Future<void> delete(String id) => client.delete('/push/notifications/$id');

  /// Gửi thông báo từ màn quản trị (chủ cơ sở / quản lý chi nhánh).
  Future<List<PushNotificationItem>> create({
    required String businessId,
    String? branchId,
    String? userId,
    String category = 'COMPLAINT',
    String priority = 'NORMAL',
    required String title,
    required String body,
    String? deepLink,
    String? sourceType,
    String? sourceId,
  }) async {
    final data = _unwrap(
      await client.post('/push/notifications', {
        'businessId': businessId,
        'branchId': ?branchId,
        'userId': ?userId,
        'category': category,
        'priority': priority,
        'title': title,
        'body': body,
        'deepLink': ?deepLink,
        'sourceType': ?sourceType,
        'sourceId': ?sourceId,
      }),
    );
    return (data as List<dynamic>? ?? const [])
        .whereType<Map<String, dynamic>>()
        .map(PushNotificationItem.fromJson)
        .toList();
  }
}
