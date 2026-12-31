import '../../core/api/api_client.dart';
import 'review_widget_model.dart';

class ReviewWidgetApi {
  ReviewWidgetApi(this._api);

  final ApiClient _api;

  Future<List<ReviewWidgetModel>> load(String businessId) async {
    final result = await _api.get('/businesses/$businessId/review-widgets');
    final data = result is Map<String, dynamic> ? result['data'] ?? result : result;
    if (data is! List) return const [];
    return data.map((row) => ReviewWidgetModel.fromJson(row as Map<String, dynamic>)).toList();
  }

  Future<ReviewWidgetModel> create(String businessId, {String? branchId, required String layout, required int minRating}) async {
    final result = await _api.post('/businesses/$businessId/review-widgets', {
      'branchId': branchId,
      'layout': layout,
      'minRating': minRating,
    });
    return ReviewWidgetModel.fromJson(_payload(result));
  }

  Future<ReviewWidgetModel> update(String businessId, String widgetId, {String? branchId, required String layout, required int minRating}) async {
    final result = await _api.put('/businesses/$businessId/review-widgets/$widgetId', {
      'branchId': branchId,
      'layout': layout,
      'minRating': minRating,
    });
    return ReviewWidgetModel.fromJson(_payload(result));
  }

  Future<void> delete(String businessId, String widgetId) async {
    await _api.delete('/businesses/$businessId/review-widgets/$widgetId');
  }

  static Map<String, dynamic> _payload(dynamic result) {
    if (result is Map<String, dynamic>) {
      final data = result['data'] ?? result;
      if (data is Map<String, dynamic>) return data;
    }
    throw const FormatException('Phản hồi widget không hợp lệ.');
  }
}
