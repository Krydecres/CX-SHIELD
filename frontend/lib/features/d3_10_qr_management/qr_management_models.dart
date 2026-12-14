class QrManagementItem {
  const QrManagementItem({
    required this.id,
    required this.branchId,
    required this.code,
    required this.type,
    required this.name,
    required this.status,
    required this.targetUrl,
    this.shiftId,
    this.membershipId,
    this.createdAt,
    this.updatedAt,
  });

  final String id;
  final String branchId;
  final String code;
  final String type;
  final String name;
  final String status;
  final String targetUrl;
  final String? shiftId;
  final String? membershipId;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  bool get isActive => status.toUpperCase() == 'ACTIVE';

  factory QrManagementItem.fromJson(Map<String, dynamic> json) {
    return QrManagementItem(
      id: (json['id'] ?? '').toString(),
      branchId: (json['branchId'] ?? json['branch_id'] ?? '').toString(),
      code: (json['code'] ?? '').toString(),
      type: (json['type'] ?? 'TABLE').toString(),
      name: (json['name'] ?? '').toString(),
      status: (json['status'] ?? 'ACTIVE').toString(),
      targetUrl: (json['targetUrl'] ?? json['target_url'] ?? '').toString(),
      shiftId: json['shiftId']?.toString() ?? json['shift_id']?.toString(),
      membershipId: json['membershipId']?.toString() ?? json['membership_id']?.toString(),
      createdAt: json['createdAt'] != null ? DateTime.tryParse(json['createdAt'].toString()) : null,
      updatedAt: json['updatedAt'] != null ? DateTime.tryParse(json['updatedAt'].toString()) : null,
    );
  }
}

class QrStaffOption {
  const QrStaffOption({required this.membershipId, required this.displayName});
  final String membershipId;
  final String displayName;
}

class QrShiftOption {
  const QrShiftOption({required this.shiftId, required this.name});
  final String shiftId;
  final String name;
}
