import '../../core/api/api_client.dart';
import 'reward_models.dart';

class RewardApi {
  RewardApi(this._api);

  final ApiClient _api;

  Future<List<Reward>> list(String businessId) async {
    final rows = await _api.get('/businesses/$businessId/rewards') as List<dynamic>;
    return rows.map((row) => Reward.fromJson(row as Map<String, dynamic>)).toList();
  }

  Future<Reward> create(String businessId, RewardInput input) async {
    final response = await _api.post('/businesses/$businessId/rewards', input.toJson()) as Map<String, dynamic>;
    return Reward.fromJson(response);
  }

  Future<Reward> update(String businessId, String rewardId, RewardInput input) async {
    final response =
        await _api.put('/businesses/$businessId/rewards/$rewardId', input.toJson()) as Map<String, dynamic>;
    return Reward.fromJson(response);
  }

  /// SCRUM-620 (E9.1): đọc & cập nhật thời gian trễ gửi tin cảm ơn (0–1440 phút).
  Future<int> getThankYouDelay(String businessId) async {
    final response = await _api.get('/businesses/$businessId/reward-settings') as Map<String, dynamic>;
    return (response['thankYouDelayMinutes'] as num?)?.toInt() ?? 0;
  }

  Future<int> updateThankYouDelay(String businessId, int delayMinutes) async {
    final response = await _api.put(
      '/businesses/$businessId/reward-settings',
      {'thankYouDelayMinutes': delayMinutes},
    ) as Map<String, dynamic>;
    return (response['thankYouDelayMinutes'] as num?)?.toInt() ?? delayMinutes;
  }
}
