import '../../core/api/api_client.dart';
import 'staff_models.dart';

class StaffApi {
  StaffApi(this._api);

  final ApiClient _api;

  Future<List<RoleDefinition>> listRoles(String businessId) async {
    final rows = await _api.get('/businesses/$businessId/roles') as List<dynamic>;
    return rows.map((row) => RoleDefinition.fromJson(row as Map<String, dynamic>)).toList();
  }

  Future<List<StaffMember>> listStaff(String businessId) async {
    final rows = await _api.get('/businesses/$businessId/staff') as List<dynamic>;
    return rows.map((row) => StaffMember.fromJson(row as Map<String, dynamic>)).toList();
  }

  Future<StaffMember> addStaff(
    String businessId, {
    required String email,
    required String role,
    required List<String> branchIds,
    String? staffCode,
  }) async {
    final code = staffCode?.trim();
    final response = await _api.post('/businesses/$businessId/staff', {
      'email': email.trim().toLowerCase(),
      'role': role,
      'branchIds': role == 'OWNER' ? const <String>[] : branchIds,
      if (code != null && code.isNotEmpty) 'staffCode': code,
    }) as Map<String, dynamic>;
    return StaffMember.fromJson(response);
  }

  Future<StaffMember> updateStaff(
    String businessId,
    String membershipId, {
    required String role,
    required String status,
    required List<String> branchIds,
    String? staffCode,
  }) async {
    final response = await _api.put('/businesses/$businessId/staff/$membershipId', {
      'role': role,
      'status': status,
      'branchIds': role == 'OWNER' ? const <String>[] : branchIds,
      if (staffCode != null) 'staffCode': staffCode.trim(),
    }) as Map<String, dynamic>;
    return StaffMember.fromJson(response);
  }

  /// SCRUM-624 (E7.3): mời nhân sự qua email nếu chưa có tài khoản và quản lý lời mời PENDING.
  Future<List<StaffInvitation>> listInvitations(String businessId) async {
    final rows = await _api.get('/businesses/$businessId/staff-invitations') as List<dynamic>;
    return rows.map((row) => StaffInvitation.fromJson(row as Map<String, dynamic>)).toList();
  }

  Future<StaffInvitation> inviteStaff(
    String businessId, {
    required String email,
    required String role,
    required List<String> branchIds,
    String? staffCode,
  }) async {
    final code = staffCode?.trim();
    final response = await _api.post('/businesses/$businessId/staff/invitations', {
      'email': email.trim().toLowerCase(),
      'role': role,
      'branchIds': role == 'OWNER' ? const <String>[] : branchIds,
      if (code != null && code.isNotEmpty) 'staffCode': code,
    }) as Map<String, dynamic>;
    return StaffInvitation.fromJson(response);
  }

  Future<void> cancelInvitation(String businessId, String invitationId) async {
    await _api.delete('/businesses/$businessId/staff-invitations/$invitationId');
  }
}
