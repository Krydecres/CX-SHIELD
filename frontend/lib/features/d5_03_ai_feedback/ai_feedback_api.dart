import '../../core/api/api_client.dart';
import '../d5_01_dashboard/dashboard_models.dart' show apiDate;
import 'ai_feedback_models.dart';

/// /api/v1/businesses/{b}/ai/...
class AiFeedbackApi {
  AiFeedbackApi(this._api);

  final ApiClient _api;

  String _base(String businessId) => '/businesses/$businessId/ai';

  Map<String, String> _range(DateTime from, DateTime to, {String? branchId, String? topicId}) => {
        'from': apiDate(from),
        'to': apiDate(to),
        'branchId': ?branchId,
        'topicId': ?topicId,
      };

  Future<List<FeedbackTopic>> topics(String businessId) async {
    final data = await _api.get('${_base(businessId)}/topics') as List<dynamic>;
    return data.map((e) => FeedbackTopic.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<void> createTopic(String businessId, String name) => _api.post('${_base(businessId)}/topics', {'name': name});

  Future<void> updateTopic(String businessId, String topicId, {String? name, bool? active}) =>
      _api.put('${_base(businessId)}/topics/$topicId', {'name': ?name, 'active': ?active});

  Future<TopicOverview> overview(String businessId, DateTime from, DateTime to, {String? branchId}) async {
    final path = Uri(path: '${_base(businessId)}/feedback-topics', queryParameters: _range(from, to, branchId: branchId));
    return TopicOverview.fromJson(await _api.get(path.toString()) as Map<String, dynamic>);
  }

  Future<List<NegativeFeedback>> feedbacks(String businessId, DateTime from, DateTime to,
      {String? branchId, String? topicId}) async {
    final path = Uri(
      path: '${_base(businessId)}/feedback-topics/feedbacks',
      queryParameters: _range(from, to, branchId: branchId, topicId: topicId),
    );
    final data = await _api.get(path.toString()) as List<dynamic>;
    return data.map((e) => NegativeFeedback.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<AnalyzeResult> analyze(String businessId, DateTime from, DateTime to, {String? branchId}) async {
    final path =
        Uri(path: '${_base(businessId)}/feedback-topics/analyze', queryParameters: _range(from, to, branchId: branchId));
    return AnalyzeResult.fromJson(await _api.post(path.toString(), {}) as Map<String, dynamic>);
  }

  Future<void> setTopics(String businessId, String feedbackId, List<String> topicIds) =>
      _api.put('${_base(businessId)}/feedback-topics/feedbacks/$feedbackId', {'topicIds': topicIds});

  Future<List<RootCauseReport>> reports(String businessId) async {
    final data = await _api.get('${_base(businessId)}/root-cause-reports') as List<dynamic>;
    return data.map((e) => RootCauseReport.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<RootCauseReport> createReport(String businessId, String month) async => RootCauseReport.fromJson(
      await _api.post('${_base(businessId)}/root-cause-reports?month=$month', {}) as Map<String, dynamic>);
}
