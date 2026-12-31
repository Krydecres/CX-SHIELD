import '../../core/api/api_client.dart';

class SurveyQuestionModel {
  const SurveyQuestionModel({
    this.id,
    required this.sortOrder,
    required this.questionText,
    required this.questionType,
    this.options = const [],
    this.scaleMin = 1,
    this.scaleMax = 5,
    this.required = true,
    this.conditionQuestionOrder,
    this.conditionOperator,
    this.conditionValue,
  });

  final String? id;
  final int sortOrder;
  final String questionText;
  final String questionType;
  final List<String> options;
  final int scaleMin;
  final int scaleMax;
  final bool required;
  final int? conditionQuestionOrder;
  final String? conditionOperator;
  final String? conditionValue;

  factory SurveyQuestionModel.fromJson(Map<String, dynamic> json) {
    final rawOpts = json['options'] as List<dynamic>? ?? const [];
    return SurveyQuestionModel(
      id: json['id'] as String?,
      sortOrder: (json['sortOrder'] as num?)?.toInt() ?? 1,
      questionText: json['questionText'] as String? ?? '',
      questionType: json['questionType'] as String? ?? 'TEXT',
      options: rawOpts.map((e) => e.toString()).toList(),
      scaleMin: (json['scaleMin'] as num?)?.toInt() ?? 1,
      scaleMax: (json['scaleMax'] as num?)?.toInt() ?? 5,
      required: json['required'] as bool? ?? true,
      conditionQuestionOrder:
          (json['conditionQuestionOrder'] as num?)?.toInt(),
      conditionOperator: json['conditionOperator'] as String?,
      conditionValue: json['conditionValue'] as String?,
    );
  }

  Map<String, dynamic> toJson() => {
        'sortOrder': sortOrder,
        'questionText': questionText,
        'questionType': questionType,
        'options': options,
        'scaleMin': scaleMin,
        'scaleMax': scaleMax,
        'required': required,
        if (conditionQuestionOrder != null) ...{
          'conditionQuestionOrder': conditionQuestionOrder,
          'conditionOperator': conditionOperator,
          'conditionValue': conditionValue,
        },
      };
}

class SurveyTemplateModel {
  const SurveyTemplateModel({
    required this.id,
    required this.businessId,
    this.branchId,
    required this.title,
    this.description,
    required this.industry,
    required this.npsEnabled,
    required this.npsPrompt,
    required this.active,
    required this.responseCount,
    required this.questions,
  });

  final String id;
  final String businessId;
  final String? branchId;
  final String title;
  final String? description;
  final String industry;
  final bool npsEnabled;
  final String npsPrompt;
  final bool active;
  final int responseCount;
  final List<SurveyQuestionModel> questions;

  factory SurveyTemplateModel.fromJson(Map<String, dynamic> json) {
    final rawQs = json['questions'] as List<dynamic>? ?? const [];
    return SurveyTemplateModel(
      id: json['id'] as String? ?? '',
      businessId: json['businessId'] as String? ?? '',
      branchId: json['branchId'] as String?,
      title: json['title'] as String? ?? '',
      description: json['description'] as String?,
      industry: json['industry'] as String? ?? 'CUSTOM',
      npsEnabled: json['npsEnabled'] as bool? ?? true,
      npsPrompt: json['npsPrompt'] as String? ??
          'Bạn sẵn sàng giới thiệu chúng tôi cho bạn bè/người thân ở mức độ nào (0–10)?',
      active: json['active'] as bool? ?? true,
      responseCount: (json['responseCount'] as num?)?.toInt() ?? 0,
      questions: rawQs
          .whereType<Map<String, dynamic>>()
          .map(SurveyQuestionModel.fromJson)
          .toList(),
    );
  }
}

class IndustryPresetModel {
  const IndustryPresetModel({
    required this.industry,
    required this.label,
    required this.title,
    required this.description,
    required this.questions,
  });

  final String industry;
  final String label;
  final String title;
  final String description;
  final List<SurveyQuestionModel> questions;

  factory IndustryPresetModel.fromJson(Map<String, dynamic> json) {
    final rawQs = json['questions'] as List<dynamic>? ?? const [];
    return IndustryPresetModel(
      industry: json['industry'] as String? ?? '',
      label: json['label'] as String? ?? '',
      title: json['title'] as String? ?? '',
      description: json['description'] as String? ?? '',
      questions: rawQs
          .whereType<Map<String, dynamic>>()
          .map(SurveyQuestionModel.fromJson)
          .toList(),
    );
  }
}

class SurveyTemplateListModel {
  const SurveyTemplateListModel({
    required this.items,
    required this.presets,
    required this.canManage,
  });

  final List<SurveyTemplateModel> items;
  final List<IndustryPresetModel> presets;
  final bool canManage;

  factory SurveyTemplateListModel.fromJson(Map<String, dynamic> json) {
    final rawItems = json['items'] as List<dynamic>? ?? const [];
    final rawPresets = json['presets'] as List<dynamic>? ?? const [];
    return SurveyTemplateListModel(
      items: rawItems
          .whereType<Map<String, dynamic>>()
          .map(SurveyTemplateModel.fromJson)
          .toList(),
      presets: rawPresets
          .whereType<Map<String, dynamic>>()
          .map(IndustryPresetModel.fromJson)
          .toList(),
      canManage: json['canManage'] as bool? ?? false,
    );
  }
}

class SubmitSurveyResultModel {
  const SubmitSurveyResultModel({
    required this.submissionId,
    required this.templateId,
    this.npsScore,
    this.npsGroup,
    required this.answeredCount,
  });

  final String submissionId;
  final String templateId;
  final int? npsScore;
  final String? npsGroup;
  final int answeredCount;

  factory SubmitSurveyResultModel.fromJson(Map<String, dynamic> json) {
    return SubmitSurveyResultModel(
      submissionId: json['submissionId'] as String? ?? '',
      templateId: json['templateId'] as String? ?? '',
      npsScore: (json['npsScore'] as num?)?.toInt(),
      npsGroup: json['npsGroup'] as String?,
      answeredCount: (json['answeredCount'] as num?)?.toInt() ?? 0,
    );
  }
}

class SurveyBuilderApi {
  SurveyBuilderApi(this._api);

  final ApiClient _api;

  Future<SurveyTemplateListModel> listTemplates(String businessId) async {
    final data = await _api.get('/businesses/$businessId/survey-templates');
    return SurveyTemplateListModel.fromJson(data as Map<String, dynamic>);
  }

  Future<SurveyTemplateModel> createFromPreset(
    String businessId,
    String industry, {
    String? branchId,
  }) async {
    final branchParam = branchId != null && branchId.isNotEmpty
        ? '&branchId=${Uri.encodeQueryComponent(branchId)}'
        : '';
    final data = await _api.post(
      '/businesses/$businessId/survey-templates/from-preset?industry=${Uri.encodeQueryComponent(industry)}$branchParam',
      const {},
    );
    return SurveyTemplateModel.fromJson(data as Map<String, dynamic>);
  }

  Future<SurveyTemplateModel> createTemplate(
    String businessId,
    Map<String, dynamic> body,
  ) async {
    final data =
        await _api.post('/businesses/$businessId/survey-templates', body);
    return SurveyTemplateModel.fromJson(data as Map<String, dynamic>);
  }

  Future<SurveyTemplateModel> updateTemplate(
    String businessId,
    String templateId,
    Map<String, dynamic> body,
  ) async {
    final data = await _api.put(
      '/businesses/$businessId/survey-templates/$templateId',
      body,
    );
    return SurveyTemplateModel.fromJson(data as Map<String, dynamic>);
  }

  Future<void> deleteTemplate(String businessId, String templateId) async {
    await _api.delete('/businesses/$businessId/survey-templates/$templateId');
  }

  Future<SurveyTemplateModel> getPublicForm(String templateId) async {
    final data = await _api.get('/public/survey-forms/$templateId');
    return SurveyTemplateModel.fromJson(data as Map<String, dynamic>);
  }

  Future<SubmitSurveyResultModel> submitPublicForm(
    String templateId,
    Map<String, dynamic> body,
  ) async {
    final data =
        await _api.post('/public/survey-forms/$templateId/submit', body);
    return SubmitSurveyResultModel.fromJson(data as Map<String, dynamic>);
  }
}
