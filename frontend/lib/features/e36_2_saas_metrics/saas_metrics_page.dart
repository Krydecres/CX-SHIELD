import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'saas_metrics_api.dart';

/// D6-11 / E36.2 — doanh thu định kỳ, cơ sở mới, churn và ARPU theo tháng,
/// tách theo gói và kênh bán. Chỉ dành cho nhân sự vận hành nền tảng.
class SaasMetricsPage extends StatefulWidget {
  const SaasMetricsPage({super.key, required this.session, this.api});

  final SessionController session;
  final SaasMetricsApi? api;

  @override
  State<SaasMetricsPage> createState() => _SaasMetricsPageState();
}

class _SaasMetricsPageState extends State<SaasMetricsPage> {
  late final _api = widget.api ?? SaasMetricsApi(widget.session.api);

  int _months = 6;
  SaasMetrics _metrics = const SaasMetrics(summary: SaasMetricRow(month: '', plan: '', channel: ''));
  List<ChannelAssignment> _channels = const [];
  bool _loading = true;
  String? _error;
  String? _savingId;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final results = await Future.wait([
        _api.dashboard(months: _months),
        _api.channels(),
      ]);
      if (!mounted) return;
      setState(() {
        _metrics = results[0] as SaasMetrics;
        _channels = results[1] as List<ChannelAssignment>;
        _loading = false;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.message;
        _loading = false;
      });
    }
  }

  Future<void> _assign(ChannelAssignment assignment, String channel) async {
    setState(() => _savingId = assignment.businessId);
    try {
      await _api.assignChannel(assignment.businessId, channel);
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text('Đã gán ${_label(channel)} cho ${assignment.name}.')));
      await _load();
    } on ApiException catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    } finally {
      if (mounted) setState(() => _savingId = null);
    }
  }

  String _label(String code) =>
      _metrics.channelLabels[code] ??
      _channels.where((item) => item.channel == code).map((item) => item.channelLabel).firstWhere(
            (label) => label.isNotEmpty,
            orElse: () => code,
          );

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    return AdminPage(
      title: 'Doanh thu & tăng trưởng SaaS',
      subtitle: 'D6-11 · MRR, cơ sở mới, tỷ lệ rời bỏ và ARPU theo tháng, tách theo gói và kênh bán.',
      actions: Wrap(
        spacing: AppSpace.sm,
        children: [
          DropdownButton<int>(
            value: _months,
            style: TextStyle(color: colors.textPrimary),
            dropdownColor: colors.surface,
            items: [for (final value in [3, 6, 12]) DropdownMenuItem(value: value, child: Text('$value tháng'))],
            onChanged: (value) {
              if (value == null || value == _months) return;
              setState(() => _months = value);
              _load();
            },
          ),
          OutlinedButton.icon(
            onPressed: _loading ? null : _load,
            icon: const Icon(Icons.refresh, size: 18),
            label: const Text('Làm mới'),
          ),
        ],
      ),
      children: [
        if (_error != null) ...[
          NoticeBanner(
            type: NoticeType.error,
            message: _error!,
            action: TextButton(onPressed: _load, child: const Text('Thử lại')),
          ),
          const SizedBox(height: AppSpace.lg),
        ],
        _buildSummary(context),
        const SizedBox(height: AppSpace.lg),
        _buildBreakdowns(context),
        const SizedBox(height: AppSpace.lg),
        _buildMonthly(context),
        const SizedBox(height: AppSpace.lg),
        _buildChannels(context),
      ],
    );
  }

  Widget _buildSummary(BuildContext context) {
    final summary = _metrics.summary;
    return Wrap(
      spacing: AppSpace.sm,
      runSpacing: AppSpace.sm,
      children: [
        _MetricCard(label: 'MRR tháng này', value: SaasMetricsPageStateMoney.format(summary.mrr), tone: _Tone.accent),
        _MetricCard(label: 'Cơ sở mới', value: '${summary.newBusinesses}', tone: _Tone.success),
        _MetricCard(
          label: 'Tỷ lệ rời bỏ',
          value: '${summary.churnRate.toStringAsFixed(1)}%',
          tone: summary.churnRate > 0 ? _Tone.danger : _Tone.neutral,
        ),
        _MetricCard(label: 'ARPU', value: SaasMetricsPageStateMoney.format(summary.arpu), tone: _Tone.neutral),
      ],
    );
  }

  Widget _buildBreakdowns(BuildContext context) {
    if (_loading) {
      return const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()));
    }
    return LayoutBuilder(
      builder: (context, constraints) {
        final cards = [
          _BreakdownCard(title: 'Theo gói', values: _metrics.byPlan, color: context.colors.secondary,
              labelOf: planDisplayLabel),
          _BreakdownCard(title: 'Theo kênh bán', values: _metrics.byChannel, color: context.colors.accent,
              labelOf: _label),
        ];
        if (constraints.maxWidth < 760) {
          return Column(children: [for (final card in cards) Padding(
            padding: const EdgeInsets.only(bottom: AppSpace.md),
            child: card,
          )]);
        }
        return Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [for (final card in cards) Expanded(child: Padding(
            padding: const EdgeInsets.only(right: AppSpace.md),
            child: card,
          ))],
        );
      },
    );
  }

  Widget _buildMonthly(BuildContext context) {
    final colors = context.colors;
    final rows = _metrics.rows;
    return Card(
      color: colors.surface,
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.md),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text('Chi tiết theo tháng', style: TextStyle(fontWeight: FontWeight.w700, color: colors.textPrimary)),
            const SizedBox(height: AppSpace.sm),
            if (rows.isEmpty)
              const Padding(
                padding: EdgeInsets.all(AppSpace.lg),
                child: Text('Chưa có chỉ số trong khoảng thời gian này.'),
              )
            else
              SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                child: DataTable(
                  columns: const [
                    DataColumn(label: Text('Tháng')),
                    DataColumn(label: Text('Gói')),
                    DataColumn(label: Text('Kênh')),
                    DataColumn(label: Text('MRR')),
                    DataColumn(label: Text('Mới')),
                    DataColumn(label: Text('Rời bỏ')),
                    DataColumn(label: Text('ARPU')),
                  ],
                  rows: [
                    for (final row in rows.take(40))
                      DataRow(cells: [
                        DataCell(Text(row.monthLabel)),
                        DataCell(Text(row.planLabel)),
                        DataCell(Text(row.channelLabel.isEmpty ? _label(row.channel) : row.channelLabel)),
                        DataCell(Text(SaasMetricsPageStateMoney.format(row.mrr))),
                        DataCell(Text('${row.newBusinesses}')),
                        DataCell(Text('${row.churned}')),
                        DataCell(Text(SaasMetricsPageStateMoney.format(row.arpu))),
                      ]),
                  ],
                ),
              ),
          ],
        ),
      ),
    );
  }

  Widget _buildChannels(BuildContext context) {
    final colors = context.colors;
    return Card(
      color: colors.surface,
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.md),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              'Kênh bán của cơ sở',
              style: TextStyle(fontWeight: FontWeight.w700, color: colors.textPrimary),
            ),
            const SizedBox(height: 4),
            Text(
              'Workbook không định nghĩa cột kênh bán ở bảng thuê bao, nên đội vận hành gán tại đây. '
              'Mặc định là Trực tiếp khi chưa gán.',
              style: TextStyle(fontSize: 12, color: colors.textMuted),
            ),
            const SizedBox(height: AppSpace.md),
            if (_channels.isEmpty)
              const Padding(padding: EdgeInsets.all(AppSpace.md), child: Text('Chưa có cơ sở nào.'))
            else
              for (final assignment in _channels)
                Padding(
                  padding: const EdgeInsets.only(bottom: AppSpace.sm),
                  child: Row(
                    children: [
                      Expanded(
                        child: Text(assignment.name, overflow: TextOverflow.ellipsis,
                            style: TextStyle(color: colors.textPrimary)),
                      ),
                      const SizedBox(width: AppSpace.md),
                      SizedBox(
                        width: 180,
                        child: DropdownButtonFormField<String>(
                          initialValue: assignment.channel,
                          isExpanded: true,
                          decoration: const InputDecoration(isDense: true, labelText: 'Kênh'),
                          items: [
                            for (final code in ['DIRECT', 'ONLINE', 'PARTNER'])
                              DropdownMenuItem(value: code, child: Text(_label(code))),
                          ],
                          onChanged: _savingId == assignment.businessId
                              ? null
                              : (value) {
                                  if (value != null && value != assignment.channel) _assign(assignment, value);
                                },
                        ),
                      ),
                    ],
                  ),
                ),
          ],
        ),
      ),
    );
  }

}

enum _Tone { accent, success, danger, neutral }

class _MetricCard extends StatelessWidget {
  const _MetricCard({required this.label, required this.value, required this.tone});

  final String label;
  final String value;
  final _Tone tone;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    final color = switch (tone) {
      _Tone.accent => colors.accent,
      _Tone.success => colors.success,
      _Tone.danger => colors.error,
      _Tone.neutral => colors.secondary,
    };
    return SizedBox(
      width: 210,
      child: Card(
        color: colors.surface,
        child: Padding(
          padding: const EdgeInsets.all(AppSpace.md),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(label, style: TextStyle(fontSize: 12, color: colors.textMuted)),
              const SizedBox(height: 6),
              Text(value, style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, color: color)),
            ],
          ),
        ),
      ),
    );
  }
}

class _BreakdownCard extends StatelessWidget {
  const _BreakdownCard({required this.title, required this.values, required this.color, required this.labelOf});

  final String title;
  final Map<String, int> values;
  final Color color;
  final String Function(String code) labelOf;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    final max = values.values.fold<int>(0, (current, value) => value > current ? value : current);
    return Card(
      color: colors.surface,
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.md),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(title, style: TextStyle(fontWeight: FontWeight.w700, color: colors.textPrimary)),
            const SizedBox(height: AppSpace.sm),
            if (values.isEmpty)
              Text('Chưa có doanh thu.', style: TextStyle(color: colors.textMuted))
            else
              for (final entry in values.entries)
                Padding(
                  padding: const EdgeInsets.only(bottom: AppSpace.sm),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Row(
                        children: [
                          Expanded(child: Text(labelOf(entry.key), overflow: TextOverflow.ellipsis,
                              style: TextStyle(color: colors.textSecondary))),
                          Text(SaasMetricsPageStateMoney.format(entry.value),
                              style: TextStyle(color: colors.textPrimary, fontWeight: FontWeight.w600)),
                        ],
                      ),
                      const SizedBox(height: 4),
                      LinearProgressIndicator(
                        value: max == 0 ? 0 : entry.value / max,
                        backgroundColor: colors.secondarySoft,
                        color: color,
                        minHeight: 6,
                      ),
                    ],
                  ),
                ),
          ],
        ),
      ),
    );
  }
}

/// Tách hàm format ra để widget test có thể dùng cùng cách hiển thị.
class SaasMetricsPageStateMoney {
  static String format(int value) {
    final digits = value.abs().toString();
    final buffer = StringBuffer();
    for (var i = 0; i < digits.length; i++) {
      if (i > 0 && (digits.length - i) % 3 == 0) buffer.write('.');
      buffer.write(digits[i]);
    }
    return '${value < 0 ? '-' : ''}₫$buffer';
  }
}
