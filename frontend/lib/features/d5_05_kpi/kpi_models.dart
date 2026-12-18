/// Dữ liệu D5-05 · KPI nhân viên & bảng đua top ca (E11.2).
const kpiComponents = ['reviewRate', 'satisfaction', 'complaintResolution'];

const kpiComponentLabels = {
  'reviewRate': 'Tỷ lệ xin đánh giá',
  'satisfaction': 'Tỷ lệ hài lòng (4–5 sao)',
  'complaintResolution': 'Xử lý khiếu nại triệt để',
};

enum KpiScope {
  shift('SHIFT', 'Theo ca'),
  staff('STAFF', 'Theo nhân viên'),
  area('AREA', 'Theo khu vực');

  const KpiScope(this.code, this.label);

  final String code;
  final String label;
}

enum KpiPeriod {
  week('WEEK', 'Tuần'),
  month('MONTH', 'Tháng');

  const KpiPeriod(this.code, this.label);

  final String code;
  final String label;
}

class KpiSettings {
  const KpiSettings({
    required this.scope,
    required this.weights,
    required this.reviewRateTarget,
    required this.bonusFund,
    required this.reopenPenalty,
    required this.notifyZalo,
  });

  factory KpiSettings.fromJson(Map<String, dynamic> json) => KpiSettings(
        scope: json['scope'] as String? ?? 'SHIFT',
        weights: {
          for (final e in (json['weights'] as Map<String, dynamic>? ?? const {}).entries) e.key: (e.value as num).toInt(),
        },
        reviewRateTarget: (json['reviewRateTarget'] as num?)?.toDouble() ?? 30,
        bonusFund: (json['bonusFund'] as num?)?.toInt() ?? 0,
        reopenPenalty: (json['reopenPenalty'] as num?)?.toInt() ?? 10,
        notifyZalo: json['notifyZalo'] as bool? ?? false,
      );

  Map<String, dynamic> toJson() => {
        'scope': scope,
        'weights': weights,
        'reviewRateTarget': reviewRateTarget,
        'bonusFund': bonusFund,
        'reopenPenalty': reopenPenalty,
        'notifyZalo': notifyZalo,
      };

  final String scope;
  final Map<String, int> weights;
  final double reviewRateTarget;
  final int bonusFund;
  final int reopenPenalty;
  final bool notifyZalo;
}

class KpiEntry {
  const KpiEntry({
    required this.rank,
    required this.name,
    this.detail,
    this.score,
    this.reviewRate,
    this.satisfactionRate,
    this.complaintScore,
    required this.transactions,
    required this.ratings,
    required this.complaints,
    required this.reopened,
    required this.bonus,
  });

  factory KpiEntry.fromJson(Map<String, dynamic> json) => KpiEntry(
        rank: json['rank'] as int? ?? 0,
        name: json['name'] as String? ?? '',
        detail: json['detail'] as String?,
        score: (json['score'] as num?)?.toDouble(),
        reviewRate: (json['reviewRate'] as num?)?.toDouble(),
        satisfactionRate: (json['satisfactionRate'] as num?)?.toDouble(),
        complaintScore: (json['complaintScore'] as num?)?.toDouble(),
        transactions: json['transactions'] as int? ?? 0,
        ratings: json['ratings'] as int? ?? 0,
        complaints: json['complaints'] as int? ?? 0,
        reopened: json['reopened'] as int? ?? 0,
        bonus: (json['bonus'] as num?)?.toInt() ?? 0,
      );

  final int rank;
  final String name;
  final String? detail;
  final double? score;
  final double? reviewRate;
  final double? satisfactionRate;
  final double? complaintScore;
  final int transactions;
  final int ratings;
  final int complaints;
  final int reopened;
  final int bonus;
}

class KpiLeaderboard {
  const KpiLeaderboard({required this.from, required this.to, required this.settings, required this.entries});

  factory KpiLeaderboard.fromJson(Map<String, dynamic> json) => KpiLeaderboard(
        from: DateTime.parse(json['from'] as String),
        to: DateTime.parse(json['to'] as String),
        settings: KpiSettings.fromJson(json['settings'] as Map<String, dynamic>),
        entries: (json['entries'] as List<dynamic>? ?? const [])
            .map((e) => KpiEntry.fromJson(e as Map<String, dynamic>))
            .toList(),
      );

  final DateTime from;
  final DateTime to;
  final KpiSettings settings;
  final List<KpiEntry> entries;
}

String formatDay(DateTime d) => '${d.day.toString().padLeft(2, '0')}/${d.month.toString().padLeft(2, '0')}/${d.year}';
