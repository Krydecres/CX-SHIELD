import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import '../d5_01_dashboard/dashboard_models.dart' show formatCount, formatPercent;
import '../d5_09_shift_report/shift_models.dart' show formatVnd;
import 'kpi_api.dart';
import 'kpi_models.dart';

const _managerRoles = {'OWNER', 'BRANCH_MANAGER'};

/// D5-05 · KPI nhân viên &amp; bảng đua top ca (E11.2).
class KpiPage extends StatefulWidget {
  const KpiPage({super.key, required this.session});

  final SessionController session;

  @override
  State<KpiPage> createState() => _KpiPageState();
}

class _KpiPageState extends State<KpiPage> {
  late final _api = KpiApi(widget.session.api);
  KpiScope _scope = KpiScope.shift;
  KpiPeriod _period = KpiPeriod.week;
  int _offset = 0;
  KpiLeaderboard? _board;
  String? _error;
  bool _loading = false;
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
    if (businessId == null || branchId == null) return;
    final requestId = ++_requestId;
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final board = await _api.leaderboard(businessId, branchId, _scope, _period, offset: _offset);
      if (mounted && requestId == _requestId) setState(() => _board = board);
    } on ApiException catch (e) {
      if (mounted && requestId == _requestId) setState(() => _error = e.message);
    } finally {
      if (mounted && requestId == _requestId) setState(() => _loading = false);
    }
  }

  Future<void> _editSettings() async {
    final board = _board;
    final businessId = widget.session.business?.id;
    final branchId = widget.session.selectedBranch?.id;
    if (board == null || businessId == null || branchId == null) return;
    final saved = await showDialog<bool>(
      context: context,
      builder: (context) => _SettingsDialog(
        initial: board.settings,
        scopeLabel: _scope.label,
        onSave: (s) => _api.saveSettings(businessId, branchId, s),
      ),
    );
    if (saved == true) _load();
  }

  Future<void> _announce() async {
    final businessId = widget.session.business?.id;
    final branchId = widget.session.selectedBranch?.id;
    if (businessId == null || branchId == null) return;
    final messenger = ScaffoldMessenger.of(context);
    try {
      final (message, sent, total) = await _api.announce(businessId, branchId, _scope, _period, offset: _offset);
      if (!mounted) return;
      await showDialog<void>(
        context: context,
        builder: (context) => AlertDialog(
          title: const Text('Đã công bố bảng đua'),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              SelectableText(message),
              const SizedBox(height: AppSpace.md),
              Text(total == 0
                  ? 'Chưa gửi Zalo (chưa bật "Gửi Zalo" hoặc chi nhánh chưa có kênh Zalo ở màn Kênh cảnh báo).'
                  : 'Đã gửi Zalo thành công $sent/$total kênh.'),
            ],
          ),
          actions: [
            TextButton(
              onPressed: () => Clipboard.setData(ClipboardData(text: message)),
              child: const Text('Sao chép nội dung'),
            ),
            FilledButton(onPressed: () => Navigator.pop(context), child: const Text('Đóng')),
          ],
        ),
      );
    } on ApiException catch (e) {
      messenger.showSnackBar(SnackBar(content: Text(e.message)));
    }
  }

  @override
  Widget build(BuildContext context) {
    final branch = widget.session.selectedBranch;
    final board = _board;
    return AdminPage(
      title: 'KPI & bảng đua top',
      subtitle: branch?.name ?? 'Chưa chọn chi nhánh',
      actions: _isManager
          ? Wrap(
              spacing: AppSpace.md,
              children: [
                OutlinedButton.icon(
                  onPressed: board == null ? null : _editSettings,
                  icon: const Icon(Icons.tune),
                  label: const Text('Thiết lập KPI'),
                ),
                FilledButton.icon(
                  onPressed: board == null ? null : _announce,
                  icon: const Icon(Icons.campaign_outlined),
                  label: const Text('Công bố bảng đua'),
                ),
              ],
            )
          : null,
      children: [
        if (branch == null)
          const NoticeBanner(message: 'Chọn một chi nhánh để xem KPI.')
        else ...[
          Wrap(
            spacing: AppSpace.lg,
            runSpacing: AppSpace.md,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              SegmentedButton<KpiScope>(
                segments: [for (final s in KpiScope.values) ButtonSegment(value: s, label: Text(s.label))],
                selected: {_scope},
                onSelectionChanged: (v) {
                  setState(() => _scope = v.first);
                  _load();
                },
              ),
              SegmentedButton<KpiPeriod>(
                segments: [for (final p in KpiPeriod.values) ButtonSegment(value: p, label: Text(p.label))],
                selected: {_period},
                onSelectionChanged: (v) {
                  setState(() {
                    _period = v.first;
                    _offset = 0;
                  });
                  _load();
                },
              ),
              Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  IconButton(
                    tooltip: 'Kỳ trước',
                    icon: const Icon(Icons.chevron_left),
                    onPressed: _offset <= -24
                        ? null
                        : () {
                            setState(() => _offset--);
                            _load();
                          },
                  ),
                  Text(board == null ? '' : '${formatDay(board.from)} – ${formatDay(board.to)}'),
                  IconButton(
                    tooltip: 'Kỳ sau',
                    icon: const Icon(Icons.chevron_right),
                    onPressed: _offset >= 0
                        ? null
                        : () {
                            setState(() => _offset++);
                            _load();
                          },
                  ),
                ],
              ),
            ],
          ),
          const SizedBox(height: AppSpace.lg),
          if (_loading) const LinearProgressIndicator(minHeight: 2),
          if (_error != null)
            NoticeBanner(
              type: NoticeType.error,
              message: _error!,
              action: TextButton(onPressed: _load, child: const Text('Tải lại')),
            )
          else if (board != null) ..._buildBoard(board),
        ],
      ],
    );
  }

  List<Widget> _buildBoard(KpiLeaderboard board) {
    final s = board.settings;
    final leader = board.entries.where((e) => e.score != null).firstOrNull;
    final weights = kpiComponents.map((k) => '${kpiComponentLabels[k]} ${s.weights[k] ?? 0}').join(' · ');
    return [
      NoticeBanner(
        message: 'Trọng số: $weights. Mục tiêu xin đánh giá ${formatPercent(s.reviewRateTarget)} số hoá đơn; '
            'phạt ${s.reopenPenalty} điểm mỗi khiếu nại bị mở lại. Quỹ thưởng ${formatVnd(s.bonusFund)}.',
      ),
      const SizedBox(height: AppSpace.lg),
      if (leader != null) ...[
        NoticeBanner(
          type: NoticeType.success,
          title: 'Dẫn đầu: ${leader.name} — ${_score(leader.score)} điểm',
          message: leader.bonus > 0
              ? 'Nhận quỹ thưởng team ${formatVnd(leader.bonus)}.'
              : 'Chưa đặt quỹ thưởng cho kỳ này.',
        ),
        const SizedBox(height: AppSpace.lg),
      ],
      SectionCard(
        title: 'Bảng đua ${_scope.label.toLowerCase()}',
        subtitle: board.entries.isEmpty
            ? null
            : 'Điểm KPI 0–100 = trung bình có trọng số các thành phần có dữ liệu.',
        child: board.entries.isEmpty
            ? Text(_scope == KpiScope.shift
                ? 'Chi nhánh chưa có ca làm việc. Thêm ca ở màn "Doanh thu theo ca".'
                : 'Chưa có dữ liệu trong kỳ này.')
            : SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                child: DataTable(
                  columns: const [
                    DataColumn(label: Text('Hạng')),
                    DataColumn(label: Text('Tên')),
                    DataColumn(label: Text('Điểm KPI'), numeric: true),
                    DataColumn(label: Text('Xin ĐG / hoá đơn'), numeric: true),
                    DataColumn(label: Text('Hài lòng'), numeric: true),
                    DataColumn(label: Text('Khiếu nại (mở lại)'), numeric: true),
                    DataColumn(label: Text('Điểm khiếu nại'), numeric: true),
                    DataColumn(label: Text('Thưởng'), numeric: true),
                  ],
                  rows: [
                    for (final e in board.entries)
                      DataRow(cells: [
                        DataCell(_RankBadge(rank: e.rank, hasScore: e.score != null)),
                        DataCell(Text(e.detail == null ? e.name : '${e.name} · ${e.detail}')),
                        DataCell(Text(_score(e.score))),
                        DataCell(Text('${formatPercent(e.reviewRate)} (${formatCount(e.ratings)}/${formatCount(e.transactions)})')),
                        DataCell(Text(formatPercent(e.satisfactionRate))),
                        DataCell(Text('${formatCount(e.complaints)} (${formatCount(e.reopened)})')),
                        DataCell(Text(_score(e.complaintScore))),
                        DataCell(Text(e.bonus > 0 ? formatVnd(e.bonus) : '—')),
                      ]),
                  ],
                ),
              ),
      ),
    ];
  }

  static String _score(double? v) =>
      v == null ? '—' : (v == v.roundToDouble() ? v.toStringAsFixed(0) : v.toStringAsFixed(1)).replaceAll('.', ',');
}

class _RankBadge extends StatelessWidget {
  const _RankBadge({required this.rank, required this.hasScore});

  final int rank;
  final bool hasScore;

  @override
  Widget build(BuildContext context) {
    if (!hasScore) return const Text('—');
    if (rank > 3) return Text('#$rank');
    final colors = context.colors;
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Icon(Icons.emoji_events, size: 18, color: rank == 1 ? colors.warning : colors.textMuted),
        const SizedBox(width: 4),
        Text('#$rank'),
      ],
    );
  }
}

class _SettingsDialog extends StatefulWidget {
  const _SettingsDialog({required this.initial, required this.scopeLabel, required this.onSave});

  final KpiSettings initial;
  final String scopeLabel;
  final Future<KpiSettings> Function(KpiSettings) onSave;

  @override
  State<_SettingsDialog> createState() => _SettingsDialogState();
}

class _SettingsDialogState extends State<_SettingsDialog> {
  late final Map<String, TextEditingController> _weights = {
    for (final k in kpiComponents) k: TextEditingController(text: '${widget.initial.weights[k] ?? 0}'),
  };
  late final _target = TextEditingController(text: _num(widget.initial.reviewRateTarget));
  late final _bonus = TextEditingController(text: '${widget.initial.bonusFund}');
  late final _penalty = TextEditingController(text: '${widget.initial.reopenPenalty}');
  late bool _notifyZalo = widget.initial.notifyZalo;
  String? _error;
  bool _saving = false;

  static String _num(double v) => v == v.roundToDouble() ? v.toStringAsFixed(0) : '$v';

  @override
  void dispose() {
    for (final c in [..._weights.values, _target, _bonus, _penalty]) {
      c.dispose();
    }
    super.dispose();
  }

  Future<void> _save() async {
    final weights = {for (final e in _weights.entries) e.key: int.tryParse(e.value.text.trim()) ?? -1};
    final target = double.tryParse(_target.text.trim().replaceAll(',', '.'));
    final bonus = int.tryParse(_bonus.text.trim().replaceAll('.', ''));
    final penalty = int.tryParse(_penalty.text.trim());
    if (weights.values.any((w) => w < 0) || target == null || bonus == null || penalty == null) {
      setState(() => _error = 'Nhập số hợp lệ cho mọi ô.');
      return;
    }
    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      await widget.onSave(KpiSettings(
        scope: widget.initial.scope,
        weights: weights,
        reviewRateTarget: target,
        bonusFund: bonus,
        reopenPenalty: penalty,
        notifyZalo: _notifyZalo,
      ));
      if (mounted) Navigator.pop(context, true);
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final digits = [FilteringTextInputFormatter.allow(RegExp(r'[0-9.,]'))];
    return AlertDialog(
      title: Text('Thiết lập KPI ${widget.scopeLabel.toLowerCase()}'),
      content: SizedBox(
        width: 420,
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text('Trọng số (0–100)', style: Theme.of(context).textTheme.titleSmall),
              for (final k in kpiComponents)
                Padding(
                  padding: const EdgeInsets.only(top: AppSpace.sm),
                  child: TextField(
                    controller: _weights[k],
                    inputFormatters: digits,
                    decoration: InputDecoration(labelText: kpiComponentLabels[k]),
                  ),
                ),
              const SizedBox(height: AppSpace.lg),
              TextField(
                controller: _target,
                inputFormatters: digits,
                decoration: const InputDecoration(labelText: 'Mục tiêu xin đánh giá (% số hoá đơn)'),
              ),
              const SizedBox(height: AppSpace.sm),
              TextField(
                controller: _penalty,
                inputFormatters: digits,
                decoration: const InputDecoration(labelText: 'Điểm phạt mỗi khiếu nại bị mở lại'),
              ),
              const SizedBox(height: AppSpace.sm),
              TextField(
                controller: _bonus,
                inputFormatters: digits,
                decoration: const InputDecoration(labelText: 'Quỹ thưởng cho nhóm dẫn đầu (₫)'),
              ),
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                value: _notifyZalo,
                onChanged: (v) => setState(() => _notifyZalo = v),
                title: const Text('Gửi Zalo khi công bố bảng đua'),
                subtitle: const Text('Gửi qua kênh Zalo đã cấu hình ở màn Kênh cảnh báo.'),
              ),
              if (_error != null) NoticeBanner(type: NoticeType.error, message: _error!),
            ],
          ),
        ),
      ),
      actions: [
        TextButton(onPressed: _saving ? null : () => Navigator.pop(context, false), child: const Text('Huỷ')),
        FilledButton(onPressed: _saving ? null : _save, child: const Text('Lưu thiết lập')),
      ],
    );
  }
}
