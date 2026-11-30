import '../../core/api/api_client.dart';
import '../../core/models/account_models.dart';
import 'branch_validators.dart';

class BranchApi {
  BranchApi(this._api);

  final ApiClient _api;

  Future<List<Branch>> list(String businessId) async {
    final rows = await _api.get('/businesses/$businessId/branches') as List<dynamic>;
    return rows.map((row) => Branch.fromJson(row as Map<String, dynamic>)).toList();
  }

  Future<Branch> create(
    String businessId, {
    required String code,
    required String name,
    String? address,
    String? hotline,
    String status = 'ACTIVE',
  }) async {
    final response = await _api.post('/businesses/$businessId/branches', {
      'code': normalizeBranchCode(code),
      'name': name.trim(),
      'address': address == null ? null : normalizeOptionalText(address),
      'hotline': hotline == null ? null : normalizeOptionalHotline(hotline),
      'status': status,
    }) as Map<String, dynamic>;
    return Branch.fromJson(response);
  }

  Future<Branch> update(
    String businessId,
    String branchId, {
    required String code,
    required String name,
    String? address,
    String? hotline,
    required String status,
  }) async {
    final response = await _api.put('/businesses/$businessId/branches/$branchId', {
      'code': normalizeBranchCode(code),
      'name': name.trim(),
      'address': address == null ? null : normalizeOptionalText(address),
      'hotline': hotline == null ? null : normalizeOptionalHotline(hotline),
      'status': status,
    }) as Map<String, dynamic>;
    return Branch.fromJson(response);
  }
}
