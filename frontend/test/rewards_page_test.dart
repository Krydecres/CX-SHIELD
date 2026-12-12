import 'package:flutter_test/flutter_test.dart';
import 'package:cx_shield_frontend/features/d6_01_rewards/reward_models.dart';

void main() {
  group('Reward models (SCRUM-561)', () {
    test('Reward.fromJson parses valid payload', () {
      final reward = Reward.fromJson({
        'id': 'r1',
        'businessId': 'b1',
        'name': 'Giảm 10%',
        'type': 'DISCOUNT_PERCENT',
        'value': 10,
        'quantityLimit': 50,
        'expiresAt': '2027-01-01T00:00:00Z',
        'conditions': 'Hóa đơn từ 100k',
        'pointsCost': 0,
        'createdAt': '2026-01-01T00:00:00Z',
        'updatedAt': '2026-01-01T00:00:00Z',
      });

      expect(reward.id, 'r1');
      expect(reward.name, 'Giảm 10%');
      expect(reward.type, 'DISCOUNT_PERCENT');
      expect(reward.value, 10);
      expect(reward.conditions, 'Hóa đơn từ 100k');
    });

    test('RewardInput.toJson serializes fields', () {
      const input = RewardInput(
        name: 'Tặng trà đá',
        type: 'FREE_ITEM',
        value: 1,
        quantityLimit: 20,
        expiresAt: '2027-01-01T00:00:00Z',
        conditions: 'Áp dụng tại quầy',
        pointsCost: 0,
      );

      final json = input.toJson();
      expect(json['name'], 'Tặng trà đá');
      expect(json['type'], 'FREE_ITEM');
      expect(json['value'], 1);
      expect(json['conditions'], 'Áp dụng tại quầy');
    });
  });
}
