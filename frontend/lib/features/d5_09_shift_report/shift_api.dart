import '../../core/api/api_client.dart';
import '../d5_01_dashboard/dashboard_models.dart' show apiDate;
import 'shift_models.dart';

/// Ca làm việc: /api/v1/businesses/{b}/branches/{br}/shifts; báo cáo: .../shift-report.
class ShiftApi {
  ShiftApi(this._api);

  final ApiClient _api;

  String _shifts(String businessId, String branchId) => '/businesses/$businessId/branches/$branchId/shifts';

  Future<List<WorkShift>> list(String businessId, String branchId) async {
    final data = await _api.get(_shifts(businessId, branchId)) as List<dynamic>;
    return data.map((e) => WorkShift.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<WorkShift> create(String businessId, String branchId, String name, String start, String end) async {
    final data = await _api.post(_shifts(businessId, branchId), {'name': name, 'startTime': start, 'endTime': end});
    return WorkShift.fromJson(data as Map<String, dynamic>);
  }

  Future<WorkShift> update(String businessId, String branchId, String id, String name, String start, String end) async {
    final data =
        await _api.put('${_shifts(businessId, branchId)}/$id', {'name': name, 'startTime': start, 'endTime': end});
    return WorkShift.fromJson(data as Map<String, dynamic>);
  }

  Future<void> delete(String businessId, String branchId, String id) =>
      _api.delete('${_shifts(businessId, branchId)}/$id');

  Future<ShiftReport> report(String businessId, String branchId, {required DateTime from, required DateTime to}) async {
    final path = Uri(
      path: '/businesses/$businessId/branches/$branchId/shift-report',
      queryParameters: {'from': apiDate(from), 'to': apiDate(to)},
    ).toString();
    return ShiftReport.fromJson(await _api.get(path) as Map<String, dynamic>);
  }
}
