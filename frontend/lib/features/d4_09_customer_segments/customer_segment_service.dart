import '../../core/api/api_client.dart';
import 'customer_segment_models.dart';

class CustomerSegmentService {
  CustomerSegmentService(this._api);

  final ApiClient _api;

  Future<CustomerSegmentPage> listSegments({
    String? branchId,
    CustomerSegmentType? segment,
    String? search,
    int page = 0,
    int size = 20,
  }) async {
    final query = <String, String>{
      'page': '$page',
      'size': '$size',
    };
    if (branchId != null && branchId.isNotEmpty) {
      query['branchId'] = branchId;
    }
    if (segment != null) {
      query['segment'] = segment.apiValue;
    }
    if (search != null && search.trim().isNotEmpty) {
      query['search'] = search.trim();
    }

    final uri = Uri(path: '/api/v1/customer-segments', queryParameters: query);
    final res = await _api.get(uri.toString());
    final data = (res['data'] as Map<String, dynamic>?) ?? res;
    return CustomerSegmentPage.fromJson(data);
  }

  Future<List<CustomerComplaintItem>> getComplaintHistory(String segmentId) async {
    final res = await _api.get('/api/v1/customer-segments/$segmentId/complaints');
    final raw = (res['data'] as List<dynamic>?) ?? const [];
    return raw
        .whereType<Map<String, dynamic>>()
        .map(CustomerComplaintItem.fromJson)
        .toList();
  }
}
