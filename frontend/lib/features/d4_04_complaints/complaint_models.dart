class ComplaintTicket {
  const ComplaintTicket({
    required this.id,
    required this.status,
    required this.priority,
    this.assignedToUserId,
    this.resolutionNote,
    this.compensationVoucherId,
    this.updatedAt,
  });

  factory ComplaintTicket.fromJson(Map<String, dynamic> json) =>
      ComplaintTicket(
        id: json['id'] as String? ?? '',
        status: json['status'] as String? ?? 'NEW',
        priority: json['priority'] as String? ?? 'NORMAL',
        assignedToUserId: json['assignedToUserId'] as String?,
        resolutionNote: json['resolutionNote'] as String?,
        compensationVoucherId: json['compensationVoucherId'] as String?,
        updatedAt: _date(json['updatedAt']),
      );

  final String id;
  final String status;
  final String priority;
  final String? assignedToUserId;
  final String? resolutionNote;
  final String? compensationVoucherId;
  final DateTime? updatedAt;
}

class ComplaintItem {
  const ComplaintItem({
    required this.id,
    required this.responseId,
    required this.starRating,
    required this.status,
    required this.urgentCallback,
    this.branchId,
    this.ratedAt,
    this.submittedAt,
    this.tableCode,
    this.customerPhone,
    this.commentText,
    this.transcriptText,
    this.sttStatus,
    this.voiceRecordUrl,
    this.urgencyLevel,
    this.ticket,
  });

  factory ComplaintItem.fromJson(Map<String, dynamic> json) {
    final ticket = json['ticket'] as Map<String, dynamic>?;
    return ComplaintItem(
      id: json['id'] as String? ?? '',
      branchId: json['branchId'] as String?,
      responseId: json['responseId'] as String? ?? '',
      starRating: json['starRating'] as int? ?? 0,
      ratedAt: _date(json['ratedAt']),
      submittedAt: _date(json['submittedAt']),
      tableCode: json['tableCode'] as String?,
      customerPhone: json['customerPhone'] as String?,
      commentText: json['commentText'] as String?,
      transcriptText: json['transcriptText'] as String?,
      sttStatus: json['sttStatus'] as String?,
      voiceRecordUrl: json['voiceRecordUrl'] as String?,
      urgentCallback: json['urgentCallback'] as bool? ?? false,
      urgencyLevel: json['urgencyLevel'] as int?,
      status: json['status'] as String? ?? 'NEW',
      ticket: ticket == null ? null : ComplaintTicket.fromJson(ticket),
    );
  }

  final String id;
  final String? branchId;
  final String responseId;
  final int starRating;
  final DateTime? ratedAt;
  final DateTime? submittedAt;
  final String? tableCode;
  final String? customerPhone;
  final String? commentText;
  final String? transcriptText;
  final String? sttStatus;
  final String? voiceRecordUrl;
  final bool urgentCallback;
  final int? urgencyLevel;
  final String status;
  final ComplaintTicket? ticket;
}

class ComplaintStaff {
  const ComplaintStaff({
    required this.userId,
    required this.name,
    required this.role,
    required this.branchIds,
    required this.active,
  });

  factory ComplaintStaff.fromJson(Map<String, dynamic> json) => ComplaintStaff(
    userId: json['userId'] as String? ?? '',
    name: (json['fullName'] as String?)?.trim().isNotEmpty == true
        ? json['fullName'] as String
        : json['email'] as String? ?? 'Nhân sự',
    role: json['role'] as String? ?? '',
    branchIds: (json['branchIds'] as List<dynamic>? ?? [])
        .map((id) => id.toString())
        .toSet(),
    active: json['status'] == 'ACTIVE',
  );

  final String userId;
  final String name;
  final String role;
  final Set<String> branchIds;
  final bool active;
}

DateTime? _date(dynamic value) => value is String && value.isNotEmpty
    ? DateTime.tryParse(value)?.toLocal()
    : null;
