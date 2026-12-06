class RewardOffer {
  const RewardOffer({
    required this.rewardId,
    required this.name,
    required this.type,
    required this.value,
    required this.voucherCode,
    this.conditions,
    this.expiresAt,
  });

  factory RewardOffer.fromJson(Map<String, dynamic> json) => RewardOffer(
        rewardId: json['rewardId'] as String,
        name: json['name'] as String,
        type: json['type'] as String,
        value: (json['value'] as num).toInt(),
        voucherCode: json['voucherCode'] as String,
        conditions: json['conditions'] as String?,
        expiresAt: json['expiresAt'] as String?,
      );

  final String rewardId;
  final String name;
  final String type;
  final int value;
  final String voucherCode;
  final String? conditions;
  final String? expiresAt;

  String get description => switch (type) {
        'VOUCHER_PERCENT' => 'Voucher giảm $value% cho lần mua tiếp theo: $name',
        'VOUCHER_FREE_ITEM' => 'Voucher tặng $value phần $name cho lần mua tiếp theo',
        'PHYSICAL_GIFT' => 'Quà hiện vật: $value phần $name',
        'BILL_DISCOUNT' => 'Giảm $valueđ vào hóa đơn hiện tại: $name',
        _ => name,
      };
}
