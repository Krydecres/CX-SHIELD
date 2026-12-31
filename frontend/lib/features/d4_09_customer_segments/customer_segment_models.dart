enum CustomerSegmentType {
  promoters('PROMOTERS', 'Promoters', 'Khách hàng hài lòng'),
  detractors('DETRACTORS', 'Detractors', 'Khách hàng có trải nghiệm xấu');

  const CustomerSegmentType(this.apiValue, this.label, this.subtitle);

  final String apiValue;
  final String label;
  final String subtitle;

  static CustomerSegmentType fromApi(String? raw) {
    return CustomerSegmentType.values.firstWhere(
      (e) => e.apiValue == raw,
      orElse: () => CustomerSegmentType.promoters,
    );
  }
}

class CustomerSegmentItem {
  const CustomerSegmentItem({
    required this.id,
    this.branchId,
    this.customerId,
    this.customerName,
    this.customerPhone,
    required this.segment,
    this.lastRating,
    required this.complaintCount,
    this.lastInteractionAt,
  });

  final String id;
  final String? branchId;
  final String? customerId;
  final String? customerName;
  final String? customerPhone;
  final CustomerSegmentType segment;
  final int? lastRating;
  final int complaintCount;
  final DateTime? lastInteractionAt;

  String get displayName {
    final name = customerName?.trim() ?? '';
    if (name.isNotEmpty) return name;
    final phone = customerPhone?.trim() ?? '';
    if (phone.isNotEmpty) return phone;
    return 'Khách hàng ẩn danh';
  }

  factory CustomerSegmentItem.fromJson(Map<String, dynamic> json) {
    return CustomerSegmentItem(
      id: (json['id'] ?? '').toString(),
      branchId: json['branchId']?.toString(),
      customerId: json['customerId']?.toString(),
      customerName: json['customerName']?.toString(),
      customerPhone: json['customerPhone']?.toString(),
      segment: CustomerSegmentType.fromApi(json['segment']?.toString()),
      lastRating: (json['lastRating'] as num?)?.toInt(),
      complaintCount: (json['complaintCount'] as num?)?.toInt() ?? 0,
      lastInteractionAt: json['lastInteractionAt'] != null
          ? DateTime.tryParse(json['lastInteractionAt'].toString())?.toLocal()
          : null,
    );
  }
}

class CustomerSegmentPage {
  const CustomerSegmentPage({
    required this.items,
    required this.page,
    required this.size,
    required this.totalElements,
    required this.totalPages,
  });

  final List<CustomerSegmentItem> items;
  final int page;
  final int size;
  final int totalElements;
  final int totalPages;

  factory CustomerSegmentPage.fromJson(Map<String, dynamic> json) {
    final rawItems = (json['items'] as List<dynamic>?) ?? const [];
    return CustomerSegmentPage(
      items: rawItems
          .whereType<Map<String, dynamic>>()
          .map(CustomerSegmentItem.fromJson)
          .toList(),
      page: (json['page'] as num?)?.toInt() ?? 0,
      size: (json['size'] as num?)?.toInt() ?? 20,
      totalElements: (json['totalElements'] as num?)?.toInt() ?? 0,
      totalPages: (json['totalPages'] as num?)?.toInt() ?? 0,
    );
  }
}

class CustomerComplaintItem {
  const CustomerComplaintItem({
    required this.feedbackId,
    this.branchId,
    this.commentText,
    required this.status,
    required this.urgencyLevel,
    required this.urgentCallback,
    this.submittedAt,
  });

  final String feedbackId;
  final String? branchId;
  final String? commentText;
  final String status;
  final int urgencyLevel;
  final bool urgentCallback;
  final DateTime? submittedAt;

  factory CustomerComplaintItem.fromJson(Map<String, dynamic> json) {
    return CustomerComplaintItem(
      feedbackId: (json['feedbackId'] ?? '').toString(),
      branchId: json['branchId']?.toString(),
      commentText: json['commentText']?.toString(),
      status: (json['status'] ?? 'NEW').toString(),
      urgencyLevel: (json['urgencyLevel'] as num?)?.toInt() ?? 1,
      urgentCallback: json['urgentCallback'] == true,
      submittedAt: json['submittedAt'] != null
          ? DateTime.tryParse(json['submittedAt'].toString())?.toLocal()
          : null,
    );
  }
}
