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
  ('VOUCHER_PERCENT', 'Voucher giảm % lần sau'),
  ('VOUCHER_FREE_ITEM', 'Voucher tặng món lần sau'),
  ('PHYSICAL_GIFT', 'Quà hiện vật'),
  ('BILL_DISCOUNT', 'Giảm trực tiếp vào hóa đơn'),
];

String rewardTypeLabel(String type) => switch (type) {
      'VOUCHER_PERCENT' => 'Voucher giảm % lần sau',
      'VOUCHER_FREE_ITEM' => 'Voucher tặng món lần sau',
      'PHYSICAL_GIFT' => 'Quà hiện vật',
      'BILL_DISCOUNT' => 'Giảm trực tiếp vào hóa đơn',
      _ => type,
    };

String rewardValueLabel(Reward reward) => switch (reward.type) {
      'VOUCHER_PERCENT' => '${reward.value}%',
      'VOUCHER_FREE_ITEM' || 'PHYSICAL_GIFT' => '${reward.value} phần',
      'BILL_DISCOUNT' => '${reward.value}đ',
      _ => reward.value.toString(),
    };
