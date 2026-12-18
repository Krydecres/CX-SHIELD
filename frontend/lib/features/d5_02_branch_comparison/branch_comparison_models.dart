/// Dữ liệu D5-02 · So sánh chi nhánh (E3.2). Tỷ lệ là phần trăm 0–100, null khi chưa có mẫu.
class BranchMetrics {
  const BranchMetrics({
    required this.branchId,
    required this.branchCode,
    required this.branchName,
    required this.scanCount,
    required this.ratedCount,
    required this.satisfiedCount,
    this.satisfactionRate,
    required this.redirectCount,
    this.redirectRate,
    required this.complaintCount,
    required this.resolvedCount,
    this.resolvedRate,
    this.avgResolveMinutes,
    required this.rank,
  });

  factory BranchMetrics.fromJson(Map<String, dynamic> json) => BranchMetrics(
        branchId: json['branchId'] as String,
        branchCode: json['branchCode'] as String? ?? '',
        branchName: json['branchName'] as String? ?? '',
        scanCount: json['scanCount'] as int? ?? 0,
        ratedCount: json['ratedCount'] as int? ?? 0,
        satisfiedCount: json['satisfiedCount'] as int? ?? 0,
        satisfactionRate: (json['satisfactionRate'] as num?)?.toDouble(),
        redirectCount: json['redirectCount'] as int? ?? 0,
        redirectRate: (json['redirectRate'] as num?)?.toDouble(),
        complaintCount: json['complaintCount'] as int? ?? 0,
        resolvedCount: json['resolvedCount'] as int? ?? 0,
        resolvedRate: (json['resolvedRate'] as num?)?.toDouble(),
        avgResolveMinutes: (json['avgResolveMinutes'] as num?)?.toDouble(),
        rank: json['rank'] as int? ?? 0,
      );

  final String branchId;
  final String branchCode;
  final String branchName;
  final int scanCount;
  final int ratedCount;
  final int satisfiedCount;
  final double? satisfactionRate;
  final int redirectCount;
  final double? redirectRate;
  final int complaintCount;
  final int resolvedCount;
  final double? resolvedRate;
  final double? avgResolveMinutes;
  final int rank;
}

class ComparisonTotals {
  const ComparisonTotals({
    required this.scanCount,
    required this.ratedCount,
    this.satisfactionRate,
    this.redirectRate,
    required this.complaintCount,
    this.resolvedRate,
    this.avgResolveMinutes,
  });

  factory ComparisonTotals.fromJson(Map<String, dynamic> json) => ComparisonTotals(
        scanCount: json['scanCount'] as int? ?? 0,
        ratedCount: json['ratedCount'] as int? ?? 0,
        satisfactionRate: (json['satisfactionRate'] as num?)?.toDouble(),
        redirectRate: (json['redirectRate'] as num?)?.toDouble(),
        complaintCount: json['complaintCount'] as int? ?? 0,
        resolvedRate: (json['resolvedRate'] as num?)?.toDouble(),
        avgResolveMinutes: (json['avgResolveMinutes'] as num?)?.toDouble(),
      );

  final int scanCount;
  final int ratedCount;
  final double? satisfactionRate;
  final double? redirectRate;
  final int complaintCount;
  final double? resolvedRate;
  final double? avgResolveMinutes;
}

class BranchComparison {
  const BranchComparison({required this.from, required this.to, required this.totals, required this.branches});

  factory BranchComparison.fromJson(Map<String, dynamic> json) => BranchComparison(
        from: DateTime.parse(json['from'] as String),
        to: DateTime.parse(json['to'] as String),
        totals: ComparisonTotals.fromJson(json['totals'] as Map<String, dynamic>),
        branches: (json['branches'] as List<dynamic>? ?? const [])
            .map((e) => BranchMetrics.fromJson(e as Map<String, dynamic>))
            .toList(),
      );

  final DateTime from;
  final DateTime to;
  final ComparisonTotals totals;
  final List<BranchMetrics> branches;
}

enum ComparisonRange {
  days7('7 ngày qua', 7),
  days30('30 ngày qua', 30),
  days90('90 ngày qua', 90);

  const ComparisonRange(this.label, this.days);

  final String label;
  final int days;
}

/// Thời gian xử lý: "45 phút", "2,5 giờ", "1,2 ngày"; chưa có thì "—".
String formatDuration(double? minutes) {
  if (minutes == null) return '—';
  String dec(double v) {
    final t = v == v.roundToDouble() ? v.toStringAsFixed(0) : v.toStringAsFixed(1);
    return t.replaceAll('.', ',');
  }

  if (minutes < 60) return '${minutes.round()} phút';
  if (minutes < 60 * 24) return '${dec(minutes / 60)} giờ';
  return '${dec(minutes / 60 / 24)} ngày';
}
