import '../../core/api/api_client.dart';
import 'review_platforms_models.dart';

class ReviewPlatformsApi {
  ReviewPlatformsApi(this._api);

  final ApiClient _api;

  Future<List<ReviewPlatformItem>> load(String branchId) async {
    final res = await _api.get('/branches/$branchId/review-platforms') as Map<String, dynamic>;
    final list = res['platforms'] as List<dynamic>? ?? [];
    return list.map((e) => ReviewPlatformItem.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<List<ReviewPlatformItem>> save(String branchId, List<ReviewPlatformItem> platforms) async {
    final res = await _api.put(
      '/branches/$branchId/review-platforms',
      {'platforms': platforms.map((p) => p.toJson()).toList()},
    ) as Map<String, dynamic>;
    final list = res['platforms'] as List<dynamic>? ?? [];
    return list.map((e) => ReviewPlatformItem.fromJson(e as Map<String, dynamic>)).toList();
  }

  /// SCRUM-302 (E21.2): tải thống kê phân bổ thực tế theo tỷ lệ % của chi nhánh.
  Future<PlatformDistributionSummary> loadDistribution(String branchId) async {
    final res = await _api.get('/branches/$branchId/review-platforms/distribution')
        as Map<String, dynamic>;
    return PlatformDistributionSummary.fromJson(res);
  }
}
