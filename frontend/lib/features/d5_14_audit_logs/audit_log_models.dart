class AuditLogEntry {
  const AuditLogEntry({
    required this.id,
    required this.businessId,
    required this.action,
    required this.objectType,
    required this.createdAt,
    this.actorUserId,
    this.actorEmail,
    this.actorFullName,
    this.actorRole,
    this.objectId,
    this.beforeData,
    this.afterData,
    this.branchId,
    this.branchName,
    this.reason,
  });

  final String id;
  final String businessId;
  final String? actorUserId;
  final String? actorEmail;
  final String? actorFullName;
  final String? actorRole;
  final String action;
  final String objectType;
  final String? objectId;
  final Map<String, dynamic>? beforeData;
  final Map<String, dynamic>? afterData;
  final String? branchId;
  final String? branchName;
  final String? reason;
  final DateTime createdAt;

  String get actorDisplay {
    if (actorFullName != null && actorFullName!.trim().isNotEmpty) {
      return actorEmail != null ? '${actorFullName!.trim()} ($actorEmail)' : actorFullName!.trim();
    }
    return actorEmail ?? actorUserId ?? 'Hệ thống';
  }

  factory AuditLogEntry.fromJson(Map<String, dynamic> json) => AuditLogEntry(
        id: json['id'] as String,
        businessId: json['businessId'] as String,
        actorUserId: json['actorUserId'] as String?,
        actorEmail: json['actorEmail'] as String?,
        actorFullName: json['actorFullName'] as String?,
        actorRole: json['actorRole'] as String?,
        action: json['action'] as String,
        objectType: json['objectType'] as String,
        objectId: json['objectId'] as String?,
        beforeData: json['beforeData'] as Map<String, dynamic>?,
        afterData: json['afterData'] as Map<String, dynamic>?,
        branchId: json['branchId'] as String?,
        branchName: json['branchName'] as String?,
        reason: json['reason'] as String?,
        createdAt: DateTime.parse(json['createdAt'] as String),
      );
}

class AuditLogPage {
  const AuditLogPage({
    required this.items,
    required this.page,
    required this.size,
    required this.hasMore,
  });

  final List<AuditLogEntry> items;
  final int page;
  final int size;
  final bool hasMore;

  factory AuditLogPage.fromJson(Map<String, dynamic> json) => AuditLogPage(
        items: (json['items'] as List<dynamic>? ?? const [])
            .map((e) => AuditLogEntry.fromJson(e as Map<String, dynamic>))
            .toList(),
        page: json['page'] as int? ?? 0,
        size: json['size'] as int? ?? 20,
        hasMore: json['hasMore'] as bool? ?? false,
      );
}

const auditActionOptions = ['CREATE', 'UPDATE', 'DELETE', 'APPROVE', 'REJECT', 'LOGIN', 'EXPORT', 'REVOKE'];

String auditActionLabel(String action) => switch (action) {
      'CREATE' => 'Tạo mới',
      'UPDATE' => 'Cập nhật',
      'DELETE' => 'Xóa',
      'APPROVE' => 'Duyệt',
      'REJECT' => 'Từ chối',
      'LOGIN' => 'Đăng nhập',
      'EXPORT' => 'Xuất dữ liệu',
      'REVOKE' => 'Thu hồi',
      _ => action,
    };

String auditObjectTypeLabel(String objectType) => switch (objectType) {
      'BRANCH' => 'Chi nhánh',
      'MEMBERSHIP' => 'Nhân sự',
      'BUSINESS' => 'Cơ sở',
      'AUDIT_LOG' => 'Nhật ký thao tác',
      'STAFF_INVITATION' => 'Lời mời nhân sự',
      'QR_CODE' => 'Mã QR',
      'COMPLAINT' => 'Khiếu nại',
      'REVIEW' => 'Đánh giá Google',
      'REVIEW_REPLY' => 'Trả lời đánh giá',
      'REPLY_TEMPLATE' => 'Mẫu trả lời',
      'AUTO_REPLY_RULE' => 'Tự động trả lời',
      'REVIEW_PLATFORMS' => 'Kênh đánh giá',
      'FUNNEL_KEYWORD' => 'Từ khoá phễu',
      'FUNNEL_ROUTING_RULE' => 'Phân luồng phễu',
      'REWARD_SETTINGS' => 'Khuyến mãi & quà',
      'VOUCHER' => 'Voucher',
      'VOUCHER_REDEMPTION' => 'Đổi voucher',
      'SHIFT' => 'Ca làm việc',
      'KPI_SETTINGS' => 'Thiết lập KPI',
      'KPI_LEADERBOARD' => 'Bảng đua KPI',
      _ => objectType,
    };
