/// Phiên bản A/B được chia cho lượt khảo sát này (D6-09).
class AbVariantModel {
  const AbVariantModel({
    required this.id,
    required this.headlineText,
    required this.ctaText,
    required this.buttonPosition,
  });

  final String id;
  final String headlineText;
  final String ctaText;

  /// TOP, BOTTOM hoặc STICKY_BOTTOM.
  final String buttonPosition;

  factory AbVariantModel.fromJson(Map<String, dynamic> json) => AbVariantModel(
        id: json['id'] as String? ?? '',
        headlineText: json['headlineText'] as String? ?? '',
        ctaText: json['ctaText'] as String? ?? '',
        buttonPosition: json['buttonPosition'] as String? ?? 'BOTTOM',
      );
}
