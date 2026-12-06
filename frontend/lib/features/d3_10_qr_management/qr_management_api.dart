import '../../core/api/api_client.dart';
import 'qr_management_models.dart';

class QrManagementApi {
  QrManagementApi(this._client);

  final ApiClient _client;

  Future<List<QrManagementItem>> getQrCodes({
    String? branchId,
    String? type,
    String? status,
    String? keyword,
  }) async {
    final params = <String, String>{};
    if (branchId != null && branchId.isNotEmpty) params['branchId'] = branchId;
    if (type != null && type.isNotEmpty && type != 'ALL') params['type'] = type;
    if (status != null && status.isNotEmpty && status != 'ALL') params['status'] = status;
    if (keyword != null && keyword.trim().isNotEmpty) params['keyword'] = keyword.trim();

    final query = params.entries
        .map((e) => '${Uri.encodeQueryComponent(e.key)}=${Uri.encodeQueryComponent(e.value)}')
        .join('&');
    final path = query.isEmpty ? '/api/v1/qr-codes' : '/api/v1/qr-codes?$query';
    final res = await _client.get(path);
    final data = res['data'] as List<dynamic>? ?? const [];
    return data
        .whereType<Map<String, dynamic>>()
        .map(QrManagementItem.fromJson)
        .toList();
  }

  Future<QrManagementItem> createQrCode({
    required String branchId,
    required String type,
    required String name,
    String? code,
    String? membershipId,
    String? shiftId,
  }) async {
    final body = <String, dynamic>{
      'branchId': branchId,
      'type': type,
      'name': name,
      if (code != null && code.trim().isNotEmpty) 'code': code.trim().toUpperCase(),
      if (membershipId != null && membershipId.isNotEmpty) 'membershipId': membershipId,
      if (shiftId != null && shiftId.isNotEmpty) 'shiftId': shiftId,
    };
    final res = await _client.post('/api/v1/qr-codes', body);
    return QrManagementItem.fromJson(res['data'] as Map<String, dynamic>);
  }

  Future<QrManagementItem> updateQrCode({
    required String id,
    required String branchId,
    required String type,
    required String name,
    String? membershipId,
    String? shiftId,
  }) async {
    final body = <String, dynamic>{
      'branchId': branchId,
      'type': type,
      'name': name,
      if (membershipId != null && membershipId.isNotEmpty) 'membershipId': membershipId,
      if (shiftId != null && shiftId.isNotEmpty) 'shiftId': shiftId,
    };
    final res = await _client.put('/api/v1/qr-codes/$id', body);
    return QrManagementItem.fromJson(res['data'] as Map<String, dynamic>);
  }

  Future<QrManagementItem> updateStatus({
    required String id,
    required String status,
  }) async {
    final res = await _client.put('/api/v1/qr-codes/$id/status', {'status': status});
    return QrManagementItem.fromJson(res['data'] as Map<String, dynamic>);
  }

  Future<QrManagementItem> regenerateQrCode(String id) async {
    final res = await _client.post('/api/v1/qr-codes/$id/regenerate', {});
    return QrManagementItem.fromJson(res['data'] as Map<String, dynamic>);
  }

  Future<QrManagementItem> deleteQrCode(String id) async {
    final res = await _client.delete('/api/v1/qr-codes/$id');
    return QrManagementItem.fromJson(res['data'] as Map<String, dynamic>);
  }
}
