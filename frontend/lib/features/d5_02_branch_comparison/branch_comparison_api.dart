import '../../core/api/api_client.dart';
import '../d5_01_dashboard/dashboard_models.dart' show apiDate;
import 'branch_comparison_models.dart';

/// GET /api/v1/businesses/{businessId}/branch-comparison?from&to
class BranchComparisonApi {
  BranchComparisonApi(this._api);

  final ApiClient _api;

  Future<BranchComparison> load(String businessId, {required DateTime from, required DateTime to}) async {
    final path = Uri(
      path: '/businesses/$businessId/branch-comparison',
      queryParameters: {'from': apiDate(from), 'to': apiDate(to)},
    ).toString();
    return BranchComparison.fromJson(await _api.get(path) as Map<String, dynamic>);
  }
}
