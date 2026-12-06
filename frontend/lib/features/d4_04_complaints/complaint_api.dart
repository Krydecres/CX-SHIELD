import '../../core/api/api_client.dart';
import 'complaint_models.dart';

class ComplaintApi {
  ComplaintApi(this._api);

  final ApiClient _api;

  Future<List<ComplaintItem>> list(String branchId) async {
    final rows = await _api.get('/branches/$branchId/complaints') as List<dynamic>;
    return rows.map((row) => ComplaintItem.fromJson(row as Map<String, dynamic>)).toList();
  }

  Future<ComplaintItem> get(String branchId, String feedbackId) async => ComplaintItem.fromJson(
        await _api.get('/branches/$branchId/complaints/$feedbackId') as Map<String, dynamic>,
      );

  Future<ComplaintItem> updateTicket(
    String branchId,
    String feedbackId, {
    required String status,
    required String priority,
    String? assignedToUserId,
    String? resolutionNote,
    String? compensationVoucherId,
  }) async =>
      ComplaintItem.fromJson(
        await _api.put('/branches/$branchId/complaints/$feedbackId/ticket', {
          'status': status,
          'priority': priority,
          'assignedToUserId': assignedToUserId,
          'resolutionNote': resolutionNote,
          'compensationVoucherId': compensationVoucherId,
        }) as Map<String, dynamic>,
      );

  Future<List<ComplaintStaff>> listStaff(String businessId) async {
    final rows = await _api.get('/businesses/$businessId/staff') as List<dynamic>;
    return rows.map((row) => ComplaintStaff.fromJson(row as Map<String, dynamic>)).toList();
  }
}
