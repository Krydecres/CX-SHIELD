class BrandSettingsModel {
  const BrandSettingsModel({
    required this.businessId,
    this.logoUrl,
    required this.primaryColor,
    this.thankYouMessage,
  });

  final String businessId;
  final String? logoUrl;
  final String primaryColor;
  final String? thankYouMessage;

  factory BrandSettingsModel.fromJson(Map<String, dynamic> json) {
    return BrandSettingsModel(
      businessId: json['businessId'] as String? ?? '',
      logoUrl: json['logoUrl'] as String?,
      primaryColor: json['primaryColor'] as String? ?? '#1E40AF',
      thankYouMessage: json['thankYouMessage'] as String?,
    );
  }
}
