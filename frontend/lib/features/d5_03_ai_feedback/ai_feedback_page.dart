import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import '../d5_01_dashboard/dashboard_models.dart' show formatCount, formatPercent;
import '../d5_01_dashboard/dashboard_widgets.dart' show MetricCard;
import 'ai_feedback_api.dart';
import 'ai_feedback_models.dart';

const _managerRoles = {'OWNER', 'BRANCH_MANAGER'};

/// D5-03 · AI phân tích phản hồi tiêu cực & nguyên nhân gốc rễ (E11.1).
class AiFeedbackPage extends StatefulWidget {
  const AiFeedbackPage({super.key, required this.session});

  final SessionController session;

  @override
  State<AiFeedbackPage> createState() => _AiFeedbackPageState();
}

class _AiFeedbackPageState extends State<AiFeedbackPage> {
  late final _api = AiFeedbackApi(widget.session.api);
  int _days = 30;
  String? _branchId;
  String? _topicFilter;
  TopicOverview? _overview;
  List<FeedbackTopic> _topics = const [];
  List<NegativeFeedback> _feedbacks = const [];
  List<RootCauseReport> _reports = const [];
  String? _error;
  String? _info;
  bool _busy = false;
  String? _loadedBusinessId;
  late final _month = TextEditingController(text: previousMonth(DateTime.now()));

  bool get _isManager => _managerRoles.contains(widget.session.membership?.role);
  DateTime get _to => DateTime.now();
  DateTime get _from => _to.subtract(Duration(days: _days - 1));

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _onSessionChanged();
  }

  @override
  void dispose() {
    _month.dispose();
    widget.session.removeListener(_onSessionChanged);
    super.dispose();
  }

  void _onSessionChanged() {
    final id = widget.session.business?.id;
    if (id != null && id != _loadedBusinessId && _isManager) {
      _loadedBusinessId = id;
      _load();
    }
  }

  Future<void> _load() async {
    final b = widget.session.business?.id;
    if (b == null) return;
    try {
      final results = await Future.wait([
        _api.overview(b, _from, _to, branchId: _branchId),
        _api.topics(b),
        _api.feedbacks(b, _from, _to, branchId: _branchId, topicId: _topicFilter),
        _api.reports(b),
      ]);
      if (!mounted) return;
      setState(() {
        _overview = results[0] as TopicOverview;
        _topics = results[1] as List<FeedbackTopic>;
        _feedbacks = results[2] as List<NegativeFeedback>;
        _reports = results[3] as List<RootCauseReport>;
        _error = null;
      });
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    }
  }

  Future<void> _run(Future<String?> Function() action) async {
    setState(() {
      _busy = true;
      _error = null;
      _info = null;
    });
    try {
      final info = await action();
      if (mounted) setState(() => _info = info);
      await _load();
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _analyze() => _run(() async {
        final r = await _api.analyze(widget.session.business!.id, _from, _to, branchId: _branchId);
        if (r.analyzed == 0) return 'Không còn góp ý nào chưa phân tích trong khoảng này.';
        return 'AI đã phân tích ${r.analyzed} góp ý, gán chủ đề cho ${r.labeled}.'
            '${r.remaining > 0 ? ' Còn ${r.remaining} góp ý, bấm phân tích tiếp.' : ''}';
      });

  Future<void> _createReport() => _run(() async {
        final r = await _api.createReport(widget.session.business!.id, _month.text.trim());
        return 'Đã lập báo cáo nguyên nhân gốc rễ tháng ${r.period}.';
      });

  Future<void> _editFeedbackTopics(NegativeFeedback f) async {
    final selected = f.topics.map((t) => t.id).toSet();
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => StatefulBuilder(
        builder: (context, setLocal) => AlertDialog(
          title: const Text('Sửa chủ đề góp ý'),
          content: SizedBox(
            width: 420,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text('"${f.text}"'),
                const SizedBox(height: AppSpace.md),
                for (final t in _topics.where((t) => t.active))
                  CheckboxListTile(
                    contentPadding: EdgeInsets.zero,
                    value: selected.contains(t.id),
                    title: Text(t.name),
                    onChanged: (v) => setLocal(() => v == true ? selected.add(t.id) : selected.remove(t.id)),
                  ),
              ],
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Huỷ')),
            FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Lưu chủ đề')),
          ],
        ),
      ),
    );
    if (ok == true) {
      await _run(() async {
        await _api.setTopics(widget.session.business!.id, f.id, selected.toList());
        return 'Đã cập nhật chủ đề góp ý.';
      });
    }
  }

  Future<void> _manageTopics() async {
    final b = widget.session.business!.id;
    final name = TextEditingController();
    await showDialog<void>(
      context: context,
      builder: (context) => StatefulBuilder(
        builder: (context, setLocal) => AlertDialog(
          title: const Text('Danh mục chủ đề'),
          content: SizedBox(
            width: 420,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                for (final t in _topics)
                  SwitchListTile(
                    contentPadding: EdgeInsets.zero,
                    title: Text(t.name),
                    value: t.active,
                    onChanged: (v) async {
                      await _api.updateTopic(b, t.id, active: v);
                      await _load();
                      setLocal(() {});
                    },
                  ),
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        key: const Key('ai-topic-name'),
                        controller: name,
                        decoration: const InputDecoration(labelText: 'Chủ đề mới'),
                      ),
                    ),
                    IconButton(
                      tooltip: 'Thêm chủ đề',
                      icon: const Icon(Icons.add),
                      onPressed: () async {
                        if (name.text.trim().isEmpty) return;
                        try {
                          await _api.createTopic(b, name.text.trim());
                          name.clear();
                          await _load();
                          setLocal(() {});
                        } on ApiException catch (e) {
                          if (context.mounted) {
                            ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
                          }
                        }
                      },
                    ),
                  ],
                ),
              ],
            ),
          ),
          actions: [TextButton(onPressed: () => Navigator.pop(context), child: const Text('Đóng'))],
        ),
      ),
    );
    name.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final o = _overview;
    return AdminPage(
      title: 'AI phân tích phản hồi',
      subtitle: 'Góp ý 1–3 sao theo chủ đề và nguyên nhân gốc rễ',
      actions: _isManager
          ? Wrap(
              spacing: AppSpace.md,
              children: [
                SizedBox(
                  width: 190,
                  child: DropdownButtonFormField<int>(
                    initialValue: _days,
                    isExpanded: true,
                    decoration: const InputDecoration(labelText: 'Khoảng thời gian'),
                    items: const [
                      DropdownMenuItem(value: 7, child: Text('7 ngày qua')),
                      DropdownMenuItem(value: 30, child: Text('30 ngày qua')),
                      DropdownMenuItem(value: 90, child: Text('90 ngày qua')),
                    ],
                    onChanged: (v) {
                      setState(() => _days = v ?? _days);
                      _load();
                    },
                  ),
                ),
                SizedBox(
                  width: 190,
                  child: DropdownButtonFormField<String?>(
                    initialValue: _branchId,
                    isExpanded: true,
                    decoration: const InputDecoration(labelText: 'Chi nhánh'),
                    items: [
                      const DropdownMenuItem<String?>(value: null, child: Text('Tất cả chi nhánh')),
                      for (final b in widget.session.branches) DropdownMenuItem(value: b.id, child: Text(b.name)),
                    ],
                    onChanged: (v) {
                      setState(() => _branchId = v);
                      _load();
                    },
                  ),
                ),
              ],
            )
          : null,
      children: [
        if (!_isManager)
          const NoticeBanner(
            type: NoticeType.warning,
            message: 'Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được dùng trợ lý AI phân tích phản hồi.',
          )
        else ...[
          if (_error != null) ...[
            NoticeBanner(type: NoticeType.error, message: _error!),
            const SizedBox(height: AppSpace.lg),
          ],
          if (_info != null) ...[
            NoticeBanner(type: NoticeType.success, message: _info!),
            const SizedBox(height: AppSpace.lg),
          ],
          if (_busy) const LinearProgressIndicator(minHeight: 2),
          if (o == null && _error == null)
            const Padding(padding: EdgeInsets.all(32), child: Center(child: CircularProgressIndicator()))
          else if (o != null) ...[
            if (!o.aiConfigured) ...[
              const NoticeBanner(
                type: NoticeType.warning,
                message: 'Máy chủ chưa có khoá AI (ANTHROPIC_API_KEY). Vẫn xem và gán chủ đề bằng tay được; '
                    'nút phân tích AI và báo cáo sẽ hoạt động khi thêm khoá.',
              ),
              const SizedBox(height: AppSpace.lg),
            ],
            ResponsiveGrid(
              minItemWidth: 170,
              maxColumns: 3,
              children: [
                MetricCard(label: 'Góp ý tiêu cực có nội dung', value: formatCount(o.negativeCount)),
                MetricCard(label: 'Đã gán chủ đề', value: formatCount(o.labeledCount)),
                MetricCard(label: 'Chưa phân tích', value: formatCount(o.unlabeledCount)),
              ],
            ),
            const SizedBox(height: AppSpace.lg),
            Wrap(
              spacing: AppSpace.md,
              children: [
                FilledButton.icon(
                  key: const Key('ai-analyze'),
                  onPressed: _busy || o.unlabeledCount == 0 ? null : _analyze,
                  icon: const Icon(Icons.auto_awesome),
                  label: const Text('Phân tích bằng AI'),
                ),
                OutlinedButton.icon(
                  onPressed: _busy ? null : _manageTopics,
                  icon: const Icon(Icons.label_outline),
                  label: const Text('Danh mục chủ đề'),
                ),
              ],
            ),
            const SizedBox(height: AppSpace.xl),
            SectionCard(
              title: 'Chủ đề nổi bật',
              subtitle: 'Tỷ trọng trên số góp ý đã gán chủ đề; so với cùng số ngày liền trước',
              child: _TopicBars(topics: o.topics, onSelect: (id) {
                setState(() => _topicFilter = _topicFilter == id ? null : id);
                _load();
              }, selected: _topicFilter),
            ),
            const SizedBox(height: AppSpace.xl),
            SectionCard(
              title: _topicFilter == null
                  ? 'Góp ý tiêu cực'
                  : 'Góp ý chủ đề "${_topics.where((t) => t.id == _topicFilter).firstOrNull?.name ?? ''}"',
              subtitle: 'Bấm biểu tượng bút để sửa chủ đề AI gán',
              child: _feedbacks.isEmpty
                  ? const Text('Chưa có góp ý nào.')
                  : Column(
                      children: [
                        for (final f in _feedbacks)
                          ListTile(
                            contentPadding: EdgeInsets.zero,
                            title: Text(f.text),
                            subtitle: Wrap(
                              spacing: AppSpace.sm,
                              children: [
                                Text('${f.starRating ?? '?'} sao · ${f.branchName ?? ''}'),
                                for (final t in f.topics)
                                  Chip(
                                    visualDensity: VisualDensity.compact,
                                    label: Text(t.source == 'AI' ? '${t.name} · AI' : t.name),
                                  ),
                                if (f.topics.isEmpty) const Text('· chưa có chủ đề'),
                              ],
                            ),
                            trailing: IconButton(
                              tooltip: 'Sửa chủ đề',
                              icon: const Icon(Icons.edit_outlined),
                              onPressed: () => _editFeedbackTopics(f),
                            ),
                          ),
                      ],
                    ),
            ),
            const SizedBox(height: AppSpace.xl),
            SectionCard(
              title: 'Báo cáo nguyên nhân gốc rễ hằng tháng',
              subtitle: 'AI tổng hợp từ các khiếu nại đã giải quyết / đóng trong tháng',
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      SizedBox(
                        width: 140,
                        child: TextField(
                          key: const Key('ai-month'),
                          controller: _month,
                          decoration: const InputDecoration(labelText: 'Tháng (YYYY-MM)'),
                        ),
                      ),
                      const SizedBox(width: AppSpace.md),
                      FilledButton.tonal(
                        key: const Key('ai-report'),
                        onPressed: _busy ? null : _createReport,
                        child: const Text('Lập báo cáo'),
                      ),
                    ],
                  ),
                  const SizedBox(height: AppSpace.lg),
                  if (_reports.isEmpty) const Text('Chưa có báo cáo nào.'),
                  for (final r in _reports) _ReportCard(report: r),
                ],
              ),
            ),
          ],
        ],
      ],
    );
  }
}

class _TopicBars extends StatelessWidget {
  const _TopicBars({required this.topics, required this.onSelect, this.selected});

  final List<TopicStat> topics;
  final void Function(String id) onSelect;
  final String? selected;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    final max = topics.fold<int>(0, (m, t) => t.count > m ? t.count : m);
    if (max == 0) return const Text('Chưa có góp ý nào được gán chủ đề trong khoảng này.');
    return Column(
      children: [
        for (final t in topics.where((t) => t.count > 0 || t.previousCount > 0))
          InkWell(
            onTap: () => onSelect(t.id),
            child: Padding(
              padding: const EdgeInsets.symmetric(vertical: 6),
              child: Row(
                children: [
                  SizedBox(
                    width: 180,
                    child: Text(
                      t.name,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(fontWeight: selected == t.id ? FontWeight.bold : null),
                    ),
                  ),
                  Expanded(
                    child: ClipRRect(
                      borderRadius: BorderRadius.circular(4),
                      child: LinearProgressIndicator(
                        value: t.count / max,
                        minHeight: 14,
                        backgroundColor: colors.border,
                        color: colors.warning,
                      ),
                    ),
                  ),
                  SizedBox(
                    width: 170,
                    child: Text(
                      '${t.count} (${formatPercent(t.share)})'
                      '${t.change == null ? '' : ' ${t.change! >= 0 ? '▲' : '▼'}${formatPercent(t.change!.abs())}'}',
                      textAlign: TextAlign.right,
                    ),
                  ),
                ],
              ),
            ),
          ),
      ],
    );
  }
}

class _ReportCard extends StatelessWidget {
  const _ReportCard({required this.report});

  final RootCauseReport report;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Tháng ${report.period} · ${report.complaintCount} khiếu nại · ${confidenceLabel(report.confidence)}',
                style: theme.textTheme.titleSmall),
            const SizedBox(height: AppSpace.sm),
            Text(report.summary),
            for (final c in report.rootCauses) ...[
              const SizedBox(height: AppSpace.sm),
              Text('• ${c.topic}: ${c.cause} (${c.evidenceCount} khiếu nại)'),
              Padding(
                padding: const EdgeInsets.only(left: 12),
                child: Text('→ ${c.recommendation}', style: theme.textTheme.bodySmall),
              ),
            ],
          ],
        ),
      ),
    );
  }
}
