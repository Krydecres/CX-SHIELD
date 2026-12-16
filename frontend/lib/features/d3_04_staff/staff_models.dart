class RoleDefinition {
  const RoleDefinition({required this.id, required this.name, required this.permissions});

  final String id;
  final String name;
  final List<String> permissions;

  factory RoleDefinition.fromJson(Map<String, dynamic> json) => RoleDefinition(
        id: json['id'] as String,
        name: json['name'] as String,
        permissions: (json['permissions'] as List<dynamic>? ?? const []).map((e) => e as String).toList(),
      );
}

class StaffMember {
  const StaffMember({
    required this.membershipId,
    required this.userId,
    required this.role,
    required this.status,
    required this.branchIds,
    required this.branchNames,
    this.email,
    this.fullName,
    this.staffCode,
  });

  final String membershipId;
  final String userId;
  final String? email;
  final String? fullName;
  final String? staffCode;
  final String role;
  final String status;
  final List<String> branchIds;
  final List<String> branchNames;

  bool get isActive => status == 'ACTIVE';
  bool get isOwner => role == 'OWNER';
  String get displayName => (fullName != null && fullName!.trim().isNotEmpty) ? fullName!.trim() : (email ?? 'Nhân sự');

  factory StaffMember.fromJson(Map<String, dynamic> json) => StaffMember(
        membershipId: json['membershipId'] as String,
        userId: json['userId'] as String,
        email: json['email'] as String?,
        fullName: json['fullName'] as String?,
        staffCode: json['staffCode'] as String?,
        role: json['role'] as String,
        status: json['status'] as String,
        branchIds: (json['branchIds'] as List<dynamic>? ?? const []).map((e) => e as String).toList(),
        branchNames: (json['branchNames'] as List<dynamic>? ?? const []).map((e) => e as String).toList(),
      );
}

class StaffInvitation {
  const StaffInvitation({
    required this.id,
    required this.businessId,
    required this.email,
    required this.role,
    required this.status,
    required this.branchIds,
    required this.branchNames,
    this.staffCode,
    this.emailSent = false,
  });

  final String id;
  final String businessId;
  final String email;
  final String role;
  final String? staffCode;
  final String status;
  final List<String> branchIds;
  final List<String> branchNames;
  final bool emailSent;

  factory StaffInvitation.fromJson(Map<String, dynamic> json) => StaffInvitation(
        id: json['id'] as String,
        businessId: json['businessId'] as String,
        email: json['email'] as String,
        role: json['role'] as String,
        staffCode: json['staffCode'] as String?,
        status: json['status'] as String? ?? 'PENDING',
        branchIds: (json['branchIds'] as List<dynamic>? ?? const []).map((e) => e as String).toList(),
        branchNames: (json['branchNames'] as List<dynamic>? ?? const []).map((e) => e as String).toList(),
        emailSent: json['emailSent'] as bool? ?? false,
      );
}

const staffRoleOrder = ['OWNER', 'BRANCH_MANAGER', 'SHIFT_MANAGER', 'CS_STAFF', 'CASHIER', 'SERVER'];

String staffRoleLabel(String role) => switch (role) {
      'OWNER' => 'Chủ cơ sở',
      'BRANCH_MANAGER' => 'Quản lý chi nhánh',
      'SHIFT_MANAGER' => 'Quản lý ca',
      'CS_STAFF' => 'Chăm sóc khách hàng',
      'CASHIER' => 'Thu ngân',
      'SERVER' => 'Phục vụ',
      _ => role,
    };

String staffStatusLabel(String status) => switch (status) {
      'ACTIVE' => 'Đang hoạt động',
      'INACTIVE' => 'Ngưng kích hoạt',
      _ => status,
    };

String permissionLabel(String permission) => switch (permission) {
      '*' => 'Toàn quyền hệ thống',
      'branch.view' => 'Xem chi nhánh',
      'branch.edit' => 'Sửa thông tin chi nhánh',
      'staff.manage' => 'Quản lý ca / nhân sự tại chi nhánh',
      'review.manage' => 'Quản lý đánh giá',
      'shift.view' => 'Theo dõi ca làm việc',
      'feedback.view' => 'Xem góp ý nội bộ',
      'alert.receive' => 'Nhận cảnh báo',
      'feedback.manage' => 'Xử lý góp ý',
      'complaint.manage' => 'Xử lý khiếu nại',
      'voucher.redeem' => 'Đổi / xác nhận voucher',
      'pos.view' => 'Xem giao dịch tại quầy',
      'qr.view' => 'Xem và hỗ trợ quét mã QR',
      _ => permission,
    };
