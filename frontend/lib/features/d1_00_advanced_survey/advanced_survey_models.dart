class SurveyTemplate {
  const SurveyTemplate({
    required this.id,
    required this.name,
    required this.displayName,
    this.industry,
    this.system = false,
    this.active = true,
  });

  final String id;
  final String name;
  final String displayName;
  final String? industry;
  final bool system;
  final bool active;

  factory SurveyTemplate.fromJson(Map<String, dynamic> json) {
    return SurveyTemplate(
      id: json['id'] as String,
      name: json['name'] as String,
      displayName: json['displayName'] as String? ?? json['name'] as String,
      industry: json['industry'] as String?,
      system: json['system'] as bool? ?? false,
      active: json['active'] as bool? ?? true,
    );
  }
}

class SurveyQuestion {
  const SurveyQuestion({
    required this.id,
    required this.position,
    required this.type,
    required this.name,
    this.label,
    this.options = const [],
    this.required = false,
    this.active = true,
  });

  final String id;
  final int position;
  final String type;
  final String name;
  final String? label;
  final List<String> options;
  final bool required;
  final bool active;

  factory SurveyQuestion.fromJson(Map<String, dynamic> json) {
    return SurveyQuestion(
      id: json['id'] as String,
      position: (json['position'] as num?)?.toInt() ?? 0,
      type: json['type'] as String? ?? 'TEXT',
      name: json['name'] as String,
      label: json['label'] as String?,
      options: (json['options'] as List<dynamic>? ?? const [])
          .map((e) => e.toString())
          .toList(),
      required: json['required'] as bool? ?? false,
      active: json['active'] as bool? ?? true,
    );
  }
}

class SurveyTemplateDetail {
  const SurveyTemplateDetail({required this.template, required this.questions});

  final SurveyTemplate template;
  final List<SurveyQuestion> questions;

  factory SurveyTemplateDetail.fromJson(Map<String, dynamic> json) {
    return SurveyTemplateDetail(
      template: SurveyTemplate.fromJson(json['template'] as Map<String, dynamic>),
      questions: (json['questions'] as List<dynamic>? ?? const [])
          .map((e) => SurveyQuestion.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }
}

class NpsGroupCount {
  const NpsGroupCount({required this.group, required this.count});

  final String group;
  final int count;

  factory NpsGroupCount.fromJson(Map<String, dynamic> json) {
    return NpsGroupCount(
      group: json['group'] as String? ?? '',
      count: (json['count'] as num?)?.toInt() ?? 0,
    );
  }
}

class NpsSummary {
  const NpsSummary({
    this.total = 0,
    this.promoters = 0,
    this.passives = 0,
    this.detractors = 0,
    this.score = 0,
    this.groups = const [],
  });

  final int total;
  final int promoters;
  final int passives;
  final int detractors;
  final double score;
  final List<NpsGroupCount> groups;

  factory NpsSummary.fromJson(Map<String, dynamic>? json) {
    if (json == null) return const NpsSummary();
    return NpsSummary(
      total: (json['total'] as num?)?.toInt() ?? 0,
      promoters: (json['promoters'] as num?)?.toInt() ?? 0,
      passives: (json['passives'] as num?)?.toInt() ?? 0,
      detractors: (json['detractors'] as num?)?.toInt() ?? 0,
      score: (json['score'] as num?)?.toDouble() ?? 0,
      groups: (json['groups'] as List<dynamic>? ?? const [])
          .map((e) => NpsGroupCount.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }
}

class NpsBreakdown {
  const NpsBreakdown({required this.key, required this.total, required this.score});

  final String key;
  final int total;
  final double score;

  factory NpsBreakdown.fromJson(Map<String, dynamic> json) {
    return NpsBreakdown(
      key: json['key'] as String? ?? '',
      total: (json['total'] as num?)?.toInt() ?? 0,
      score: (json['score'] as num?)?.toDouble() ?? 0,
    );
  }
}

class NpsAnalytics {
  const NpsAnalytics({required this.overall, required this.breakdowns});

  final NpsSummary overall;
  final List<NpsBreakdown> breakdowns;

  factory NpsAnalytics.fromJson(Map<String, dynamic> json) {
    return NpsAnalytics(
      overall: NpsSummary.fromJson(json['overall'] as Map<String, dynamic>?),
      breakdowns: (json['breakdowns'] as List<dynamic>? ?? const [])
          .map((e) => NpsBreakdown.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }
}

class AbTest {
  const AbTest({required this.id, required this.name, required this.status});

  final String id;
  final String name;
  final String status;

  factory AbTest.fromJson(Map<String, dynamic> json) {
    return AbTest(
      id: json['id'] as String,
      name: json['name'] as String,
      status: json['status'] as String? ?? 'DRAFT',
    );
  }
}

class AbVariant {
  const AbVariant({
    required this.id,
    required this.label,
    required this.name,
    this.title,
    this.trafficPercent = 50,
  });

  final String id;
  final String label;
  final String name;
  final String? title;
  final int trafficPercent;

  factory AbVariant.fromJson(Map<String, dynamic> json) {
    return AbVariant(
      id: json['id'] as String,
      label: json['label'] as String,
      name: json['name'] as String,
      title: json['title'] as String?,
      trafficPercent: (json['trafficPercent'] as num?)?.toInt() ?? 50,
    );
  }
}

class VariantMetrics {
  const VariantMetrics({
    required this.variantId,
    required this.label,
    required this.sessions,
    required this.responses,
    required this.completionRate,
  });

  final String variantId;
  final String label;
  final int sessions;
  final int responses;
  final double completionRate;

  factory VariantMetrics.fromJson(Map<String, dynamic> json) {
    return VariantMetrics(
      variantId: json['variantId'] as String,
      label: json['label'] as String? ?? '',
      sessions: (json['sessions'] as num?)?.toInt() ?? 0,
      responses: (json['responses'] as num?)?.toInt() ?? 0,
      completionRate: (json['completionRate'] as num?)?.toDouble() ?? 0,
    );
  }
}
