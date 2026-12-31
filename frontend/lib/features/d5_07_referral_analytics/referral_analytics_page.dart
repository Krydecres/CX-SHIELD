import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'referral_analytics_api.dart';

/// D5-07 (SCRUM-295 / E25.3): Dashboard thống kê tỷ lệ chuyển đổi giới thiệu & bảng xếp hạng đại sứ thương hiệu.
class ReferralAnalyticsPage extends StatefulWidget {
  const ReferralAnalyticsPage({super.key, required this.session, this.api});

  final SessionController session;
  final ReferralAnalyticsApi? api;

  @override
  State<ReferralAnalyticsPage> createState() => _ReferralAnalyticsPageState();
}

class _ReferralAnalyticsPageState extends State<ReferralAnalyticsPage> {
  late final _api = widget.api ?? ReferralAnalyticsApi(widget.session.api);

  int _days = 30;
  bool _loading = true;
  String? _error;
  ReferralAnalyticsSummary? _summary;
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
        _summary = result;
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
        _error = 'Không thể tải thống kê giới thiệu: $e';
        _loading = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final summary = _summary;
    return AdminPage(
      title: 'Thống kê giới thiệu bạn bè',
      subtitle: 'D5-07 · Tỷ lệ chuyển đổi liên kết giới thiệu và bảng xếp hạng đại sứ thương hiệu.',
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
            for (final opt in const [(7, '7 ngày'), (30, '30 ngày'), (90, '90 ngày'), (365, '1 năm')])
              ChoiceChip(
                key: Key('referral-period-${opt.$1}'),
                label: Text(opt.$2),
                selected: _days == opt.$1,
                onSelected: (_) {
                  setState(() => _days = opt.$1);
                  _load();
                },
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
        else if (summary != null) ...[
          Wrap(
            spacing: 12,
            runSpacing: 12,
            children: [
              _KpiTile(
                key: const Key('kpi-total-referrals'),
                label: 'Tổng mã giới thiệu',
                value: '${summary.totalReferrals}',
                icon: Icons.share_outlined,
                color: const Color(0xFF1D4ED8),
              ),
              _KpiTile(
                key: const Key('kpi-total-clicks'),
                label: 'Lượt bấm link',
                value: '${summary.totalClicks}',
                icon: Icons.ads_click_rounded,
                color: const Color(0xFF7C3AED),
              ),
              _KpiTile(
                key: const Key('kpi-total-conversions'),
                label: 'Khách mới nhận quà',
                value: '${summary.totalConversions}',
                icon: Icons.card_giftcard_rounded,
                color: const Color(0xFF059669),
              ),
              _KpiTile(
                key: const Key('kpi-conversion-rate'),
                label: 'Tỷ lệ chuyển đổi',
                value: '${summary.conversionRatePercent.toStringAsFixed(1)}%',
                icon: Icons.trending_up_rounded,
                color: const Color(0xFFD97706),
              ),
            ],
          ),
          const SizedBox(height: 20),
          Card(
            key: const Key('referral-ambassadors-card'),
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Bảng xếp hạng Đại sứ thương hiệu',
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                  const SizedBox(height: 4),
                  Text(
                    'Xếp theo số khách mới nhận quà thành công từ liên kết giới thiệu.',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                  const SizedBox(height: 12),
                  if (summary.topAmbassadors.isEmpty)
                    const NoticeBanner(
                      message: 'Chưa có lượt giới thiệu nào trong khoảng thời gian đã chọn.',
                    )
                  else
                    Column(
                      children: [
                        for (final item in summary.topAmbassadors)
                          ListTile(
                            key: Key('ambassador-row-${item.rank}'),
                            contentPadding: EdgeInsets.zero,
                            leading: CircleAvatar(
                              backgroundColor: _rankColor(item.rank),
                              foregroundColor: Colors.white,
                              child: Text('#${item.rank}', style: const TextStyle(fontWeight: FontWeight.bold)),
                            ),
                            title: Text(
                              item.referrerName,
                              style: const TextStyle(fontWeight: FontWeight.w600),
                            ),
                            subtitle: Text(
                              [
                                if (item.referrerPhone?.isNotEmpty == true) item.referrerPhone!,
                                'Mã: ${item.code}',
                                '${item.clicks} lượt bấm',
                              ].join(' · '),
                            ),
                            trailing: Column(
                              mainAxisAlignment: MainAxisAlignment.center,
                              crossAxisAlignment: CrossAxisAlignment.end,
                              children: [
                                Text(
                                  '${item.conversions} khách mới',
                                  style: const TextStyle(
                                    fontWeight: FontWeight.w700,
                                    color: Color(0xFF059669),
                                  ),
                                ),
                                Text(
                                  'Chuyển đổi ${item.conversionRatePercent.toStringAsFixed(1)}%',
                                  style: Theme.of(context).textTheme.bodySmall,
                                ),
                              ],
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

  static Color _rankColor(int rank) => switch (rank) {
    1 => const Color(0xFFD97706),
    2 => const Color(0xFF64748B),
    3 => const Color(0xFFB45309),
    _ => const Color(0xFF2563EB),
  };
}

class _KpiTile extends StatelessWidget {
  const _KpiTile({
    super.key,
    required this.label,
    required this.value,
    required this.icon,
    required this.color,
  });

  final String label;
  final String value;
  final IconData icon;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: 210,
      child: Card(
        child: Padding(
          padding: const EdgeInsets.all(16),
          child: Row(
            children: [
              Container(
                width: 40,
                height: 40,
                decoration: BoxDecoration(
                  color: color.withValues(alpha: 0.12),
                  borderRadius: BorderRadius.circular(10),
                ),
                child: Icon(icon, color: color, size: 22),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(label, style: Theme.of(context).textTheme.bodySmall),
                    const SizedBox(height: 2),
                    Text(
                      value,
                      style: Theme.of(context).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w800),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
