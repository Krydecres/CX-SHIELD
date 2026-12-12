class WebhookItem {
  const WebhookItem({
    required this.id,
    required this.businessId,
    required this.branchId,
    required this.name,
    required this.targetType,
    required this.endpointUrlMasked,
    this.authHeaderName,
    required this.hasAuthSecret,
    required this.events,
    required this.isActive,
    required this.createdAt,
    required this.updatedAt,
  });

  final String id;
  final String businessId;
  final String branchId;
  final String name;
  final String targetType;
  final String endpointUrlMasked;
  final String? authHeaderName;
  final bool hasAuthSecret;
  final List<String> events;
  final bool isActive;
  final DateTime createdAt;
  final DateTime updatedAt;

  factory WebhookItem.fromJson(Map<String, dynamic> json) {
    return WebhookItem(
      id: json['id'] as String,
      businessId: json['businessId'] as String,
      branchId: json['branchId'] as String,
      name: json['name'] as String,
      targetType: json['targetType'] as String,
      endpointUrlMasked: json['endpointUrlMasked'] as String? ?? '',
      authHeaderName: json['authHeaderName'] as String?,
      hasAuthSecret: json['hasAuthSecret'] as bool? ?? false,
      events: (json['events'] as List<dynamic>? ?? const [])
          .map((e) => e.toString())
          .toList(),
      isActive: json['isActive'] as bool? ?? true,
      createdAt: DateTime.parse(json['createdAt'] as String),
      updatedAt: DateTime.parse(json['updatedAt'] as String),
    );
  }
}

class WebhookDeliveryItem {
  const WebhookDeliveryItem({
    this.id,
    required this.webhookId,
    required this.eventType,
    required this.eventId,
    required this.status,
    this.httpStatus,
    required this.attemptCount,
    this.errorMessage,
    required this.createdAt,
    this.deliveredAt,
  });

  final String? id;
  final String webhookId;
  final String eventType;
  final String eventId;
  final String status;
  final int? httpStatus;
  final int attemptCount;
  final String? errorMessage;
  final DateTime createdAt;
  final DateTime? deliveredAt;

  factory WebhookDeliveryItem.fromJson(Map<String, dynamic> json) {
    return WebhookDeliveryItem(
      id: json['id'] as String?,
      webhookId: json['webhookId'] as String,
      eventType: json['eventType'] as String,
      eventId: json['eventId'] as String,
      status: json['status'] as String,
      httpStatus: json['httpStatus'] as int?,
      attemptCount: json['attemptCount'] as int? ?? 0,
      errorMessage: json['errorMessage'] as String?,
      createdAt: DateTime.parse(json['createdAt'] as String),
      deliveredAt: json['deliveredAt'] == null
          ? null
          : DateTime.parse(json['deliveredAt'] as String),
    );
  }
}
