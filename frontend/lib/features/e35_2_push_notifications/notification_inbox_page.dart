import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'push_deep_link.dart';
import 'push_notification_api.dart';

/// E35.2 / X6-01 · Hộp thư thông báo đẩy: mức ưu tiên, trạng thái đã đọc và deep link.
///
/// Bấm một thông báo sẽ mở đúng hồ sơ khiếu nại (D4-05) hoặc hộp thư đánh giá (D4-07),
/// dùng chung luồng điều hướng với cảnh báo X4-02.
class NotificationInboxPage extends StatefulWidget {
  const NotificationInboxPage({super.key, required this.session, this.api});

  final SessionController session;
  final PushNotificationApi? api;

  @override
  State<NotificationInboxPage> createState() => _NotificationInboxPageState();
}

class _NotificationInboxPageState extends State<NotificationInboxPage> {
  late final _api = widget.api ?? PushNotificationApi(widget.session.api);

  String _filter = 'all';
  PushInbox? _inbox;
  bool _loading = true;
  String? _error;
  String? _deletingId;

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
      final inbox = await _api.inbox(filter: _filter);
      if (!mounted) return;
      setState(() {
        _inbox = inbox;
        _loading = false;
      });
      widget.session.setUnreadNotifications(inbox.unread);
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.message;
        _loading = false;
      });
    }
  }

  Future<void> _open(PushNotificationItem item) async {
    final path = PushDeepLink.resolve(item);
    if (!item.read) {
      try {
        await _api.markRead(item.id);
      } on ApiException {
        // Không chặn việc mở hồ sơ chỉ vì đánh dấu đã đọc thất bại.
      }
    }
    if (!mounted) return;
    if (path != null) {
      context.go(path);
    } else {
      await _load();
    }
  }

  Future<void> _markAll() async {
    try {
      await _api.markAllRead();
    } on ApiException catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      return;
    }
    await _load();
  }

  Future<void> _delete(PushNotificationItem item) async {
    setState(() => _deletingId = item.id);
    try {
      await _api.delete(item.id);
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã xoá thông báo.')));
    } on ApiException catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    } finally {
      if (mounted) setState(() => _deletingId = null);
    }
    if (mounted) await _load();
  }

  @override
  Widget build(BuildContext context) {
    final inbox = _inbox;
    return AdminPage(
      title: 'Thông báo',
      subtitle: 'X6-01 · Thông báo đẩy có mức ưu tiên, bấm vào mở đúng hồ sơ cần xử lý.',
      actions: Wrap(
        spacing: AppSpace.sm,
        runSpacing: AppSpace.sm,
        children: [
          OutlinedButton.icon(
            onPressed: _loading ? null : _load,
            icon: const Icon(Icons.refresh, size: 18),
            label: const Text('Làm mới'),
          ),
          FilledButton.icon(
            onPressed: _loading || (inbox?.unread ?? 0) == 0 ? null : _markAll,
            icon: const Icon(Icons.done_all, size: 18),
            label: Text('Đọc tất cả${inbox == null || inbox.unread == 0 ? '' : ' (${inbox.unread})'}'),
          ),
        ],
      ),
      children: [
        Wrap(
          spacing: AppSpace.sm,
          children: [
            for (final option in const [('all', 'Tất cả'), ('unread', 'Chưa đọc')])
              ChoiceChip(
                label: Text(option.$2),
                selected: _filter == option.$1,
                onSelected: (_) {
                  setState(() => _filter = option.$1);
                  _load();
                },
              ),
          ],
        ),
        const SizedBox(height: AppSpace.lg),
        if (inbox != null && !inbox.pushEnabled && !_loading)
          const Padding(
            padding: EdgeInsets.only(bottom: AppSpace.lg),
            child: NoticeBanner(
              type: NoticeType.info,
              title: 'Chưa bật đẩy tới điện thoại',
              message: 'Máy chủ chưa cấu hình FCM nên thông báo chỉ nằm trong hộp thư này. '
                  'Khi có khoá Firebase, các thông báo đang chờ sẽ được đẩy đi, không cần tạo lại.',
            ),
          ),
        _buildBody(context),
      ],
    );
  }

  Widget _buildBody(BuildContext context) {
    if (_loading) {
      return const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()));
    }
    if (_error != null) {
      return NoticeBanner(
        type: NoticeType.error,
        message: _error!,
        action: TextButton(onPressed: _load, child: const Text('Thử lại')),
      );
    }
    final items = _inbox?.items ?? const <PushNotificationItem>[];
    if (items.isEmpty) {
      return NoticeBanner(
        type: NoticeType.info,
        message: _filter == 'unread'
            ? 'Không còn thông báo chưa đọc.'
            : 'Chưa có thông báo nào. Khi khách để lại góp ý dưới 4 sao, thông báo sẽ xuất hiện ở đây.',
      );
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        for (final item in items)
          _NotificationTile(
            item: item,
            onTap: () => _open(item),
            onDelete: () => _delete(item),
            deleting: _deletingId == item.id,
          ),
      ],
    );
  }
}

class _NotificationTile extends StatelessWidget {
  const _NotificationTile({
    required this.item,
    required this.onTap,
    required this.onDelete,
    this.deleting = false,
  });

  final PushNotificationItem item;
  final VoidCallback onTap;
  final VoidCallback onDelete;
  final bool deleting;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    final accent = item.urgent ? colors.error : colors.secondary;
    return Padding(
      padding: const EdgeInsets.only(bottom: AppSpace.sm),
      child: Material(
        color: item.read ? colors.surface : colors.secondarySoft,
        borderRadius: BorderRadius.circular(10),
        child: InkWell(
          borderRadius: BorderRadius.circular(10),
          onTap: onTap,
          child: Container(
            padding: const EdgeInsets.all(AppSpace.md),
            decoration: BoxDecoration(
              borderRadius: BorderRadius.circular(10),
              border: Border.all(color: item.read ? colors.border : colors.secondaryBorder),
            ),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Container(
                  width: 38,
                  height: 38,
                  decoration: BoxDecoration(color: accent.withValues(alpha: 0.12), shape: BoxShape.circle),
                  child: Icon(item.urgent ? Icons.priority_high : Icons.notifications_none, size: 20, color: accent),
                ),
                const SizedBox(width: AppSpace.md),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          if (item.urgent) ...[
                            const _UrgentBadge(),
                            const SizedBox(width: 8),
                          ],
                          Expanded(
                            child: Text(
                              item.title,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(
                                fontWeight: item.read ? FontWeight.w500 : FontWeight.w700,
                                color: colors.textPrimary,
                              ),
                            ),
                          ),
                          if (!item.read)
                            Container(
                              width: 8,
                              height: 8,
                              decoration: BoxDecoration(color: accent, shape: BoxShape.circle),
                            ),
                        ],
                      ),
                      const SizedBox(height: 4),
                      Text(
                        item.body,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(color: colors.textSecondary, fontSize: 13),
                      ),
                      const SizedBox(height: 6),
                      Row(
                        children: [
                          Icon(Icons.schedule, size: 13, color: colors.textMuted),
                          const SizedBox(width: 4),
                          Text(_formatTime(item.createdAt), style: TextStyle(color: colors.textMuted, fontSize: 12)),
                          if (PushDeepLink.resolve(item) != null) ...[
                            const SizedBox(width: 12),
                            Icon(Icons.open_in_new, size: 13, color: colors.textMuted),
                            const SizedBox(width: 4),
                            Text('Mở hồ sơ', style: TextStyle(color: colors.textMuted, fontSize: 12)),
                          ],
                        ],
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 4),
                IconButton(
                  tooltip: 'Xoá thông báo',
                  icon: deleting
                      ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2))
                      : const Icon(Icons.delete_outline, size: 20),
                  color: colors.textMuted,
                  visualDensity: VisualDensity.compact,
                  padding: EdgeInsets.zero,
                  constraints: const BoxConstraints(minWidth: 36, minHeight: 36),
                  onPressed: deleting ? null : onDelete,
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  static String _formatTime(DateTime? value) {
    if (value == null) return '';
    String two(int n) => n.toString().padLeft(2, '0');
    return '${two(value.hour)}:${two(value.minute)} · ${two(value.day)}/${two(value.month)}/${value.year}';
  }
}

class _UrgentBadge extends StatelessWidget {
  const _UrgentBadge();

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
      decoration: BoxDecoration(color: colors.errorSoft, borderRadius: BorderRadius.circular(4)),
      child: Text(
        'KHẨN',
        style: TextStyle(color: colors.error, fontSize: 10, fontWeight: FontWeight.w700, letterSpacing: 0.4),
      ),
    );
  }
}
