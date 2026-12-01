import '../../core/api/api_client.dart';
import 'audit_log_models.dart';

class AuditLogApi {
  AuditLogApi(this._api);

  final ApiClient _api;

  Future<AuditLogPage> list(
    String businessId, {
    String? action,
    String? objectType,
    String? branchId,
    String? q,
    DateTime? from,
    DateTime? to,
    int page = 0,
    int size = 20,
  }) async {
    final query = _buildQuery(
      action: action,
      objectType: objectType,
      branchId: branchId,
      q: q,
      from: from,
      to: to,
      page: page,
      size: size,
    );
    final json = await _api.get('/businesses/$businessId/audit-logs$query') as Map<String, dynamic>;
    return AuditLogPage.fromJson(json);
  }

  Future<List<int>> exportExcel(
    String businessId, {
    String? action,
    String? objectType,
    String? branchId,
    String? q,
    DateTime? from,
    DateTime? to,
  }) async {
    final query = _buildQuery(
      action: action,
      objectType: objectType,
      branchId: branchId,
      q: q,
      from: from,
      to: to,
    );
    return _api.getBytes('/businesses/$businessId/audit-logs/export$query');
  }

  static String _buildQuery({
    String? action,
    String? objectType,
    String? branchId,
    String? q,
    DateTime? from,
    DateTime? to,
    int? page,
    int? size,
  }) {
    final params = <String, String>{};
    if (action != null && action.isNotEmpty && action != 'ALL') params['action'] = action;
    if (objectType != null && objectType.isNotEmpty && objectType != 'ALL') params['objectType'] = objectType;
    if (branchId != null && branchId.isNotEmpty && branchId != 'ALL') params['branchId'] = branchId;
    if (q != null && q.trim().isNotEmpty) params['q'] = q.trim();
    if (from != null) params['from'] = from.toUtc().toIso8601String();
    if (to != null) params['to'] = to.toUtc().toIso8601String();
    if (page != null) params['page'] = '$page';
    if (size != null) params['size'] = '$size';
    if (params.isEmpty) return '';
    return '?${Uri(queryParameters: params).query}';
  }
}
