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
