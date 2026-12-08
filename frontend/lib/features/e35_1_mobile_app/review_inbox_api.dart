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
  );

  final String id;
  final String author;
  final int rating;
  final String content;
  final DateTime? reviewTime;
  final bool replied;
  final String? replyContent;
  final DateTime? repliedAt;
}

/// Kết quả một lần tải hộp thư. [available] = false khi E12.1 chưa triển khai
/// nên chưa có bảng google_reviews.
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
  const ReviewTemplate({required this.id, required this.content});

  factory ReviewTemplate.fromJson(Map<String, dynamic> json) =>
      ReviewTemplate(id: json['id'] as String? ?? '', content: json['content'] as String? ?? '');

  final String id;
  final String content;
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
}

DateTime? _date(dynamic value) =>
    value is String && value.isNotEmpty ? DateTime.tryParse(value)?.toLocal() : null;
