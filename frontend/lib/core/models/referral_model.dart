class ReferralModel {
  final String referralCode;
  final String referralUrl;
  final String? createdAt;

  const ReferralModel({
    required this.referralCode,
    required this.referralUrl,
    this.createdAt,
  });

  factory ReferralModel.fromJson(Map<String, dynamic> json) {
    return ReferralModel(
      referralCode: json['referralCode']?.toString() ?? '',
      referralUrl: json['referralUrl']?.toString() ?? '',
      createdAt: json['createdAt']?.toString(),
    );
  }
}
