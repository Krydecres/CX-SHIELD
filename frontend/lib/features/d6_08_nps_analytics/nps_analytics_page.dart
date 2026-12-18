import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'm6_01_nps_survey_page.dart';
import 'nps_api.dart';

/// D6-08 · Chỉ số NPS (0–10) theo chi nhánh & theo kỳ song song Điểm sao CSAT (SCRUM-489 / E34.2).
class NpsAnalyticsPage extends StatefulWidget {
  const NpsAnalyticsPage({
    super.key,
    required this.session,
    this.api,
  });

  final SessionController session;
  final NpsApi? api;

  @override
  State<NpsAnalyticsPage> createState() => _NpsAnalyticsPageState();
}

class _NpsAnalyticsPageState extends State<NpsAnalyticsPage> {
  late final NpsApi _api = widget.api ?? NpsApi(widget.session.api);

  int _periodDays = 30;
  bool _loading = true;
  String? _error;
  String? _notice;
  NpsAnalyticsModel? _data;

  String? get _businessId =>
      widget.session.me?.memberships.isNotEmpty == true
          ? widget.session.me!.memberships.first.business.id
          : null;

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _load();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    super.dispose();
  }

  void _onSessionChanged() {
    if (mounted) _load();
  }

  Future<void> _load() async {
    final bizId = _businessId;
    if (bizId == null || bizId.isEmpty) {
      setState(() {
        _loading = false;
        _error = 'Chưa chọn doanh nghiệp để tải báo cáo NPS.';
      });
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final res = await _api.getAnalytics(
        bizId,
        periodDays: _periodDays,
        branchId: widget.session.selectedBranch?.id,
      );
      if (!mounted) return;
      setState(() {
        _data = res;
        _loading = false;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.message;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = 'Không thể tải dữ liệu NPS: $e';
        _loading = false;
      });
    }
  }

  Future<void> _toggleNps(bool enabled) async {
    final bizId = _businessId;
    if (bizId == null) return;
    setState(() {
      _error = null;
      _notice = null;
    });
    try {
      await _api.updateSettings(bizId, npsEnabled: enabled);
      await _load();
      if (!mounted) return;
      setState(() {
        _notice = enabled
            ? 'Đã bật câu hỏi NPS 0–10 trên khảo sát khách hàng.'
            : 'Đã tạm tắt câu hỏi NPS 0–10.';
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    }
  }

  Future<void> _openPreviewM601() async {
    final bizId = _businessId;
    if (bizId == null) return;
    await showDialog<void>(
      context: context,
      builder: (ctx) => Dialog(
        insetPadding: const EdgeInsets.all(24),
        child: SizedBox(
          width: 600,
          height: 620,
          child: M601NpsSurveyPage(
            businessId: bizId,
            branchId: widget.session.selectedBranch?.id,
            branchName: widget.session.selectedBranch?.name,
            api: _api,
          ),
        ),
      ),
    );
    await _load();
  }

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final data = _data;
    final canManage = data?.canManage ?? false;

    return AdminPage(
      title: 'Chỉ số NPS theo chi nhánh & theo kỳ',
      subtitle:
          'D6-08 · Đo lường mức độ trung thành NPS (0–10) song song điểm sao CSAT và so sánh giữa các chi nhánh.',
      actions: Wrap(
        spacing: 8,
        runSpacing: 8,
        children: [
          for (final d in const [7, 30, 90])
            ChoiceChip(
              key: Key('nps_period_$d'),
              label: Text('$d ngày'),
              selected: _periodDays == d,
              onSelected: (_) {
                if (_periodDays != d) {
                  setState(() => _periodDays = d);
                  _load();
                }
              },
            ),
          OutlinedButton.icon(
            key: const Key('nps_open_m601_btn'),
            onPressed: _loading ? null : _openPreviewM601,
            icon: const Icon(Icons.open_in_new, size: 16),
            label: const Text('Mở thử M6-01'),
          ),
        ],
      ),
      children: [
        if (_error != null) ...[
          NoticeBanner(message: _error!, type: NoticeType.error),
          const SizedBox(height: 12),
        ],
        if (_notice != null) ...[
          NoticeBanner(message: _notice!, type: NoticeType.success),
          const SizedBox(height: 12),
        ],
        if (_loading || data == null)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 48),
            child: Center(child: CircularProgressIndicator()),
          )
        else ...[
          Container(
            padding: const EdgeInsets.all(16),
            decoration: BoxDecoration(
              color: c.surface,
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: c.border),
            ),
            child: Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Câu hỏi NPS (0–10) trên màn khảo sát M6-01',
                        style: TextStyle(
                          color: c.textPrimary,
                          fontWeight: FontWeight.w700,
                          fontSize: 15,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        data.questionPrompt,
                        style: TextStyle(color: c.textMuted, fontSize: 13),
                      ),
                    ],
                  ),
                ),
                Switch(
                  key: const Key('nps_enable_switch'),
                  value: data.npsEnabled,
                  onChanged: canManage ? _toggleNps : null,
                ),
              ],
            ),
          ),
          const SizedBox(height: 16),
          Row(
            children: [
              Expanded(
                child: _MetricCard(
                  label: 'Chỉ số NPS (${data.periodDays} ngày)',
                  value: data.npsScore > 0
                      ? '+${data.npsScore}'
                      : '${data.npsScore}',
                  subtext: data.deltaNps != null
                      ? 'So với kỳ trước: ${data.deltaNps! >= 0 ? "+${data.deltaNps}" : "${data.deltaNps}"} điểm'
                      : 'Chưa có dữ liệu kỳ trước',
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: _MetricCard(
                  label: 'Điểm sao CSAT song song',
                  value: '${data.avgCsat.toStringAsFixed(1)} ★',
                  subtext: '${data.totalResponses} lượt phản hồi',
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: _MetricCard(
                  label: 'Promoter / Passive / Detractor',
                  value:
                      '${data.promoters} / ${data.passives} / ${data.detractors}',
                  subtext:
                      '${data.promoterPct}% · ${data.passivePct}% · ${data.detractorPct}%',
                ),
              ),
            ],
          ),
          const SizedBox(height: 20),
          Text(
            'So sánh chỉ số NPS giữa các chi nhánh',
            style: TextStyle(
              color: c.textPrimary,
              fontSize: 16,
              fontWeight: FontWeight.w700,
            ),
          ),
          const SizedBox(height: 10),
          if (data.branches.isEmpty)
            Container(
              padding: const EdgeInsets.all(20),
              decoration: BoxDecoration(
                color: c.surface,
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: c.border),
              ),
              child: const Text('Chưa có phản hồi NPS nào trong kỳ đã chọn.'),
            )
          else
            ...data.branches.map(
              (b) => Padding(
                padding: const EdgeInsets.only(bottom: 10),
                child: Container(
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    color: c.surface,
                    borderRadius: BorderRadius.circular(12),
                    border: Border.all(color: c.border),
                  ),
                  child: Row(
                    children: [
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              b.branchName,
                              style: TextStyle(
                                color: c.textPrimary,
                                fontWeight: FontWeight.w700,
                                fontSize: 15,
                              ),
                            ),
                            const SizedBox(height: 4),
                            Text(
                              '${b.totalResponses} lượt · Promoter: ${b.promoters} · Passive: ${b.passives} · Detractor: ${b.detractors}',
                              style: TextStyle(color: c.textMuted, fontSize: 12),
                            ),
                          ],
                        ),
                      ),
                      Text(
                        'CSAT ${b.avgCsat.toStringAsFixed(1)} ★',
                        style: TextStyle(color: c.textSecondary, fontSize: 13),
                      ),
                      const SizedBox(width: 16),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 12,
                          vertical: 6,
                        ),
                        decoration: BoxDecoration(
                          color: c.accentSoft,
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          'NPS ${b.npsScore > 0 ? "+${b.npsScore}" : "${b.npsScore}"}',
                          style: TextStyle(
                            color: c.accent,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
        ],
      ],
    );
  }
}

class _MetricCard extends StatelessWidget {
  const _MetricCard({
    required this.label,
    required this.value,
    required this.subtext,
  });

  final String label;
  final String value;
  final String subtext;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: c.surface,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: c.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(label, style: TextStyle(color: c.textMuted, fontSize: 12)),
          const SizedBox(height: 6),
          Text(
            value,
            style: TextStyle(
              color: c.textPrimary,
              fontSize: 22,
              fontWeight: FontWeight.w700,
            ),
          ),
          const SizedBox(height: 4),
          Text(subtext, style: TextStyle(color: c.textSecondary, fontSize: 12)),
        ],
      ),
    );
  }
}
