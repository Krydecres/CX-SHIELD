class ApiKeyItem {
  const ApiKeyItem({
    required this.id,
    required this.businessId,
    required this.branchId,
    required this.name,
    required this.keyPrefix,
    required this.status,
    required this.createdAt,
    this.lastUsedAt,
    this.revokedAt,
  });

  final String id;
  final String businessId;
  final String branchId;
  final String name;
  final String keyPrefix;
  final String status;
  final DateTime createdAt;
  final DateTime? lastUsedAt;
  final DateTime? revokedAt;

  bool get isActive => status == 'ACTIVE';

  factory ApiKeyItem.fromJson(Map<String, dynamic> json) {
    return ApiKeyItem(
      id: json['id'] as String,
      businessId: json['businessId'] as String,
      branchId: json['branchId'] as String,
      name: json['name'] as String? ?? '',
      keyPrefix: json['keyPrefix'] as String? ?? '',
      status: json['status'] as String? ?? 'ACTIVE',
      createdAt: DateTime.parse(json['createdAt'] as String),
      lastUsedAt: json['lastUsedAt'] != null ? DateTime.parse(json['lastUsedAt'] as String) : null,
      revokedAt: json['revokedAt'] != null ? DateTime.parse(json['revokedAt'] as String) : null,
    );
  }
}

class CreatedApiKey {
  const CreatedApiKey({
    required this.id,
    required this.businessId,
    required this.branchId,
    required this.name,
    required this.keyPrefix,
    required this.plainKey,
    required this.status,
    required this.createdAt,
  });

  final String id;
  final String businessId;
  final String branchId;
  final String name;
  final String keyPrefix;
  final String plainKey;
  final String status;
  final DateTime createdAt;

  factory CreatedApiKey.fromJson(Map<String, dynamic> json) {
    return CreatedApiKey(
      id: json['id'] as String,
      businessId: json['businessId'] as String,
      branchId: json['branchId'] as String,
      name: json['name'] as String? ?? '',
      keyPrefix: json['keyPrefix'] as String? ?? '',
      plainKey: json['plainKey'] as String? ?? '',
      status: json['status'] as String? ?? 'ACTIVE',
      createdAt: DateTime.parse(json['createdAt'] as String),
    );
  }
}

class ApiRequestLogItem {
  const ApiRequestLogItem({
    required this.id,
    this.apiKeyId,
    this.businessId,
    this.branchId,
    required this.httpMethod,
    required this.endpoint,
    required this.httpStatus,
    required this.isSuccess,
    this.ipAddress,
    this.errorMessage,
    required this.createdAt,
  });

  final String id;
  final String? apiKeyId;
  final String? businessId;
  final String? branchId;
  final String httpMethod;
  final String endpoint;
  final int httpStatus;
  final bool isSuccess;
  final String? ipAddress;
  final String? errorMessage;
  final DateTime createdAt;

  factory ApiRequestLogItem.fromJson(Map<String, dynamic> json) {
    return ApiRequestLogItem(
      id: json['id'] as String,
      apiKeyId: json['apiKeyId'] as String?,
      businessId: json['businessId'] as String?,
      branchId: json['branchId'] as String?,
      httpMethod: json['httpMethod'] as String? ?? 'GET',
      endpoint: json['endpoint'] as String? ?? '',
      httpStatus: (json['httpStatus'] as num?)?.toInt() ?? 0,
      isSuccess: json['isSuccess'] as bool? ?? false,
      ipAddress: json['ipAddress'] as String?,
      errorMessage: json['errorMessage'] as String?,
      createdAt: DateTime.parse(json['createdAt'] as String),
    );
  }
}
