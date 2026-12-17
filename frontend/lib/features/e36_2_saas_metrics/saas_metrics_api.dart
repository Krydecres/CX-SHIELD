import '../../core/api/api_client.dart';

/// Nhãn gói dùng chung cho bảng chi tiết và thẻ "Theo gói" (SCRUM-626).
/// Không để mã thô CHUA_CO_GOI lọt ra giao diện.
String planDisplayLabel(String code) => code == 'CHUA_CO_GOI' ? 'Chưa có gói' : code;

/// D6-11 / E36.2 — một dòng chỉ số SaaS theo tháng, gói và kênh bán.
class SaasMetricRow {
  const SaasMetricRow({
    required this.month,
    required this.plan,
    required this.channel,
    this.channelLabel = '',
    this.mrr = 0,
    this.newBusinesses = 0,
    this.churned = 0,
    this.churnRate = 0,
    this.arpu = 0,
    this.activeBusinesses = 0,
  });

  factory SaasMetricRow.fromJson(Map<String, dynamic> json) => SaasMetricRow(
        month: json['month'] as String? ?? '',
        plan: json['plan'] as String? ?? 'CHUA_CO_GOI',
        channel: json['channel'] as String? ?? 'DIRECT',
        channelLabel: json['channelLabel'] as String? ?? '',
        mrr: (json['mrr'] as num?)?.toInt() ?? 0,
        newBusinesses: (json['newBusinesses'] as num?)?.toInt() ?? 0,
        churned: (json['churned'] as num?)?.toInt() ?? 0,
        churnRate: (json['churnRate'] as num?)?.toDouble() ?? 0,
        arpu: (json['arpu'] as num?)?.toInt() ?? 0,
        activeBusinesses: (json['activeBusinesses'] as num?)?.toInt() ?? 0,
      );

  final String month;
  final String plan;
  final String channel;
  final String channelLabel;
  final int mrr;
  final int newBusinesses;
  final int churned;
  final double churnRate;
  final int arpu;
  final int activeBusinesses;

  String get monthLabel {
    final parts = month.split('-');
    return parts.length >= 2 ? '${parts[1]}/${parts[0]}' : month;
  }

  String get planLabel => planDisplayLabel(plan);
}

class SaasMetrics {
  const SaasMetrics({
    this.months = 6,
    required this.summary,
    this.rows = const [],
    this.byPlan = const {},
    this.byChannel = const {},
    this.channelLabels = const {},
  });

  factory SaasMetrics.fromJson(Map<String, dynamic>? json) {
    if (json == null) return const SaasMetrics(summary: SaasMetricRow(month: '', plan: '', channel: ''));
    final labels = (json['channelLabels'] as Map<String, dynamic>? ?? {})
        .map((key, value) => MapEntry(key, value.toString()));
    return SaasMetrics(
      months: (json['months'] as num?)?.toInt() ?? 6,
      summary: SaasMetricRow.fromJson(json['summary'] as Map<String, dynamic>? ?? const {}),
      rows: (json['rows'] as List<dynamic>? ?? const [])
          .whereType<Map<String, dynamic>>()
          .map(SaasMetricRow.fromJson)
          .toList(),
      byPlan: _numbers(json['byPlan']),
      byChannel: _numbers(json['byChannel']),
      channelLabels: labels,
    );
  }

  final int months;
  final SaasMetricRow summary;
  final List<SaasMetricRow> rows;
  final Map<String, int> byPlan;
  final Map<String, int> byChannel;
  final Map<String, String> channelLabels;

  static Map<String, int> _numbers(Object? value) => (value as Map<String, dynamic>? ?? {})
      .map((key, amount) => MapEntry(key, (amount as num?)?.toInt() ?? 0));
}

class ChannelAssignment {
  const ChannelAssignment({
    required this.businessId,
    required this.name,
    required this.channel,
    this.channelLabel = '',
    this.note,
    this.updatedAt,
  });

  factory ChannelAssignment.fromJson(Map<String, dynamic> json) => ChannelAssignment(
        businessId: json['businessId'] as String? ?? '',
        name: json['name'] as String? ?? '—',
        channel: json['channel'] as String? ?? 'DIRECT',
        channelLabel: json['channelLabel'] as String? ?? '',
        note: json['note'] as String?,
        updatedAt: json['updatedAt'] as String?,
      );

  final String businessId;
  final String name;
  final String channel;
  final String channelLabel;
  final String? note;
  final String? updatedAt;
}

/// E36.2 — gọi API bảng điều khiển doanh thu SaaS (chỉ PLATFORM_ADMIN).
class SaasMetricsApi {
  SaasMetricsApi(this.client);

  final ApiClient client;

  static dynamic _unwrap(dynamic json) {
    if (json is Map<String, dynamic> && json['data'] != null) return json['data'];
    return json;
  }

  Future<SaasMetrics> dashboard({int months = 6}) async {
    final data = _unwrap(await client.get('/platform/saas-metrics?months=$months'));
    return SaasMetrics.fromJson(data as Map<String, dynamic>?);
  }

  Future<List<ChannelAssignment>> channels() async {
    final data = _unwrap(await client.get('/platform/saas-metrics/channels'));
    return (data as List<dynamic>? ?? const [])
        .whereType<Map<String, dynamic>>()
        .map(ChannelAssignment.fromJson)
        .toList();
  }

  Future<ChannelAssignment> assignChannel(String businessId, String channel, {String? note}) async {
    final data = _unwrap(await client.post('/platform/saas-metrics/channels/$businessId', {
      'channel': channel,
      'note': ?note,
    }));
    return ChannelAssignment.fromJson(data as Map<String, dynamic>);
  }
}
