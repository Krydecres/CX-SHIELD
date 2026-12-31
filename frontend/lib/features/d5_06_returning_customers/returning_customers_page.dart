import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'returning_customers_api.dart';

/// D5-06 (SCRUM-293 / E31.2): Báo cáo tỷ lệ khách hàng từng chê (1-3 sao) quay lại cơ sở.
class ReturningCustomersPage extends StatefulWidget {
  const ReturningCustomersPage({super.key, required this.session, this.api});

  final SessionController session;
  final ReturningCustomersApi? api;

  @override
  State<ReturningCustomersPage> createState() => _ReturningCustomersPageState();
}

class _ReturningCustomersPageState extends State<ReturningCustomersPage> {
  late final _api = widget.api ?? ReturningCustomersApi(widget.session.api);

  int _days = 90;
  bool _onlyImproved = false;
  bool _loading = true;
  String? _error;
  ReturningCustomerReport? _report;
  String? _branchId;

  String? get _businessId =>
      widget.session.business?.id ?? widget.session.selectedBranch?.businessId;

  @override
  void initState() {
    super.initState();
    _branchId = widget.session.selectedBranch?.id;
    widget.session.addListener(_onSessionChanged);
    _load();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    super.dispose();
  }

  void _onSessionChanged() {
    final nextBranch = widget.session.selectedBranch?.id;
    if (nextBranch != _branchId) {
      _branchId = nextBranch;
      _load();
    }
  }

  Future<void> _load() async {
    final businessId = _businessId;
    if (businessId == null) {
      setState(() {
        _loading = false;
        _error = 'Chưa xác định cơ sở kinh doanh.';
      });
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final result = await _api.load(
        businessId: businessId,
        branchId: _branchId,
        days: _days,
      );
      if (!mounted) return;
      setState(() {
        _report = result;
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
        _error = 'Không thể tải báo cáo khách quay lại: $e';
        _loading = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final report = _report;
    final visible = report == null
        ? const <ReturningCustomerItem>[]
        : (_onlyImproved
            ? report.returningCustomers.where((c) => c.improvedToSatisfied).toList()
            : report.returningCustomers);

    return AdminPage(
      title: 'Khách từng chê quay lại',
      subtitle: 'D5-06 · Đo lường hiệu quả giữ chân và chuyển hóa khách từng đánh giá 1–3 sao.',
      actions: OutlinedButton.icon(
        onPressed: _loading ? null : _load,
        icon: const Icon(Icons.refresh, size: 18),
        label: const Text('Làm mới'),
      ),
      children: [
        Wrap(
          spacing: 8,
          runSpacing: 8,
          children: [
            for (final opt in const [(30, '30 ngày'), (90, '90 ngày'), (180, '180 ngày'), (365, '1 năm')])
              ChoiceChip(
                key: Key('returning-period-${opt.$1}'),
                label: Text(opt.$2),
                selected: _days == opt.$1,
                onSelected: (_) {
                  setState(() => _days = opt.$1);
                  _load();
                },
              ),
            FilterChip(
              key: const Key('returning-improved-filter'),
              label: const Text('Chỉ xem đã hài lòng lại (4–5★)'),
              selected: _onlyImproved,
              onSelected: (v) => setState(() => _onlyImproved = v),
            ),
          ],
        ),
        const SizedBox(height: 16),
        if (_loading)
          const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()))
        else if (_error != null)
          NoticeBanner(
            type: NoticeType.error,
            message: _error!,
            action: TextButton(onPressed: _load, child: const Text('Thử lại')),
          )
        else if (report != null) ...[
          Wrap(
            spacing: 12,
            runSpacing: 12,
            children: [
              _StatCard(
                key: const Key('kpi-detractors'),
                title: 'Khách từng chê (1–3★)',
                value: '${report.totalDetractors}',
                color: const Color(0xFFDC2626),
              ),
              _StatCard(
                key: const Key('kpi-returned'),
                title: 'Khách đã quay lại',
                value: '${report.returnedCount}',
                color: const Color(0xFF2563EB),
              ),
              _StatCard(
                key: const Key('kpi-return-rate'),
                title: 'Tỷ lệ giữ chân',
                value: '${report.returnRatePercent.toStringAsFixed(1)}%',
                color: const Color(0xFF059669),
              ),
              _StatCard(
                key: const Key('kpi-recovery-rate'),
                title: 'Chuyển sang 4–5★',
                value: '${report.recoveryRatePercent.toStringAsFixed(1)}%',
                subtitle: 'TB ${report.avgDaysToReturn.toStringAsFixed(1)} ngày quay lại',
                color: const Color(0xFFD97706),
              ),
            ],
          ),
          const SizedBox(height: 16),
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Tiến độ giữ chân khách từng chê', style: Theme.of(context).textTheme.titleSmall),
                  const SizedBox(height: 8),
                  LinearProgressIndicator(
                    value: (report.returnRatePercent / 100.0).clamp(0.0, 1.0),
                    minHeight: 12,
                    borderRadius: BorderRadius.circular(6),
                  ),
                  const SizedBox(height: 16),
                  Text('Danh sách khách đã quay lại (${visible.length})',
                      style: Theme.of(context).textTheme.titleMedium),
                  const SizedBox(height: 8),
                  if (visible.isEmpty)
                    const NoticeBanner(message: 'Chưa có khách từng chê nào quay lại trong kỳ đã chọn.')
                  else
                    Column(
                      children: [
                        for (final item in visible)
                          ListTile(
                            key: Key('returning-row-${item.customerKey}'),
                            contentPadding: EdgeInsets.zero,
                            leading: CircleAvatar(
                              backgroundColor: item.improvedToSatisfied
                                  ? const Color(0xFF059669)
                                  : const Color(0xFFD97706),
                              foregroundColor: Colors.white,
                              child: Text('${item.latestStarRating ?? item.initialStarRating}★'),
                            ),
                            title: Text(item.customerName, style: const TextStyle(fontWeight: FontWeight.w600)),
                            subtitle: Text(
                              [
                                if (item.customerPhone?.isNotEmpty == true) item.customerPhone!,
                                'Ban đầu ${item.initialStarRating}★ → Gần nhất ${item.latestStarRating ?? '-'}★',
                                'Quay lại ${item.returnVisitCount} lần (sau ${item.daysToReturn} ngày)',
                              ].join(' · '),
                            ),
                            trailing: item.improvedToSatisfied
                                ? const Chip(
                                    label: Text('Đã hài lòng lại', style: TextStyle(fontSize: 12)),
                                    backgroundColor: Color(0xFFDCFCE7),
                                  )
                                : const Chip(
                                    label: Text('Cần theo dõi', style: TextStyle(fontSize: 12)),
                                    backgroundColor: Color(0xFFFEF3C7),
                                  ),
                          ),
                      ],
                    ),
                ],
              ),
            ),
          ),
        ],
      ],
    );
  }
}

class _StatCard extends StatelessWidget {
  const _StatCard({
    super.key,
    required this.title,
    required this.value,
    required this.color,
    this.subtitle,
  });

  final String title;
  final String value;
  final Color color;
  final String? subtitle;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: 215,
      child: Card(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(title, style: Theme.of(context).textTheme.bodySmall),
              const SizedBox(height: 6),
              Text(
                value,
                style: Theme.of(context).textTheme.headlineSmall?.copyWith(
                  fontWeight: FontWeight.w800,
                  color: color,
                ),
              ),
              if (subtitle != null) ...[
                const SizedBox(height: 2),
                Text(subtitle!, style: Theme.of(context).textTheme.bodySmall),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
