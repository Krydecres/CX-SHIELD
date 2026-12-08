import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import '../d4_04_complaints/complaint_api.dart';
import '../d4_04_complaints/complaint_models.dart';
import '../d5_01_dashboard/dashboard_api.dart';
import '../d5_01_dashboard/dashboard_models.dart';
import 'review_inbox_api.dart';

/// M6-02 / E35.1 · SCRUM-475 — trang chủ trong ngày của bản di động.
///
/// Gom ba việc của một buổi làm việc vào một màn: số liệu hôm nay (D5-01),
/// khiếu nại mới (D4-04) và đánh giá Google chờ trả lời (D4-07).
class MobileTodayPage extends StatefulWidget {
  const MobileTodayPage({
    super.key,
    required this.session,
    this.dashboardApi,
    this.complaintApi,
    this.reviewApi,
  });

  final SessionController session;
  final DashboardApi? dashboardApi;
  final ComplaintApi? complaintApi;
  final ReviewInboxApi? reviewApi;

  @override
  State<MobileTodayPage> createState() => _MobileTodayPageState();
}

class _MobileTodayPageState extends State<MobileTodayPage> {
  late final _dashboardApi = widget.dashboardApi ?? DashboardApi(widget.session.api);
  late final _complaintApi = widget.complaintApi ?? ComplaintApi(widget.session.api);
  late final _reviewApi = widget.reviewApi ?? ReviewInboxApi(widget.session.api);

  DashboardData? _data;
  List<ComplaintItem> _complaints = const [];
  ReviewInbox? _reviews;
  bool _loading = true;
  String? _error;
  String? _loadedKey;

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
    final key = '${widget.session.business?.id}|${widget.session.selectedBranch?.id}';
    if (key == _loadedKey) return;
    _loadedKey = key;
    _load();
  }

  Future<void> _load() async {
    final businessId = widget.session.business?.id;
    final branchId = widget.session.selectedBranch?.id;
    if (businessId == null) {
      setState(() {
        _loading = false;
        _data = null;
      });
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    final now = DateTime.now();
    final startOfDay = DateTime(now.year, now.month, now.day);
    try {
      final data = await _dashboardApi.load(
        businessId,
        branchId: branchId,
        from: startOfDay,
        to: now,
      );
      final complaints = branchId == null ? const <ComplaintItem>[] : await _complaintApi.list(branchId);
      ReviewInbox? reviews;
      if (branchId != null) {
        try {
          reviews = await _reviewApi.list(branchId);
        } on ApiException {
          reviews = const ReviewInbox(available: false, total: 0, items: []);
        }
      }
      if (!mounted) return;
      setState(() {
        _data = data;
        _complaints = complaints;
        _reviews = reviews;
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
        _error = 'Không tải được trang chủ: $e';
        _loading = false;
      });
    }
  }

  int get _newComplaints => _complaints.where((item) => item.status == 'NEW').length;

  int get _callbackComplaints => _complaints.where((item) => item.urgentCallback).length;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    return RefreshIndicator(
      onRefresh: _load,
      child: ListView(
        padding: const EdgeInsets.fromLTRB(AppSpace.lg, AppSpace.lg, AppSpace.lg, AppSpace.xxl),
        children: [
          _buildGreeting(context),
          const SizedBox(height: AppSpace.lg),
          if (_error != null)
            NoticeBanner(
              message: _error!,
              type: NoticeType.error,
              action: TextButton(onPressed: _load, child: const Text('Thử lại')),
            )
          else ...[
            _buildStats(context),
            const SizedBox(height: AppSpace.xl),
            _buildTodo(context),
            const SizedBox(height: AppSpace.xl),
            _buildLatestComplaints(context),
            const SizedBox(height: AppSpace.xl),
            if (widget.session.features['google_review_inbox'] != false) _buildLatestReviews(context),
          ],
          if (_loading)
            Padding(
              padding: const EdgeInsets.only(top: AppSpace.xl),
              child: Center(child: CircularProgressIndicator(color: colors.accent)),
            ),
        ],
      ),
    );
  }

  Widget _buildGreeting(BuildContext context) {
    final session = widget.session;
    final now = DateTime.now();
    final name = (session.me?.displayName ?? '').split(' ').last;
    final branch = session.selectedBranch?.name ?? 'Tất cả chi nhánh';
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                '${_greeting(now.hour)}${name.isEmpty ? '' : ', $name'}',
                style: Theme.of(context).textTheme.headlineSmall,
              ),
              const SizedBox(height: 2),
              Text(
                '${_weekday(now.weekday)}, ${_dayMonth(now)} · $branch',
                style: TextStyle(color: context.colors.textSecondary, fontSize: 13),
              ),
            ],
          ),
        ),
        IconButton(
          tooltip: 'Báo cáo đầy đủ',
          onPressed: () => context.go('/dashboard'),
          icon: const Icon(Icons.insights_outlined),
        ),
      ],
    );
  }

  Widget _buildStats(BuildContext context) {
    final data = _data;
    final tiles = [
      _StatTile(label: 'Lượt quét hôm nay', value: data == null ? '—' : formatCount(data.scanCount)),
      _StatTile(
        label: 'Hài lòng 4–5★',
        value: data == null ? '—' : formatPercent(data.satisfactionRate),
        note: data == null ? null : '${formatCount(data.ratedCount)} lượt chọn sao',
      ),
      _StatTile(
        label: 'Chuyển sang Google',
        value: data == null ? '—' : formatCount(data.googleRedirectCount),
      ),
      _StatTile(
        label: 'Đánh giá Google',
        value: data?.googleReviewCount == null ? '—' : formatCount(data!.googleReviewCount!),
        note: data?.googleReviewCount == null ? 'Chưa có dữ liệu' : null,
      ),
    ];
    return Column(
      children: [
        Row(children: [Expanded(child: tiles[0]), const SizedBox(width: AppSpace.md), Expanded(child: tiles[1])]),
        const SizedBox(height: AppSpace.md),
        Row(children: [Expanded(child: tiles[2]), const SizedBox(width: AppSpace.md), Expanded(child: tiles[3])]),
      ],
    );
  }

  Widget _buildTodo(BuildContext context) {
    final reviews = _reviews;
    final reviewValue = reviews == null || !reviews.available ? '—' : '${reviews.waitingCount}';
    final reviewNote = reviews != null && !reviews.available ? 'Chưa kết nối hộp thư Google' : null;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _SectionTitle('Cần xử lý'),
        const SizedBox(height: AppSpace.sm),
        _TodoTile(
          icon: Icons.support_agent_outlined,
          title: 'Khiếu nại mới',
          value: '$_newComplaints',
          onTap: () => context.go('/complaints'),
        ),
        if (widget.session.features['google_review_inbox'] != false)
          _TodoTile(
            icon: Icons.star_outline,
            title: 'Đánh giá chờ trả lời',
            value: reviewValue,
            note: reviewNote,
            onTap: () => context.go('/reviews'),
          ),
        _TodoTile(
          icon: Icons.phone_callback_outlined,
          title: 'Khách cần gọi lại',
          value: '$_callbackComplaints',
          onTap: () => context.go('/complaints'),
        ),
      ],
    );
  }

  Widget _buildLatestComplaints(BuildContext context) {
    final latest = _complaints.take(3).toList();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            Expanded(child: _SectionTitle('Khiếu nại mới nhất')),
            TextButton(onPressed: () => context.go('/complaints'), child: const Text('Xem tất cả')),
          ],
        ),
        if (latest.isEmpty)
          const NoticeBanner(message: 'Chưa có phản ánh 1–3 sao tại chi nhánh này.')
        else
          for (final item in latest)
            Card(
              margin: const EdgeInsets.only(bottom: AppSpace.sm),
              child: ListTile(
                contentPadding: const EdgeInsets.symmetric(horizontal: AppSpace.md, vertical: AppSpace.xs),
                leading: CircleAvatar(
                  backgroundColor: item.urgentCallback ? context.colors.errorSoft : context.colors.warningSoft,
                  child: Text(
                    '${item.starRating}★',
                    style: TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w700,
                      color: item.urgentCallback ? context.colors.error : context.colors.warning,
                    ),
                  ),
                ),
                title: Text(
                  item.tableCode?.isNotEmpty == true ? item.tableCode! : 'Phản ánh tại chi nhánh',
                  style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14),
                ),
                subtitle: Text(
                  [
                    if (item.submittedAt != null) _time(item.submittedAt!),
                    if (item.commentText?.isNotEmpty == true) item.commentText!,
                  ].join(' · '),
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(fontSize: 12),
                ),
                trailing: const Icon(Icons.chevron_right, size: 20),
                onTap: () => context.go('/complaints/${item.id}'),
              ),
            ),
      ],
    );
  }

  Widget _buildLatestReviews(BuildContext context) {
    final inbox = _reviews;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            Expanded(child: _SectionTitle('Đánh giá Google')),
            TextButton(onPressed: () => context.go('/reviews'), child: const Text('Mở hộp thư')),
          ],
        ),
        if (inbox == null)
          const NoticeBanner(message: 'Chọn chi nhánh để xem đánh giá Google.')
        else if (!inbox.available)
          const NoticeBanner(
            message: 'Hộp thư đánh giá Google chưa được kết nối. Khi E12.1 hoàn tất, đánh giá sẽ hiện tại đây.',
            type: NoticeType.info,
          )
        else if (inbox.items.isEmpty)
          const NoticeBanner(message: 'Chưa có đánh giá Google nào được đồng bộ.')
        else
          for (final review in inbox.items.take(3))
            Card(
              margin: const EdgeInsets.only(bottom: AppSpace.sm),
              child: ListTile(
                contentPadding: const EdgeInsets.symmetric(horizontal: AppSpace.md, vertical: AppSpace.xs),
                leading: CircleAvatar(
                  backgroundColor: review.replied ? context.colors.successSoft : context.colors.accentSoft,
                  child: Text(
                    '${review.rating}★',
                    style: TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w700,
                      color: review.replied ? context.colors.success : context.colors.accent,
                    ),
                  ),
                ),
                title: Text(review.author, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14)),
                subtitle: Text(
                  review.content,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(fontSize: 12),
                ),
                trailing: Icon(
                  review.replied ? Icons.mark_chat_read_outlined : Icons.mark_chat_unread_outlined,
                  size: 20,
                  color: review.replied ? context.colors.success : context.colors.accent,
                ),
                onTap: () => context.go('/reviews'),
              ),
            ),
      ],
    );
  }
}

class _SectionTitle extends StatelessWidget {
  const _SectionTitle(this.text);

  final String text;

  @override
  Widget build(BuildContext context) {
    return Text(text, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15));
  }
}

class _StatTile extends StatelessWidget {
  const _StatTile({required this.label, required this.value, this.note});

  final String label;
  final String value;
  final String? note;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    return Container(
      padding: const EdgeInsets.all(AppSpace.md),
      decoration: BoxDecoration(
        color: colors.surface,
        borderRadius: BorderRadius.circular(10),
        border: Border.all(color: colors.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(value, style: const TextStyle(fontSize: 22, fontWeight: FontWeight.w700)),
          const SizedBox(height: 2),
          Text(label, style: TextStyle(color: colors.textSecondary, fontSize: 12)),
          if (note != null)
            Padding(
              padding: const EdgeInsets.only(top: 2),
              child: Text(note!, style: TextStyle(color: colors.textMuted, fontSize: 11)),
            ),
        ],
      ),
    );
  }
}

class _TodoTile extends StatelessWidget {
  const _TodoTile({
    required this.icon,
    required this.title,
    required this.value,
    required this.onTap,
    this.note,
  });

  final IconData icon;
  final String title;
  final String value;
  final String? note;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    return Card(
      margin: const EdgeInsets.only(bottom: AppSpace.sm),
      child: ListTile(
        contentPadding: const EdgeInsets.symmetric(horizontal: AppSpace.md),
        leading: Icon(icon, color: colors.secondary),
        title: Text(title, style: const TextStyle(fontSize: 14, fontWeight: FontWeight.w500)),
        subtitle: note == null ? null : Text(note!, style: TextStyle(fontSize: 11, color: colors.textMuted)),
        trailing: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(value, style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700, color: colors.accent)),
            const SizedBox(width: 4),
            Icon(Icons.chevron_right, size: 20, color: colors.textMuted),
          ],
        ),
        onTap: onTap,
      ),
    );
  }
}

String _greeting(int hour) {
  if (hour < 11) return 'Chào buổi sáng';
  if (hour < 14) return 'Chào buổi trưa';
  if (hour < 18) return 'Chào buổi chiều';
  return 'Chào buổi tối';
}

String _weekday(int weekday) => switch (weekday) {
  DateTime.monday => 'Thứ Hai',
  DateTime.tuesday => 'Thứ Ba',
  DateTime.wednesday => 'Thứ Tư',
  DateTime.thursday => 'Thứ Năm',
  DateTime.friday => 'Thứ Sáu',
  DateTime.saturday => 'Thứ Bảy',
  _ => 'Chủ Nhật',
};

String _dayMonth(DateTime date) =>
    '${date.day.toString().padLeft(2, '0')}/${date.month.toString().padLeft(2, '0')}/${date.year}';

String _time(DateTime value) =>
    '${value.hour.toString().padLeft(2, '0')}:${value.minute.toString().padLeft(2, '0')} · ${_dayMonth(value)}';
