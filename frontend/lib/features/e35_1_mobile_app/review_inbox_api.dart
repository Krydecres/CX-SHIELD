import '../../core/api/api_client.dart';

/// Một đánh giá Google trên bản di động (mặt di động của D4-07).
class GoogleReview {
  const GoogleReview({
    required this.id,
    required this.author,
    required this.rating,
    required this.content,
    this.reviewTime,
    this.replied = false,
    this.replyContent,
    this.repliedAt,
    this.replySyncStatus,
  });

  factory GoogleReview.fromJson(Map<String, dynamic> json) => GoogleReview(
    id: json['id'] as String? ?? '',
    author: (json['author'] as String?)?.trim().isNotEmpty == true
        ? json['author'] as String
        : 'Khách hàng Google',
    rating: (json['rating'] as num?)?.toInt() ?? 0,
    content: json['content'] as String? ?? '',
    reviewTime: _date(json['reviewTime']),
    replied: json['replied'] == true,
    replyContent: json['replyContent'] as String?,
    repliedAt: _date(json['repliedAt']),
    // SCRUM-156 (E12.2): SYNCED = đã đăng lên Google, QUEUED_LOCAL = chờ đồng bộ.
    replySyncStatus: json['replySyncStatus'] as String?,
  );

  final String id;
  final String author;
  final int rating;
  final String content;
  final DateTime? reviewTime;
  final bool replied;
  final String? replyContent;
  final DateTime? repliedAt;
  final String? replySyncStatus;
}

/// Kết quả một lần tải hộp thư. [available] = false khi migration E12.1 chưa
/// được áp dụng nên chưa có bảng google_reviews.
class ReviewInbox {
  const ReviewInbox({required this.available, required this.total, required this.items});

  factory ReviewInbox.fromJson(Map<String, dynamic> json) => ReviewInbox(
    available: json['available'] == true,
    total: (json['total'] as num?)?.toInt() ?? 0,
    items: (json['items'] as List<dynamic>? ?? const [])
        .map((item) => GoogleReview.fromJson(item as Map<String, dynamic>))
        .toList(),
  );

  final bool available;
  final int total;
  final List<GoogleReview> items;

  int get waitingCount => items.where((item) => !item.replied).length;
}

class ReviewTemplate {
  const ReviewTemplate({required this.id, required this.content, this.shared = false});

  factory ReviewTemplate.fromJson(Map<String, dynamic> json) =>
      ReviewTemplate(
        id: json['id'] as String? ?? '',
        content: json['content'] as String? ?? '',
        shared: json['shared'] as bool? ?? false,
      );

  final String id;
  final String content;

  /// Mẫu chung của hệ thống: dùng được nhưng không sửa hay xoá được.
  final bool shared;
}

/// SCRUM-155 (E12.1): kết quả một lượt đồng bộ đánh giá về hộp thư.
/// [mode] = GOOGLE_API khi đồng bộ thành công từ Google, NOT_CONFIGURED khi chưa cấu
/// hình OAuth GBP, GOOGLE_ERROR khi Google gọi lỗi, UNAVAILABLE khi hộp thư chưa sẵn sàng.
/// SCRUM-605: backend không còn trả dữ liệu mẫu bịa sẵn ở bất kỳ mode nào.
class ReviewSyncResult {
  const ReviewSyncResult({
    this.branchId,
    this.mode = '',
    this.imported = 0,
    this.skipped = 0,
    this.total = 0,
  });

  factory ReviewSyncResult.fromJson(Map<String, dynamic> json) => ReviewSyncResult(
        branchId: json['branchId'] as String?,
        mode: json['mode'] as String? ?? '',
        imported: (json['imported'] as num?)?.toInt() ?? 0,
        skipped: (json['skipped'] as num?)?.toInt() ?? 0,
        total: (json['total'] as num?)?.toInt() ?? 0,
      );

  final String? branchId;
  final String mode;
  final int imported;
  final int skipped;
  final int total;
}

class ReviewInboxApi {
  ReviewInboxApi(this.client);

  final ApiClient client;

  static dynamic _unwrap(dynamic json) {
    if (json is Map<String, dynamic> && json['data'] != null) return json['data'];
    return json;
  }

  Future<ReviewInbox> list(String branchId, {String? status}) async {
    final query = {
      'branchId': branchId,
      if (status != null && status.isNotEmpty) 'status': status,
    };
    final path = Uri(path: '/reviews', queryParameters: query).toString();
    return ReviewInbox.fromJson(_unwrap(await client.get(path)) as Map<String, dynamic>);
  }

  Future<List<ReviewTemplate>> templates(String branchId) async {
    final path = Uri(path: '/reviews/templates', queryParameters: {'branchId': branchId}).toString();
    final data = _unwrap(await client.get(path));
    return (data as List<dynamic>? ?? const [])
        .map((item) => ReviewTemplate.fromJson(item as Map<String, dynamic>))
        .toList();
  }

  Future<GoogleReview> reply(String branchId, String reviewId, String content) async {
    final path = Uri(
      path: '/reviews/$reviewId/reply',
      queryParameters: {'branchId': branchId},
    ).toString();
    return GoogleReview.fromJson(
      _unwrap(await client.post(path, {'content': content})) as Map<String, dynamic>,
    );
  }

  /// SCRUM-155 (E12.1): đồng bộ đánh giá Google về hộp thư của chi nhánh.
  Future<ReviewSyncResult> sync(String branchId) async {
    final path = Uri(path: '/reviews/sync', queryParameters: {'branchId': branchId}).toString();
    return ReviewSyncResult.fromJson(_unwrap(await client.post(path, const {})) as Map<String, dynamic>);
  }

  /// SCRUM-156 (E12.2): tạo mẫu trả lời chuẩn hóa mới.
  Future<ReviewTemplate> createTemplate(String branchId, String content) async {
    final path = Uri(path: '/reviews/templates', queryParameters: {'branchId': branchId}).toString();
    return ReviewTemplate.fromJson(
      _unwrap(await client.post(path, {'content': content})) as Map<String, dynamic>,
    );
  }

  /// SCRUM-156 (E12.2): sửa nội dung một mẫu trả lời.
  Future<ReviewTemplate> updateTemplate(String branchId, String templateId, String content) async {
    final path = Uri(
      path: '/reviews/templates/$templateId',
      queryParameters: {'branchId': branchId},
    ).toString();
    return ReviewTemplate.fromJson(
      _unwrap(await client.put(path, {'content': content})) as Map<String, dynamic>,
    );
  }

  /// SCRUM-156 (E12.2): xóa một mẫu trả lời.
  Future<void> deleteTemplate(String branchId, String templateId) async {
    final path = Uri(
      path: '/reviews/templates/$templateId',
      queryParameters: {'branchId': branchId},
    ).toString();
    await client.delete(path);
  }
}

DateTime? _date(dynamic value) =>
    value is String && value.isNotEmpty ? DateTime.tryParse(value)?.toLocal() : null;
