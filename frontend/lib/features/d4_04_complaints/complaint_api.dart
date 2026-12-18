import 'dart:typed_data';

import '../../core/api/api_client.dart';
import 'complaint_models.dart';

class ComplaintApi {
  ComplaintApi(this._api);

  final ApiClient _api;

  Future<List<ComplaintItem>> list(String branchId) async {
    final rows =
        await _api.get('/branches/$branchId/complaints') as List<dynamic>;
    return rows
        .map((row) => ComplaintItem.fromJson(row as Map<String, dynamic>))
        .toList();
  }

  Future<ComplaintItem> get(String branchId, String feedbackId) async =>
      ComplaintItem.fromJson(
        await _api.get('/branches/$branchId/complaints/$feedbackId')
            as Map<String, dynamic>,
      );

  Future<ComplaintItem> updateTicket(
    String branchId,
    String feedbackId, {
    required String status,
    required String priority,
    String? assignedToUserId,
    String? resolutionNote,
    String? compensationVoucherId,
  }) async => ComplaintItem.fromJson(
    await _api.put('/branches/$branchId/complaints/$feedbackId/ticket', {
      'status': status,
      'priority': priority,
      'assignedToUserId': assignedToUserId,
      'resolutionNote': resolutionNote,
      'compensationRewardId': compensationVoucherId,
      'compensationVoucherId': compensationVoucherId,
    }) as Map<String, dynamic>,
  );

  Future<List<ComplaintStaff>> listStaff(String businessId) async {
    final rows =
        await _api.get('/businesses/$businessId/staff') as List<dynamic>;
    return rows
        .map((row) => ComplaintStaff.fromJson(row as Map<String, dynamic>))
        .toList();
  }

  /// SCRUM-165 (E18.2): nhật ký tiến độ xử lý theo thứ tự thời gian.
  Future<List<ComplaintLog>> logs(String branchId, String feedbackId) async {
    final rows = await _api.get(
      '/branches/$branchId/complaints/$feedbackId/logs',
    ) as List<dynamic>;
    return rows
        .map((row) => ComplaintLog.fromJson(row as Map<String, dynamic>))
        .toList();
  }

  /// SCRUM-165 (E18.2): leo thang xử lý — tăng một mức ưu tiên, ghi nhật ký, thông báo người phụ trách.
  Future<ComplaintItem> escalate(String branchId, String feedbackId) async =>
      ComplaintItem.fromJson(
        await _api.post(
          '/branches/$branchId/complaints/$feedbackId/escalate',
          const {},
        ) as Map<String, dynamic>,
      );

  /// SCRUM-301 (E20.3): đính kèm / thay thế tệp âm thanh bằng chứng trong hồ sơ khiếu nại CRM.
  Future<ComplaintItem> attachVoice(
    String branchId,
    String feedbackId, {
    required Uint8List bytes,
    required String fileName,
    required String contentType,
    int? durationSeconds,
    String? transcriptText,
  }) async {
    final fields = <String, String>{};
    if (durationSeconds != null) {
      fields['durationSeconds'] = durationSeconds.toString();
    }
    if (transcriptText != null && transcriptText.trim().isNotEmpty) {
      fields['transcriptText'] = transcriptText.trim();
    }
    final result = await _api.postMultipart(
      '/branches/$branchId/complaints/$feedbackId/voice',
      bytes: bytes,
      fileName: fileName,
      contentType: contentType,
      fields: fields,
    );
    return ComplaintItem.fromJson(result as Map<String, dynamic>);
  }

  /// SCRUM-301 (E20.3): gỡ tệp âm thanh đính kèm khỏi hồ sơ khiếu nại CRM.
  Future<ComplaintItem> removeVoice(String branchId, String feedbackId) async => ComplaintItem.fromJson(
        await _api.delete('/branches/$branchId/complaints/$feedbackId/voice') as Map<String, dynamic>,
      );
}
