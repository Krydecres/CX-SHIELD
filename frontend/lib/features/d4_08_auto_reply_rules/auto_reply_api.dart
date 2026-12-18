import '../../core/api/api_client.dart';

/// SCRUM-292 (E12.3 / D4-08): API & mô hình quy tắc tự động phản hồi đánh giá 5 sao không lời nhắn.
class AutoReplyRule {
  const AutoReplyRule({
    this.id,
    required this.businessId,
    this.branchId,
    required this.enabled,
    this.targetRating = 5,
    this.ratingOnly = true,
    this.minDelayMinutes = 15,
    this.maxDelayMinutes = 30,
    this.templateIds = const [],
    this.updatedAt,
  });

  factory AutoReplyRule.fromJson(Map<String, dynamic> json) => AutoReplyRule(
    id: json['id'] as String?,
    businessId: json['businessId'] as String? ?? '',
    branchId: json['branchId'] as String?,
    enabled: json['enabled'] == true,
    targetRating: (json['targetRating'] as num?)?.toInt() ?? 5,
    ratingOnly: json['ratingOnly'] != false,
    minDelayMinutes: (json['minDelayMinutes'] as num?)?.toInt() ?? 15,
    maxDelayMinutes: (json['maxDelayMinutes'] as num?)?.toInt() ?? 30,
    templateIds: (json['templateIds'] as List<dynamic>? ?? const []).map((e) => e.toString()).toList(),
    updatedAt: json['updatedAt'] is String ? DateTime.tryParse(json['updatedAt'] as String)?.toLocal() : null,
  );

  final String? id;
  final String businessId;
  final String? branchId;
  final bool enabled;
  final int targetRating;
  final bool ratingOnly;
  final int minDelayMinutes;
  final int maxDelayMinutes;
  final List<String> templateIds;
  final DateTime? updatedAt;
}

class AutoReplyTemplate {
  const AutoReplyTemplate({required this.id, required this.content, required this.usage});

  factory AutoReplyTemplate.fromJson(Map<String, dynamic> json) => AutoReplyTemplate(
    id: json['id'] as String? ?? '',
    content: json['content'] as String? ?? '',
    usage: json['usage'] as String? ?? 'THANK_YOU',
  );

  final String id;
  final String content;
  final String usage;
}

class AutoReplyRunItem {
  const AutoReplyRunItem({
    required this.reviewId,
    required this.reviewerName,
    required this.chosenReply,
    required this.delayMinutes,
    required this.status,
  });

  factory AutoReplyRunItem.fromJson(Map<String, dynamic> json) => AutoReplyRunItem(
    reviewId: json['reviewId'] as String? ?? '',
    reviewerName: json['reviewerName'] as String? ?? 'Khách hàng',
    chosenReply: json['chosenReply'] as String? ?? '',
    delayMinutes: (json['delayMinutes'] as num?)?.toInt() ?? 15,
    status: json['status'] as String? ?? 'SCHEDULED',
  );

  final String reviewId;
  final String reviewerName;
  final String chosenReply;
  final int delayMinutes;
  final String status;
}

class AutoReplyRunSummary {
  const AutoReplyRunSummary({
    required this.scanned,
    required this.eligible,
    required this.scheduled,
    required this.replied,
    required this.items,
  });

  factory AutoReplyRunSummary.fromJson(Map<String, dynamic> json) => AutoReplyRunSummary(
    scanned: (json['scanned'] as num?)?.toInt() ?? 0,
    eligible: (json['eligible'] as num?)?.toInt() ?? 0,
    scheduled: (json['scheduled'] as num?)?.toInt() ?? 0,
    replied: (json['replied'] as num?)?.toInt() ?? 0,
    items: (json['items'] as List<dynamic>? ?? const [])
        .whereType<Map<String, dynamic>>()
        .map(AutoReplyRunItem.fromJson)
        .toList(),
  );

  final int scanned;
  final int eligible;
  final int scheduled;
  final int replied;
  final List<AutoReplyRunItem> items;
}

class AutoReplyApi {
  AutoReplyApi(this._api);

  final ApiClient _api;

  static dynamic _unwrap(dynamic raw) =>
      (raw is Map<String, dynamic> && raw['data'] != null) ? raw['data'] : raw;

  Future<AutoReplyRule> getRule(String businessId, {String? branchId}) async {
    final path = Uri(
      path: '/businesses/$businessId/auto-reply-rules',
      queryParameters: {if (branchId != null && branchId.isNotEmpty) 'branchId': branchId},
    ).toString();
    return AutoReplyRule.fromJson(_unwrap(await _api.get(path)) as Map<String, dynamic>);
  }

  Future<AutoReplyRule> saveRule(
    String businessId, {
    String? branchId,
    required bool enabled,
    required int minDelayMinutes,
    required int maxDelayMinutes,
    required List<String> templateIds,
  }) async {
    final path = Uri(
      path: '/businesses/$businessId/auto-reply-rules',
      queryParameters: {if (branchId != null && branchId.isNotEmpty) 'branchId': branchId},
    ).toString();
    final raw = await _api.put(path, {
      'enabled': enabled,
      'minDelayMinutes': minDelayMinutes,
      'maxDelayMinutes': maxDelayMinutes,
      'templateIds': templateIds,
    });
    return AutoReplyRule.fromJson(_unwrap(raw) as Map<String, dynamic>);
  }

  Future<List<AutoReplyTemplate>> listTemplates(String businessId) async {
    final raw = _unwrap(await _api.get('/businesses/$businessId/auto-reply-rules/templates'));
    return (raw as List<dynamic>? ?? const [])
        .whereType<Map<String, dynamic>>()
        .map(AutoReplyTemplate.fromJson)
        .toList();
  }

  Future<AutoReplyRunSummary> run(String businessId, {String? branchId, bool dryRun = true}) async {
    final path = Uri(
      path: '/businesses/$businessId/auto-reply-rules/run',
      queryParameters: {
        if (branchId != null && branchId.isNotEmpty) 'branchId': branchId,
        'dryRun': '$dryRun',
      },
    ).toString();
    final raw = _unwrap(await _api.post(path, const {}));
    return AutoReplyRunSummary.fromJson(raw as Map<String, dynamic>);
  }
}
