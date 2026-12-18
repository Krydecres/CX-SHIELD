import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import '../d5_01_dashboard/dashboard_models.dart' show formatCount, formatPercent;
import '../d5_01_dashboard/dashboard_widgets.dart' show MetricCard;
import 'shift_api.dart';
import 'shift_models.dart';

const _managerRoles = {'OWNER', 'BRANCH_MANAGER'};

/// D5-09 · Báo cáo doanh thu &amp; đánh giá theo ca / thu ngân (E10.3).
/// Doanh thu lấy từ hoá đơn POS (D5-08); đánh giá gán ca theo QR của ca, hoá đơn khách quét hoặc giờ quét.
class ShiftReportPage extends StatefulWidget {
  const ShiftReportPage({super.key, required this.session});

  final SessionController session;

  @override
  State<ShiftReportPage> createState() => _ShiftReportPageState();
}

class _ShiftReportPageState extends State<ShiftReportPage> {
  late final _api = ShiftApi(widget.session.api);
  ReportRange _range = ReportRange.days30;
  List<WorkShift> _shifts = const [];
  ShiftReport? _report;
  String? _error;
  bool _loading = false;
  bool _byCashier = false;
  String? _loadedKey;
  int _requestId = 0;

  bool get _isManager => _managerRoles.contains(widget.session.membership?.role);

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
    final key = '${widget.session.business?.id}/${widget.session.selectedBranch?.id}';
    if (key != _loadedKey && widget.session.selectedBranch != null) {
      _loadedKey = key;
      _load();
    }
  }

  Future<void> _load() async {
    final businessId = widget.session.business?.id;
    final branchId = widget.session.selectedBranch?.id;
    if (businessId == null || branchId == null || !_isManager) return;
    final requestId = ++_requestId;
    setState(() {
      _loading = true;
      _error = null;
    });
    final to = DateTime.now();
    try {
      final results = await Future.wait([
        _api.list(businessId, branchId),
        _api.report(businessId, branchId, from: to.subtract(Duration(days: _range.days - 1)), to: to),
      ]);
      if (mounted && requestId == _requestId) {
        setState(() {
          _shifts = results[0] as List<WorkShift>;
          _report = results[1] as ShiftReport;
        });
      }
    } on ApiException catch (e) {
      if (mounted && requestId == _requestId) setState(() => _error = e.message);
    } finally {
      if (mounted && requestId == _requestId) setState(() => _loading = false);
    }
  }

  Future<void> _editShift([WorkShift? shift]) async {
    final businessId = widget.session.business?.id;
    final branchId = widget.session.selectedBranch?.id;
    if (businessId == null || branchId == null) return;
    final saved = await showDialog<bool>(
      context: context,
      builder: (context) => _ShiftDialog(
        shift: shift,
        onSave: (name, start, end) => shift == null
            ? _api.create(businessId, branchId, name, start, end)
            : _api.update(businessId, branchId, shift.id, name, start, end),
      ),
    );
    if (saved == true) _load();
  }

  Future<void> _deleteShift(WorkShift shift) async {
    final businessId = widget.session.business?.id;
    final branchId = widget.session.selectedBranch?.id;
    if (businessId == null || branchId == null) return;
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text('Xoá ${shift.name}?'),
        content: const Text('Hoá đơn và mã QR đang gắn ca này sẽ được tính lại theo giờ.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Huỷ')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Xoá ca')),
        ],
      ),
    );
    if (ok != true) return;
    try {
      await _api.delete(businessId, branchId, shift.id);
      _load();
    } on ApiException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    }
  }

  @override
  Widget build(BuildContext context) {
    final branch = widget.session.selectedBranch;
    return AdminPage(
      title: 'Doanh thu & đánh giá theo ca',
      subtitle: '${branch?.name ?? 'Chưa chọn chi nhánh'} · ${_range.label}',
      actions: SizedBox(
        width: 210,
        child: DropdownButtonFormField<ReportRange>(
          initialValue: _range,
          isExpanded: true,
          decoration: const InputDecoration(labelText: 'Khoảng thời gian'),
          items: [for (final r in ReportRange.values) DropdownMenuItem(value: r, child: Text(r.label))],
          onChanged: (value) {
            if (value == null) return;
            setState(() => _range = value);
            _load();
          },
        ),
      ),
      children: [
        if (!_isManager)
          const NoticeBanner(
            type: NoticeType.warning,
            message: 'Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được xem báo cáo doanh thu theo ca.',
          )
        else if (branch == null)
          const NoticeBanner(message: 'Chọn một chi nhánh để xem báo cáo.')
        else ...[
          if (_error != null) ...[
            NoticeBanner(
              type: NoticeType.error,
              message: _error!,
              action: TextButton(onPressed: _load, child: const Text('Tải lại')),
            ),
            const SizedBox(height: AppSpace.lg),
          ],
          if (_loading) const LinearProgressIndicator(minHeight: 2),
          if (_report != null) ..._buildReport(_report!),
          const SizedBox(height: AppSpace.xl),
          _buildShiftCard(),
        ],
      ],
    );
  }

  List<Widget> _buildReport(ShiftReport report) {
    final t = report.total;
    final rows = _byCashier ? report.cashiers : report.shifts;
    final best = report.shifts
        .where((s) => s.id != null && s.fiveStarRate != null && s.ratingCount > 0)
        .fold<GroupMetrics?>(null, (a, b) => a == null || b.fiveStarRate! > a.fiveStarRate! ? b : a);
    return [
      ResponsiveGrid(
        minItemWidth: 160,
        maxColumns: 5,
        children: [
          MetricCard(label: 'Doanh thu', value: formatVnd(t.revenue), note: '${formatCount(t.transactionCount)} hoá đơn'),
          MetricCard(label: 'Giá trị TB / hoá đơn', value: formatVnd(t.avgBill)),
          MetricCard(label: 'Lượt đánh giá', value: formatCount(t.ratingCount), note: 'Điểm TB ${formatStars(t.avgStars)}'),
          MetricCard(label: 'Tỷ lệ 5 sao', value: formatPercent(t.fiveStarRate)),
          MetricCard(label: 'Đánh giá / hoá đơn', value: formatPercent(t.reviewRate)),
        ],
      ),
      const SizedBox(height: AppSpace.xl),
      if (t.transactionCount == 0)
        const Padding(
          padding: EdgeInsets.only(bottom: AppSpace.lg),
          child: NoticeBanner(
            message: 'Chưa có hoá đơn POS trong khoảng này. Kết nối POS ở màn "Kết nối POS" để có doanh thu.',
          ),
        ),
      if (best != null)
        Padding(
          padding: const EdgeInsets.only(bottom: AppSpace.lg),
          child: NoticeBanner(
            type: NoticeType.success,
            message: 'Ca có tỷ lệ 5 sao cao nhất: ${best.name} (${formatPercent(best.fiveStarRate)}).',
          ),
        ),
      SectionCard(
        title: _byCashier ? 'Theo thu ngân' : 'Theo ca làm việc',
        subtitle: _byCashier
            ? 'Thu ngân lấy theo mã nhân viên trên hoá đơn POS (trùng mã nhân viên ở màn Nhân sự).'
            : 'Hoá đơn và lượt đánh giá ngoài mọi ca được gom vào dòng "Ngoài ca".',
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            SegmentedButton<bool>(
              segments: const [
                ButtonSegment(value: false, label: Text('Theo ca')),
                ButtonSegment(value: true, label: Text('Theo thu ngân')),
              ],
              selected: {_byCashier},
              onSelectionChanged: (v) => setState(() => _byCashier = v.first),
            ),
            const SizedBox(height: AppSpace.lg),
            if (rows.isEmpty)
              Text(_byCashier ? 'Chưa có dữ liệu thu ngân.' : 'Chưa có ca làm việc. Thêm ca ở bên dưới.')
            else
              _MetricsTable(rows: rows, firstColumn: _byCashier ? 'Thu ngân' : 'Ca'),
          ],
        ),
      ),
    ];
  }

  Widget _buildShiftCard() {
    return SectionCard(
      title: 'Ca làm việc của chi nhánh',
      subtitle: 'Các ca không được chồng giờ. Ca qua đêm: giờ kết thúc nhỏ hơn giờ bắt đầu (vd. 22:00–06:00).',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (final s in _shifts)
            ListTile(
              contentPadding: EdgeInsets.zero,
              leading: const Icon(Icons.schedule_outlined),
              title: Text(s.name),
              subtitle: Text(s.range),
              trailing: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  IconButton(tooltip: 'Sửa ${s.name}', icon: const Icon(Icons.edit_outlined), onPressed: () => _editShift(s)),
                  IconButton(
                    tooltip: 'Xoá ${s.name}',
                    icon: const Icon(Icons.delete_outline),
                    onPressed: () => _deleteShift(s),
                  ),
                ],
              ),
            ),
          const SizedBox(height: AppSpace.md),
          Align(
            alignment: Alignment.centerLeft,
            child: OutlinedButton.icon(
              onPressed: () => _editShift(),
              icon: const Icon(Icons.add),
              label: const Text('Thêm ca'),
            ),
          ),
        ],
      ),
    );
  }
}

class _MetricsTable extends StatelessWidget {
  const _MetricsTable({required this.rows, required this.firstColumn});

  final List<GroupMetrics> rows;
  final String firstColumn;

  @override
  Widget build(BuildContext context) {
    return SingleChildScrollView(
      scrollDirection: Axis.horizontal,
      child: DataTable(
        columns: [
          DataColumn(label: Text(firstColumn)),
          const DataColumn(label: Text('Hoá đơn'), numeric: true),
          const DataColumn(label: Text('Doanh thu'), numeric: true),
          const DataColumn(label: Text('TB / hoá đơn'), numeric: true),
          const DataColumn(label: Text('Lượt ĐG'), numeric: true),
          const DataColumn(label: Text('5 sao'), numeric: true),
          const DataColumn(label: Text('Điểm TB'), numeric: true),
          const DataColumn(label: Text('ĐG / hoá đơn'), numeric: true),
        ],
        rows: [
          for (final r in rows)
            DataRow(cells: [
              DataCell(Text(r.detail == null ? r.name : '${r.name} · ${r.detail}')),
              DataCell(Text(formatCount(r.transactionCount))),
              DataCell(Text(formatVnd(r.revenue))),
              DataCell(Text(formatVnd(r.avgBill))),
              DataCell(Text(formatCount(r.ratingCount))),
              DataCell(Text('${formatCount(r.fiveStarCount)} (${formatPercent(r.fiveStarRate)})')),
              DataCell(Text(formatStars(r.avgStars))),
              DataCell(Text(formatPercent(r.reviewRate))),
            ]),
        ],
      ),
    );
  }
}

class _ShiftDialog extends StatefulWidget {
  const _ShiftDialog({this.shift, required this.onSave});

  final WorkShift? shift;
  final Future<WorkShift> Function(String name, String start, String end) onSave;

  @override
  State<_ShiftDialog> createState() => _ShiftDialogState();
}

class _ShiftDialogState extends State<_ShiftDialog> {
  late final _name = TextEditingController(text: widget.shift?.name ?? '');
  late final _start = TextEditingController(text: widget.shift?.startTime ?? '');
  late final _end = TextEditingController(text: widget.shift?.endTime ?? '');
  String? _error;
  bool _saving = false;

  @override
  void dispose() {
    _name.dispose();
    _start.dispose();
    _end.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      await widget.onSave(_name.text.trim(), _start.text.trim(), _end.text.trim());
      if (mounted) Navigator.pop(context, true);
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text(widget.shift == null ? 'Thêm ca làm việc' : 'Sửa ca làm việc'),
      content: SizedBox(
        width: 360,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(controller: _name, decoration: const InputDecoration(labelText: 'Tên ca')),
            const SizedBox(height: AppSpace.md),
            Row(
              children: [
                Expanded(
                  child: TextField(
                    controller: _start,
                    decoration: const InputDecoration(labelText: 'Bắt đầu', hintText: '06:00'),
                  ),
                ),
                const SizedBox(width: AppSpace.md),
                Expanded(
                  child: TextField(
                    controller: _end,
                    decoration: const InputDecoration(labelText: 'Kết thúc', hintText: '14:00'),
                  ),
                ),
              ],
            ),
            if (_error != null) ...[
              const SizedBox(height: AppSpace.md),
              NoticeBanner(type: NoticeType.error, message: _error!),
            ],
          ],
        ),
      ),
      actions: [
        TextButton(onPressed: _saving ? null : () => Navigator.pop(context, false), child: const Text('Huỷ')),
        FilledButton(onPressed: _saving ? null : _save, child: const Text('Lưu ca')),
      ],
    );
  }
}
