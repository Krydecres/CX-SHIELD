import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import '../d5_01_dashboard/dashboard_models.dart' show formatCount, formatPercent;
import '../d5_01_dashboard/dashboard_widgets.dart' show MetricCard;
import 'branch_comparison_api.dart';
import 'branch_comparison_models.dart';

/// Cột có thể sắp xếp trong bảng so sánh.
enum ComparisonSort { rank, scans, satisfaction, redirect, complaints, resolveTime }

/// D5-02 · So sánh chi nhánh (E3.2): lượt quét, tỷ lệ hài lòng, chuyển sang kênh đánh giá, khiếu nại
/// và thời gian xử lý khiếu nại giữa các chi nhánh trong cùng khoảng thời gian.
class BranchComparisonPage extends StatefulWidget {
  const BranchComparisonPage({super.key, required this.session});

  final SessionController session;

  @override
  State<BranchComparisonPage> createState() => _BranchComparisonPageState();
}

class _BranchComparisonPageState extends State<BranchComparisonPage> {
  late final _api = BranchComparisonApi(widget.session.api);
  ComparisonRange _range = ComparisonRange.days30;
  BranchComparison? _data;
  String? _error;
  bool _loading = false;
  String? _loadedBusinessId;
  int _requestId = 0;
  ComparisonSort _sort = ComparisonSort.rank;
  bool _ascending = true;

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _onSessionChanged();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    super.dispose();
  }

  void _onSessionChanged() {
    final businessId = widget.session.business?.id;
    if (businessId != null && businessId != _loadedBusinessId) {
      _loadedBusinessId = businessId;
      _load();
    }
  }

  Future<void> _load() async {
    final businessId = widget.session.business?.id;
    if (businessId == null) return;
    final requestId = ++_requestId;
    setState(() {
      _loading = true;
      _error = null;
    });
    final to = DateTime.now();
    try {
      final data = await _api.load(businessId, from: to.subtract(Duration(days: _range.days - 1)), to: to);
      if (mounted && requestId == _requestId) setState(() => _data = data);
    } on ApiException catch (e) {
      if (mounted && requestId == _requestId) setState(() => _error = e.message);
    } finally {
      if (mounted && requestId == _requestId) setState(() => _loading = false);
    }
  }

  List<BranchMetrics> _sorted(List<BranchMetrics> rows) {
    num? key(BranchMetrics r) => switch (_sort) {
          ComparisonSort.rank => r.rank,
          ComparisonSort.scans => r.scanCount,
          ComparisonSort.satisfaction => r.satisfactionRate,
          ComparisonSort.redirect => r.redirectRate,
          ComparisonSort.complaints => r.complaintCount,
          ComparisonSort.resolveTime => r.avgResolveMinutes,
        };
    final list = [...rows];
    list.sort((a, b) {
      final ka = key(a), kb = key(b);
      // Chưa có số liệu luôn nằm cuối, bất kể chiều sắp xếp.
      if (ka == null && kb == null) return a.rank.compareTo(b.rank);
      if (ka == null) return 1;
      if (kb == null) return -1;
      final c = ka.compareTo(kb);
      return c == 0 ? a.rank.compareTo(b.rank) : (_ascending ? c : -c);
    });
    return list;
  }

  void _onSort(ComparisonSort sort, bool ascending) => setState(() {
        _sort = sort;
        _ascending = ascending;
      });

  @override
  Widget build(BuildContext context) {
    return AdminPage(
      title: 'So sánh chi nhánh',
      subtitle: '${widget.session.business?.brandName ?? ''} · ${_range.label}',
      actions: SizedBox(
        width: 210,
        child: DropdownButtonFormField<ComparisonRange>(
          initialValue: _range,
          isExpanded: true,
          decoration: const InputDecoration(labelText: 'Khoảng thời gian'),
          items: [for (final r in ComparisonRange.values) DropdownMenuItem(value: r, child: Text(r.label))],
          onChanged: (value) {
            if (value == null) return;
            setState(() => _range = value);
            _load();
          },
        ),
      ),
      children: [_buildBody()],
    );
  }

  Widget _buildBody() {
    if (_error != null) {
      return NoticeBanner(
        message: _error!,
        type: NoticeType.error,
        action: TextButton(onPressed: _load, child: const Text('Tải lại')),
      );
    }
    final data = _data;
    if (data == null) {
      return const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()));
    }
    final totals = data.totals;
    final best = data.branches.where((b) => b.rank == 1 && b.satisfactionRate != null).firstOrNull;
    final below = data.branches
        .where((b) =>
            b.satisfactionRate != null &&
            totals.satisfactionRate != null &&
            b.satisfactionRate! < totals.satisfactionRate!)
        .toList();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (_loading) const LinearProgressIndicator(minHeight: 2),
        ResponsiveGrid(
          minItemWidth: 160,
          maxColumns: 5,
          children: [
            MetricCard(label: 'Tổng lượt quét', value: formatCount(totals.scanCount)),
            MetricCard(
              label: 'Hài lòng trung bình',
              value: formatPercent(totals.satisfactionRate),
              note: '${formatCount(totals.ratedCount)} lượt đánh giá',
            ),
            MetricCard(label: 'Chuyển sang kênh đánh giá', value: formatPercent(totals.redirectRate)),
            MetricCard(
              label: 'Khiếu nại',
              value: formatCount(totals.complaintCount),
              note: 'Đã xử lý ${formatPercent(totals.resolvedRate)}',
            ),
            MetricCard(label: 'Thời gian xử lý TB', value: formatDuration(totals.avgResolveMinutes)),
          ],
        ),
        const SizedBox(height: AppSpace.xl),
        if (best != null || below.isNotEmpty) ...[
          NoticeBanner(
            type: below.isEmpty ? NoticeType.success : NoticeType.warning,
            title: best == null ? null : 'Dẫn đầu: ${best.branchName} (${formatPercent(best.satisfactionRate)} hài lòng)',
            message: below.isEmpty
                ? 'Mọi chi nhánh đều đạt hoặc vượt mức hài lòng trung bình.'
                : 'Dưới mức trung bình ${formatPercent(totals.satisfactionRate)}: '
                    '${below.map((b) => '${b.branchName} (${formatPercent(b.satisfactionRate)})').join(', ')}.',
          ),
          const SizedBox(height: AppSpace.xl),
        ],
        SectionCard(
          title: 'Tỷ lệ hài lòng theo chi nhánh',
          subtitle: 'Số lượt 4–5 sao trên tổng lượt đánh giá',
          child: _SatisfactionBars(branches: data.branches, average: totals.satisfactionRate),
        ),
        const SizedBox(height: AppSpace.xl),
        SectionCard(
          title: 'Bảng so sánh',
          subtitle: 'Bấm tiêu đề cột để sắp xếp. Chi nhánh chưa có số liệu luôn ở cuối.',
          child: _ComparisonTable(
            rows: _sorted(data.branches),
            sort: _sort,
            ascending: _ascending,
            onSort: _onSort,
          ),
        ),
      ],
    );
  }
}

class _SatisfactionBars extends StatelessWidget {
  const _SatisfactionBars({required this.branches, required this.average});

  final List<BranchMetrics> branches;
  final double? average;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    if (branches.every((b) => b.satisfactionRate == null)) {
      return const NoticeBanner(message: 'Chưa có lượt đánh giá nào trong khoảng thời gian này.');
    }
    return Column(
      children: [
        for (final b in branches)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 6),
            child: Row(
              children: [
                SizedBox(width: 160, child: Text(b.branchName, overflow: TextOverflow.ellipsis)),
                Expanded(
                  child: ClipRRect(
                    borderRadius: BorderRadius.circular(4),
                    child: LinearProgressIndicator(
                      value: (b.satisfactionRate ?? 0) / 100,
                      minHeight: 14,
                      backgroundColor: colors.border,
                      color: b.satisfactionRate != null && average != null && b.satisfactionRate! < average!
                          ? colors.warning
                          : colors.success,
                    ),
                  ),
                ),
                SizedBox(
                  width: 64,
                  child: Text(formatPercent(b.satisfactionRate), textAlign: TextAlign.right),
                ),
              ],
            ),
          ),
      ],
    );
  }
}

class _ComparisonTable extends StatelessWidget {
  const _ComparisonTable({required this.rows, required this.sort, required this.ascending, required this.onSort});

  final List<BranchMetrics> rows;
  final ComparisonSort sort;
  final bool ascending;
  final void Function(ComparisonSort, bool) onSort;

  static const _columns = [
    (ComparisonSort.rank, 'Hạng'),
    (null, 'Chi nhánh'),
    (ComparisonSort.scans, 'Lượt quét'),
    (ComparisonSort.satisfaction, 'Hài lòng'),
    (ComparisonSort.redirect, 'Chuyển kênh ĐG'),
    (ComparisonSort.complaints, 'Khiếu nại'),
    (null, 'Đã xử lý'),
    (ComparisonSort.resolveTime, 'TG xử lý TB'),
  ];

  @override
  Widget build(BuildContext context) {
    final sortIndex = _columns.indexWhere((c) => c.$1 == sort);
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      child: DataTable(
        sortColumnIndex: sortIndex < 0 ? null : sortIndex,
        sortAscending: ascending,
        columns: [
          for (final c in _columns)
            DataColumn(
              label: Text(c.$2),
              numeric: c.$1 != null,
              onSort: c.$1 == null ? null : (_, asc) => onSort(c.$1!, asc),
            ),
        ],
        rows: [
          for (final r in rows)
            DataRow(cells: [
              DataCell(Text('#${r.rank}')),
              DataCell(Text('${r.branchCode} · ${r.branchName}')),
              DataCell(Text(formatCount(r.scanCount))),
              DataCell(Text(formatPercent(r.satisfactionRate))),
              DataCell(Text(formatPercent(r.redirectRate))),
              DataCell(Text(formatCount(r.complaintCount))),
              DataCell(Text('${formatCount(r.resolvedCount)} (${formatPercent(r.resolvedRate)})')),
              DataCell(Text(formatDuration(r.avgResolveMinutes))),
            ]),
        ],
      ),
    );
  }
}
