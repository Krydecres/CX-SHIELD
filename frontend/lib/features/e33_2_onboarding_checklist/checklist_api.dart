import '../../core/api/api_client.dart';

class ChecklistStep {
  const ChecklistStep({
    required this.id,
    required this.stepCode,
    required this.title,
    this.description,
    this.screenCode,
    this.targetPath,
    this.targetLabel,
    required this.position,
    required this.required,
    this.completed = false,
    this.completedAt,
    this.skippedAt,
  });

  final String id;
  final String stepCode;
  final String title;
  final String? description;
  final String? screenCode;
  final String? targetPath;
  final String? targetLabel;
  final int position;
  final bool required;
  final bool completed;
  final DateTime? completedAt;
  final DateTime? skippedAt;

  // SCRUM-593: bước bắt buộc không được bỏ qua, nên dữ liệu cũ có skippedAt cũng không
  // được coi là xong — khớp với cách backend tính tiến độ.
  bool get done => completed || (skippedAt != null && !required);

  factory ChecklistStep.fromJson(Map<String, dynamic> json) {
    return ChecklistStep(
      id: json['id'] as String,
      stepCode: json['stepCode'] as String? ?? '',
      title: json['title'] as String? ?? '',
      description: json['description'] as String?,
      screenCode: json['screenCode'] as String?,
      targetPath: json['targetPath'] as String?,
      targetLabel: json['targetLabel'] as String?,
      position: (json['position'] as num?)?.toInt() ?? 0,
      required: json['required'] as bool? ?? true,
      completed: json['completed'] as bool? ?? false,
      completedAt: json['completedAt'] == null ? null : DateTime.tryParse(json['completedAt'].toString()),
      skippedAt: json['skippedAt'] == null ? null : DateTime.tryParse(json['skippedAt'].toString()),
    );
  }
}

class ChecklistData {
  const ChecklistData({required this.steps, required this.total, required this.completed, required this.percent});

  final List<ChecklistStep> steps;
  final int total;
  final int completed;
  final int percent;

  factory ChecklistData.fromJson(Map<String, dynamic> json) {
    return ChecklistData(
      steps: (json['steps'] as List<dynamic>? ?? const [])
          .map((e) => ChecklistStep.fromJson(e as Map<String, dynamic>))
          .toList(),
      total: (json['total'] as num?)?.toInt() ?? 0,
      completed: (json['completed'] as num?)?.toInt() ?? 0,
      percent: (json['percent'] as num?)?.toInt() ?? 0,
    );
  }
}

class ChecklistApi {
  ChecklistApi(this.client);

  final ApiClient client;

  static dynamic _unwrap(dynamic json) {
    if (json is Map<String, dynamic> && json['data'] != null) return json['data'];
    return json;
  }

  Future<ChecklistData> get(String businessId) async {
    final data = _unwrap(await client.get('/onboarding-checklist?businessId=$businessId')) as Map<String, dynamic>;
    return ChecklistData.fromJson(data);
  }

  Future<ChecklistData> mark(String businessId, String stepId, {bool skipped = false}) async {
    final data = _unwrap(await client.post('/onboarding-checklist/$stepId?businessId=$businessId', {
      'skipped': skipped,
    })) as Map<String, dynamic>;
    return ChecklistData.fromJson(data);
  }

  Future<ChecklistData> reset(String businessId) async {
    final data = _unwrap(await client.post('/onboarding-checklist/reset?businessId=$businessId', const {}))
        as Map<String, dynamic>;
    return ChecklistData.fromJson(data);
  }
}
