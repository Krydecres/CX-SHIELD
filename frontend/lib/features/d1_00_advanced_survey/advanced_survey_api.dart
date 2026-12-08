import '../../core/api/api_client.dart';
import 'advanced_survey_models.dart';

class AdvancedSurveyApi {
  AdvancedSurveyApi(this.client);

  final ApiClient client;

  static dynamic _unwrap(dynamic json) {
    if (json is Map<String, dynamic> && json['data'] != null) return json['data'];
    return json;
  }

  Future<List<SurveyTemplate>> listTemplates(String businessId) async {
    final data = _unwrap(await client.get('/survey-builder/templates?businessId=$businessId')) as List<dynamic>;
    return data.map((e) => SurveyTemplate.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<SurveyTemplate> createTemplate(String businessId, String name, String displayName, String? industry) async {
    final data = _unwrap(await client.post('/survey-builder/templates?businessId=$businessId', {
      'name': name,
      'displayName': displayName,
      'industry': industry,
    })) as Map<String, dynamic>;
    return SurveyTemplate.fromJson(data);
  }

  Future<SurveyTemplateDetail> getTemplateDetail(String templateId) async {
    final data = _unwrap(await client.get('/survey-builder/templates/$templateId/detail')) as Map<String, dynamic>;
    return SurveyTemplateDetail.fromJson(data);
  }

  Future<SurveyQuestion> addQuestion(String businessId, String templateId, String type, String name, String label,
      List<String> options, bool required, int? minValue, int? maxValue) async {
    final data = _unwrap(await client.post('/survey-builder/templates/$templateId/questions?businessId=$businessId', {
      'type': type,
      'name': name,
      'label': label,
      'options': options,
      'required': required,
      'minValue': minValue,
      'maxValue': maxValue,
    })) as Map<String, dynamic>;
    return SurveyQuestion.fromJson(data);
  }

  Future<NpsAnalytics> getNpsAnalytics(String businessId, {String? from, String? to, String groupBy = 'BRANCH'}) async {
    final query = Uri(queryParameters: {
      'businessId': businessId,
      'groupBy': groupBy,
      'from': ?from,
      'to': ?to,
    }).query;
    final data = _unwrap(await client.get('/survey-analytics/nps?$query')) as Map<String, dynamic>;
    return NpsAnalytics.fromJson(data);
  }

  Future<List<AbTest>> listAbTests(String businessId) async {
    final data = _unwrap(await client.get('/survey-builder/ab-tests?businessId=$businessId')) as List<dynamic>;
    return data.map((e) => AbTest.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<AbTest> createAbTest(String businessId, String name) async {
    final data = _unwrap(
            await client.post('/survey-builder/ab-tests?businessId=$businessId', {'name': name}))
        as Map<String, dynamic>;
    return AbTest.fromJson(data);
  }

  Future<AbTest> setAbTestStatus(String businessId, String testId, String status) async {
    final data = _unwrap(await client.put(
        '/survey-builder/ab-tests/$testId/status?businessId=$businessId&status=$status', const {})) as Map<String, dynamic>;
    return AbTest.fromJson(data);
  }

  Future<List<AbVariant>> listVariants(String testId) async {
    final data = _unwrap(await client.get('/survey-builder/ab-tests/$testId/variants')) as List<dynamic>;
    return data.map((e) => AbVariant.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<AbVariant> addVariant(
      String businessId, String testId, String label, String name, String title, int trafficPercent) async {
    final data = _unwrap(
        await client.post('/survey-builder/ab-tests/$testId/variants?businessId=$businessId', {
          'label': label,
          'name': name,
          'title': title,
          'trafficPercent': trafficPercent,
        })) as Map<String, dynamic>;
    return AbVariant.fromJson(data);
  }

  Future<List<VariantMetrics>> getAbTestMetrics(String businessId, String testId) async {
    final data = _unwrap(await client.get(
        '/survey-builder/ab-tests/$testId/metrics?businessId=$businessId')) as Map<String, dynamic>;
    return (data['variants'] as List<dynamic>? ?? const [])
        .map((e) => VariantMetrics.fromJson(e as Map<String, dynamic>))
        .toList();
  }
}
