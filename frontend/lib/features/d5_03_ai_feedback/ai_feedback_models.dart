/// D5-03 · AI phân tích phản hồi & nguyên nhân gốc rễ (E11.1).
class FeedbackTopic {
  const FeedbackTopic({required this.id, required this.name, required this.active});

  factory FeedbackTopic.fromJson(Map<String, dynamic> json) => FeedbackTopic(
        id: json['id'] as String,
        name: json['name'] as String? ?? '',
        active: json['active'] as bool? ?? true,
      );

  final String id;
  final String name;
  final bool active;
}

class TopicStat {
  const TopicStat({
    required this.id,
    required this.name,
    required this.active,
    required this.count,
    required this.oneStar,
    this.share,
    required this.previousCount,
    this.change,
  });

  factory TopicStat.fromJson(Map<String, dynamic> json) => TopicStat(
        id: json['id'] as String,
        name: json['name'] as String? ?? '',
        active: json['active'] as bool? ?? true,
        count: (json['count'] as num?)?.toInt() ?? 0,
        oneStar: (json['oneStar'] as num?)?.toInt() ?? 0,
        share: (json['share'] as num?)?.toDouble(),
        previousCount: (json['previousCount'] as num?)?.toInt() ?? 0,
        change: (json['change'] as num?)?.toDouble(),
      );

  final String id;
  final String name;
  final bool active;
  final int count;
  final int oneStar;
  final double? share;
  final int previousCount;
  final double? change;
}

class TopicOverview {
  const TopicOverview({
    required this.negativeCount,
    required this.labeledCount,
    required this.unlabeledCount,
    required this.aiConfigured,
    required this.aiModel,
    required this.topics,
  });

  factory TopicOverview.fromJson(Map<String, dynamic> json) => TopicOverview(
        negativeCount: (json['negativeCount'] as num?)?.toInt() ?? 0,
        labeledCount: (json['labeledCount'] as num?)?.toInt() ?? 0,
        unlabeledCount: (json['unlabeledCount'] as num?)?.toInt() ?? 0,
        aiConfigured: json['aiConfigured'] as bool? ?? false,
        aiModel: json['aiModel'] as String? ?? '',
        topics: (json['topics'] as List<dynamic>? ?? const [])
            .map((e) => TopicStat.fromJson(e as Map<String, dynamic>))
            .toList(),
      );

  final int negativeCount;
  final int labeledCount;
  final int unlabeledCount;
  final bool aiConfigured;
  final String aiModel;
  final List<TopicStat> topics;
}

class TopicRef {
  const TopicRef({required this.id, required this.name, this.source, this.confidence});

  factory TopicRef.fromJson(Map<String, dynamic> json) => TopicRef(
        id: json['id'] as String,
        name: json['name'] as String? ?? '',
        source: json['source'] as String?,
        confidence: (json['confidence'] as num?)?.toDouble(),
      );

  final String id;
  final String name;
  final String? source;
  final double? confidence;
}

class NegativeFeedback {
  const NegativeFeedback({
    required this.id,
    required this.text,
    this.starRating,
    this.branchName,
    this.submittedAt,
    required this.topics,
  });

  factory NegativeFeedback.fromJson(Map<String, dynamic> json) => NegativeFeedback(
        id: json['id'] as String,
        text: json['text'] as String? ?? '',
        starRating: json['starRating'] as int?,
        branchName: json['branchName'] as String?,
        submittedAt: json['submittedAt'] == null ? null : DateTime.parse(json['submittedAt'] as String).toLocal(),
        topics: (json['topics'] as List<dynamic>? ?? const [])
            .map((e) => TopicRef.fromJson(e as Map<String, dynamic>))
            .toList(),
      );

  final String id;
  final String text;
  final int? starRating;
  final String? branchName;
  final DateTime? submittedAt;
  final List<TopicRef> topics;
}

class AnalyzeResult {
  const AnalyzeResult({required this.analyzed, required this.labeled, required this.remaining});

  factory AnalyzeResult.fromJson(Map<String, dynamic> json) => AnalyzeResult(
        analyzed: (json['analyzed'] as num?)?.toInt() ?? 0,
        labeled: (json['labeled'] as num?)?.toInt() ?? 0,
        remaining: (json['remaining'] as num?)?.toInt() ?? 0,
      );

  final int analyzed;
  final int labeled;
  final int remaining;
}

class RootCauseItem {
  const RootCauseItem({required this.topic, required this.cause, required this.evidenceCount, required this.recommendation});

  factory RootCauseItem.fromJson(Map<String, dynamic> json) => RootCauseItem(
        topic: json['topic'] as String? ?? '',
        cause: json['cause'] as String? ?? '',
        evidenceCount: (json['evidenceCount'] as num?)?.toInt() ?? 0,
        recommendation: json['recommendation'] as String? ?? '',
      );

  final String topic;
  final String cause;
  final int evidenceCount;
  final String recommendation;
}

class RootCauseReport {
  const RootCauseReport({
    required this.id,
    required this.period,
    required this.summary,
    required this.confidence,
    required this.complaintCount,
    required this.rootCauses,
    this.createdAt,
  });

  factory RootCauseReport.fromJson(Map<String, dynamic> json) {
    final details = json['details'] as Map<String, dynamic>? ?? const {};
    return RootCauseReport(
      id: json['id'] as String,
      period: json['period'] as String? ?? '',
      summary: json['summary'] as String? ?? '',
      confidence: json['confidence'] as String? ?? '',
      complaintCount: (details['complaintCount'] as num?)?.toInt() ?? 0,
      rootCauses: (details['rootCauses'] as List<dynamic>? ?? const [])
          .map((e) => RootCauseItem.fromJson(e as Map<String, dynamic>))
          .toList(),
      createdAt: json['createdAt'] == null ? null : DateTime.parse(json['createdAt'] as String).toLocal(),
    );
  }

  final String id;
  final String period;
  final String summary;
  final String confidence;
  final int complaintCount;
  final List<RootCauseItem> rootCauses;
  final DateTime? createdAt;
}

String confidenceLabel(String value) => switch (value) {
      'HIGH' => 'Tin cậy cao',
      'MEDIUM' => 'Tin cậy trung bình',
      'LOW' => 'Tin cậy thấp (ít dữ liệu)',
      _ => value,
    };

/// Tháng trước dạng YYYY-MM.
String previousMonth(DateTime now) {
  final d = DateTime(now.year, now.month - 1);
  return '${d.year}-${d.month.toString().padLeft(2, '0')}';
}
