class ReviewPlatformItem {
  const ReviewPlatformItem({
    this.id,
    required this.platformName,
    this.googlePlaceId,
    this.reviewDirectUrl,
    this.placeName,
    this.placeAddress,
    this.connectionStatus,
    required this.routingWeightPercent,
    required this.isActive,
  });

  final String? id;
  final String platformName;
  final String? googlePlaceId;
  final String? reviewDirectUrl;
  final String? placeName;
  final String? placeAddress;
  final String? connectionStatus;
  final double routingWeightPercent;
  final bool isActive;

  factory ReviewPlatformItem.fromJson(Map<String, dynamic> json) {
    return ReviewPlatformItem(
      id: json['id'] as String?,
      platformName: json['platformName'] as String? ?? 'Google Maps',
      googlePlaceId: json['googlePlaceId'] as String?,
      reviewDirectUrl: json['reviewDirectUrl'] as String?,
      placeName: json['placeName'] as String?,
      placeAddress: json['placeAddress'] as String?,
      connectionStatus: json['connectionStatus'] as String?,
      routingWeightPercent: (json['routingWeightPercent'] as num?)?.toDouble() ?? 100.0,
      isActive: json['isActive'] as bool? ?? false,
    );
  }

  Map<String, dynamic> toJson() {
    return {
      if (id != null) 'id': id,
      'platformName': platformName,
      if (googlePlaceId != null && googlePlaceId!.isNotEmpty) 'googlePlaceId': googlePlaceId,
      'reviewDirectUrl': reviewDirectUrl ?? '',
      if (placeName != null && placeName!.isNotEmpty) 'placeName': placeName,
      if (placeAddress != null && placeAddress!.isNotEmpty) 'placeAddress': placeAddress,
      'routingWeightPercent': routingWeightPercent,
      'isActive': isActive,
    };
  }

  ReviewPlatformItem copyWith({
    String? id,
    String? platformName,
    String? googlePlaceId,
    String? reviewDirectUrl,
    String? placeName,
    String? placeAddress,
    String? connectionStatus,
    double? routingWeightPercent,
    bool? isActive,
  }) {
    return ReviewPlatformItem(
      id: id ?? this.id,
      platformName: platformName ?? this.platformName,
      googlePlaceId: googlePlaceId ?? this.googlePlaceId,
      reviewDirectUrl: reviewDirectUrl ?? this.reviewDirectUrl,
      placeName: placeName ?? this.placeName,
      placeAddress: placeAddress ?? this.placeAddress,
      connectionStatus: connectionStatus ?? this.connectionStatus,
      routingWeightPercent: routingWeightPercent ?? this.routingWeightPercent,
      isActive: isActive ?? this.isActive,
    );
  }
}

const supportedReviewPlatforms = [
  'Google Maps',
  'TripAdvisor',
  'Fanpage',
  'Bing Maps',
  'Apple Maps',
];

/// SCRUM-302 (E21.2): Thống kê phân bổ thực tế so với tỷ lệ % đã cấu hình trên từng nền tảng.
class PlatformDistributionItem {
  const PlatformDistributionItem({
    required this.platformId,
    required this.platformName,
    required this.isActive,
    required this.configuredWeightPercent,
    required this.assignedCount,
    required this.redirectClickedCount,
    required this.actualSharePercent,
  });

  final String platformId;
  final String platformName;
  final bool isActive;
  final double configuredWeightPercent;
  final int assignedCount;
  final int redirectClickedCount;
  final double actualSharePercent;

  factory PlatformDistributionItem.fromJson(Map<String, dynamic> json) {
    return PlatformDistributionItem(
      platformId: json['platformId'] as String? ?? '',
      platformName: json['platformName'] as String? ?? '',
      isActive: json['isActive'] as bool? ?? false,
      configuredWeightPercent: (json['configuredWeightPercent'] as num?)?.toDouble() ?? 0.0,
      assignedCount: (json['assignedCount'] as num?)?.toInt() ?? 0,
      redirectClickedCount: (json['redirectClickedCount'] as num?)?.toInt() ?? 0,
      actualSharePercent: (json['actualSharePercent'] as num?)?.toDouble() ?? 0.0,
    );
  }
}

class PlatformDistributionSummary {
  const PlatformDistributionSummary({
    required this.branchId,
    required this.totalAssigned,
    required this.totalRedirectClicks,
    required this.items,
  });

  final String branchId;
  final int totalAssigned;
  final int totalRedirectClicks;
  final List<PlatformDistributionItem> items;

  factory PlatformDistributionSummary.fromJson(Map<String, dynamic> json) {
    final list = json['items'] as List<dynamic>? ?? const [];
    return PlatformDistributionSummary(
      branchId: json['branchId'] as String? ?? '',
      totalAssigned: (json['totalAssigned'] as num?)?.toInt() ?? 0,
      totalRedirectClicks: (json['totalRedirectClicks'] as num?)?.toInt() ?? 0,
      items: list
          .map((e) => PlatformDistributionItem.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }
}
