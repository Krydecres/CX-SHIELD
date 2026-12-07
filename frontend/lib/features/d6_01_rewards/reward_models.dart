class Reward {
  const Reward({
    required this.id,
    required this.businessId,
    required this.name,
    required this.type,
    required this.value,
    this.quantityLimit,
    this.expiresAt,
    this.conditions,
    required this.pointsCost,
    this.createdAt,
    this.updatedAt,
  });

  factory Reward.fromJson(Map<String, dynamic> json) => Reward(
        id: json['id'] as String,
        businessId: json['businessId'] as String,
        name: json['name'] as String,
        type: json['type'] as String,
        value: (json['value'] as num).toInt(),
        quantityLimit: (json['quantityLimit'] as num?)?.toInt(),
        expiresAt: json['expiresAt'] as String?,
        conditions: json['conditions'] as String?,
        pointsCost: (json['pointsCost'] as num?)?.toInt() ?? 0,
        createdAt: json['createdAt'] as String?,
        updatedAt: json['updatedAt'] as String?,
      );

  final String id;
  final String businessId;
  final String name;
  final String type;
  final int value;
  final int? quantityLimit;
  final String? expiresAt;
  final String? conditions;
  final int pointsCost;
  final String? createdAt;
  final String? updatedAt;
}

class RewardInput {
  const RewardInput({
    required this.name,
    required this.type,
    required this.value,
    this.quantityLimit,
    this.expiresAt,
    this.conditions,
    this.pointsCost = 0,
  });

  final String name;
  final String type;
  final int value;
  final int? quantityLimit;
  final String? expiresAt;
  final String? conditions;
  final int pointsCost;

  Map<String, dynamic> toJson() => {
        'name': name,
        'type': type,
        'value': value,
        'quantityLimit': quantityLimit,
        'expiresAt': expiresAt,
        'conditions': conditions,
        'pointsCost': pointsCost,
      };
}

const rewardTypeOptions = <(String, String)>[
  ('DISCOUNT_PERCENT', 'Voucher giảm % lần sau'),
  ('FREE_ITEM', 'Voucher tặng món lần sau'),
  ('GIFT', 'Quà hiện vật'),
  ('DISCOUNT_AMOUNT', 'Giảm trực tiếp vào hóa đơn'),
];

String rewardTypeLabel(String type) => switch (type) {
      'DISCOUNT_PERCENT' => 'Voucher giảm % lần sau',
      'FREE_ITEM' => 'Voucher tặng món lần sau',
      'GIFT' => 'Quà hiện vật',
      'DISCOUNT_AMOUNT' => 'Giảm trực tiếp vào hóa đơn',
      _ => type,
    };

String rewardValueLabel(Reward reward) => switch (reward.type) {
      'DISCOUNT_PERCENT' => '${reward.value}%',
      'FREE_ITEM' || 'GIFT' => '${reward.value} phần',
      'DISCOUNT_AMOUNT' => '${reward.value}đ',
      _ => reward.value.toString(),
    };
