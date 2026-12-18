class ReviewWidgetModel {
  const ReviewWidgetModel({
    required this.id,
    required this.businessId,
    required this.layout,
    required this.minRating,
    required this.embedToken,
    this.branchId,
  });

  factory ReviewWidgetModel.fromJson(Map<String, dynamic> json) => ReviewWidgetModel(
        id: json['id'] as String,
        businessId: json['businessId'] as String? ?? json['business_id'] as String,
        branchId: json['branchId'] as String? ?? json['branch_id'] as String?,
        layout: json['layout'] as String? ?? 'CAROUSEL',
        minRating: (json['minRating'] as num? ?? json['min_rating'] as num?)?.toInt() ?? 4,
        embedToken: json['embedToken'] as String? ?? json['embed_token'] as String,
      );

  final String id;
  final String businessId;
  final String? branchId;
  final String layout;
  final int minRating;
  final String embedToken;
}
