/// Ca làm việc của chi nhánh (dùng ở D5-09 và D5-05).
class WorkShift {
  const WorkShift({
    required this.id,
    required this.name,
    required this.startTime,
    required this.endTime,
    this.overnight = false,
  });

  factory WorkShift.fromJson(Map<String, dynamic> json) => WorkShift(
        id: json['id'] as String,
        name: json['name'] as String? ?? '',
        startTime: json['startTime'] as String? ?? '',
        endTime: json['endTime'] as String? ?? '',
        overnight: json['overnight'] as bool? ?? false,
      );

  final String id;
  final String name;
  final String startTime;
  final String endTime;
  final bool overnight;

  String get range => '$startTime–$endTime${overnight ? ' (qua đêm)' : ''}';
}

/// Số liệu một ca hoặc một thu ngân. Tiền tính bằng VND, tỷ lệ là phần trăm 0–100 (null khi chưa có mẫu).
class GroupMetrics {
  const GroupMetrics({
    this.id,
    required this.name,
    this.detail,
    required this.transactionCount,
    required this.revenue,
    this.avgBill,
    required this.ratingCount,
    required this.fiveStarCount,
    this.fiveStarRate,
    this.satisfiedRate,
    this.avgStars,
    this.reviewRate,
  });

  factory GroupMetrics.fromJson(Map<String, dynamic> json) => GroupMetrics(
        id: json['id'] as String?,
        name: json['name'] as String? ?? '',
        detail: json['detail'] as String?,
        transactionCount: json['transactionCount'] as int? ?? 0,
        revenue: json['revenue'] as int? ?? 0,
        avgBill: json['avgBill'] as int?,
        ratingCount: json['ratingCount'] as int? ?? 0,
        fiveStarCount: json['fiveStarCount'] as int? ?? 0,
        fiveStarRate: (json['fiveStarRate'] as num?)?.toDouble(),
        satisfiedRate: (json['satisfiedRate'] as num?)?.toDouble(),
        avgStars: (json['avgStars'] as num?)?.toDouble(),
        reviewRate: (json['reviewRate'] as num?)?.toDouble(),
      );

  final String? id;
  final String name;
  final String? detail;
  final int transactionCount;
  final int revenue;
  final int? avgBill;
  final int ratingCount;
  final int fiveStarCount;
  final double? fiveStarRate;
  final double? satisfiedRate;
  final double? avgStars;
  final double? reviewRate;
}

class ShiftReport {
  const ShiftReport({required this.total, required this.shifts, required this.cashiers});

  factory ShiftReport.fromJson(Map<String, dynamic> json) => ShiftReport(
        total: GroupMetrics.fromJson(json['total'] as Map<String, dynamic>),
        shifts: _list(json['shifts']),
        cashiers: _list(json['cashiers']),
      );

  static List<GroupMetrics> _list(Object? raw) =>
      (raw as List<dynamic>? ?? const []).map((e) => GroupMetrics.fromJson(e as Map<String, dynamic>)).toList();

  final GroupMetrics total;
  final List<GroupMetrics> shifts;
  final List<GroupMetrics> cashiers;
}

/// 1250000 → "1.250.000 ₫".
String formatVnd(int? value) {
  if (value == null) return '—';
  final text = value.abs().toString().replaceAllMapped(RegExp(r'\B(?=(\d{3})+(?!\d))'), (_) => '.');
  return '${value < 0 ? '-' : ''}$text ₫';
}

String formatStars(double? value) =>
    value == null ? '—' : '${value.toStringAsFixed(value == value.roundToDouble() ? 0 : 1).replaceAll('.', ',')}★';

enum ReportRange {
  days7('7 ngày qua', 7),
  days30('30 ngày qua', 30),
  days90('90 ngày qua', 90);

  const ReportRange(this.label, this.days);

  final String label;
  final int days;
}
