import '../../core/api/api_client.dart';

/// E35.1 / SCRUM-475 — thiết bị di động đã đăng ký nhận thông báo.
class PushDevice {
  const PushDevice({
    required this.id,
    required this.deviceId,
    required this.platform,
    this.appVersion,
    this.lastActiveAt,
    this.hasPushToken = false,
  });

  factory PushDevice.fromJson(Map<String, dynamic> json) => PushDevice(
    id: json['id'] as String? ?? '',
    deviceId: json['deviceId'] as String? ?? '',
    platform: json['platform'] as String? ?? '',
    appVersion: json['appVersion'] as String?,
    lastActiveAt: json['lastActiveAt'] is String
        ? DateTime.tryParse(json['lastActiveAt'] as String)?.toLocal()
        : null,
    hasPushToken: json['hasPushToken'] == true,
  );

  final String id;
  final String deviceId;
  final String platform;
  final String? appVersion;
  final DateTime? lastActiveAt;
  final bool hasPushToken;
}

/// Gọi API thiết bị di động. Lỗi mạng không được chặn luồng đăng nhập.
class PushDeviceApi {
  PushDeviceApi(this.client);

  final ApiClient client;

  static dynamic _unwrap(dynamic json) {
    if (json is Map<String, dynamic> && json['data'] != null) return json['data'];
    return json;
  }

  Future<PushDevice> register({
    required String deviceId,
    required String platform,
    String? appVersion,
    String? pushToken,
  }) async {
    final data = _unwrap(
      await client.post('/push/devices', {
        'deviceId': deviceId,
        'platform': platform,
        'appVersion': ?appVersion,
        'pushToken': ?pushToken,
      }),
    );
    return PushDevice.fromJson(data as Map<String, dynamic>);
  }

  Future<List<PushDevice>> list() async {
    final data = _unwrap(await client.get('/push/devices'));
    return (data as List<dynamic>? ?? const [])
        .map((item) => PushDevice.fromJson(item as Map<String, dynamic>))
        .toList();
  }

  Future<void> revoke(String deviceId) async {
    await client.delete('/push/devices/${Uri.encodeComponent(deviceId)}');
  }
}
