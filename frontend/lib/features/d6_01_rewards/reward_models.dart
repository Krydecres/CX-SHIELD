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
    this.maxClaimsPerPhone = 1,
    this.claimWindowDays = 30,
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
        // SCRUM-167 (E19.2): giới hạn tần suất nhận voucher theo SĐT (mặc định 1 lần / 30 ngày).
        maxClaimsPerPhone: (json['maxClaimsPerPhone'] as num?)?.toInt() ?? 1,
        claimWindowDays: (json['claimWindowDays'] as num?)?.toInt() ?? 30,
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
  final int maxClaimsPerPhone;
  final int claimWindowDays;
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
    this.maxClaimsPerPhone = 1,
    this.claimWindowDays = 30,
  });

  final String name;
  final String type;
  final int value;
  final int? quantityLimit;
  final String? expiresAt;
  final String? conditions;
  final int pointsCost;
  final int maxClaimsPerPhone;
  final int claimWindowDays;

  Map<String, dynamic> toJson() => {
        'name': name,
        'type': type,
        'value': value,
        'quantityLimit': quantityLimit,
        'expiresAt': expiresAt,
        'conditions': conditions,
        'pointsCost': pointsCost,
        'maxClaimsPerPhone': maxClaimsPerPhone,
        'claimWindowDays': claimWindowDays,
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
