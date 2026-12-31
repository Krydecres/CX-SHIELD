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
  String? _category;
  bool _showQuietHours = false;
  PushInbox? _inbox;
  bool _loading = true;
  String? _error;
  String? _deletingId;
  String? _pinningId;

  List<NotificationPreference> _preferences = const [];
  bool _prefsLoading = false;
  bool _prefsSaving = false;
  String? _prefsError;

  static const _categoryOptions = <(String?, String)>[
    (null, 'Mọi loại'),
    ('COMPLAINT', 'Khiếu nại'),
    ('REVIEW', 'Đánh giá'),
    ('SYSTEM', 'Hệ thống'),
    ('BILLING', 'Thanh toán'),
  ];

  static const _timeSlots = <String>[
    '00:00', '01:00', '02:00', '03:00', '04:00', '05:00',
    '06:00', '07:00', '08:00', '09:00', '10:00', '11:00',
    '12:00', '13:00', '14:00', '15:00', '16:00', '17:00',
    '18:00', '19:00', '20:00', '21:00', '22:00', '23:00',
  ];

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
      final inbox = _category == null
          ? await _api.inbox(filter: _filter)
          : await _api.inboxByCategory(filter: _filter, category: _category);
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

  /// SCRUM-493 (E35.3): Ghim hoặc bỏ ghim việc cần làm trên thông báo.
  Future<void> _togglePin(PushNotificationItem item) async {
    setState(() => _pinningId = item.id);
    try {
      final updated = await _api.togglePin(item.id, pinned: !item.pinned);
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(updated.pinned ? 'Đã ghim việc cần làm.' : 'Đã bỏ ghim thông báo.')),
      );
    } on ApiException catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    } finally {
      if (mounted) setState(() => _pinningId = null);
    }
    if (mounted) await _load();
  }

  Future<void> _openQuietHours() async {
    final next = !_showQuietHours;
    setState(() => _showQuietHours = next);
    if (next && _preferences.isEmpty) {
      await _loadPreferences();
    }
  }

  Future<void> _loadPreferences() async {
    setState(() {
      _prefsLoading = true;
      _prefsError = null;
    });
    try {
      final prefs = await _api.getPreferences();
      if (!mounted) return;
      setState(() {
        _preferences = prefs;
        _prefsLoading = false;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _prefsError = e.message;
        _prefsLoading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _prefsError = 'Không thể tải cấu hình giờ yên tĩnh: $e';
        _prefsLoading = false;
      });
    }
  }

  void _updatePreference(int index, NotificationPreference updated) {
    setState(() {
      final list = List<NotificationPreference>.from(_preferences);
      list[index] = updated;
      _preferences = list;
      _prefsError = null;
    });
  }

  void _applyNightQuietPreset() {
    setState(() {
      _preferences = _preferences
          .map((p) => p.copyWith(quietFrom: '22:00', quietTo: '07:00'))
          .toList();
      _prefsError = null;
    });
  }

  Future<void> _savePreferences() async {
    for (final pref in _preferences) {
      if (pref.hasQuietHours && pref.quietFrom == pref.quietTo) {
        setState(() {
          _prefsError = 'Giờ bắt đầu và giờ kết thúc của "${pref.label}" không được trùng nhau.';
        });
        return;
      }
    }
    setState(() {
      _prefsSaving = true;
      _prefsError = null;
    });
    try {
      final saved = await _api.savePreferences(_preferences);
      if (!mounted) return;
      setState(() {
        _preferences = saved;
        _prefsSaving = false;
      });
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Đã lưu cài đặt giờ yên tĩnh.')),
      );
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _prefsError = e.message;
        _prefsSaving = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _prefsError = 'Không thể lưu cấu hình giờ yên tĩnh: $e';
        _prefsSaving = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final inbox = _inbox;
    return AdminPage(
      title: 'Thông báo',
      subtitle: 'M6-03 · Hộp thư thông báo trong ứng dụng, ghim việc cần làm và giờ yên tĩnh.',
      actions: Wrap(
        spacing: AppSpace.sm,
        runSpacing: AppSpace.sm,
        children: [
          OutlinedButton.icon(
            key: const Key('notif-quiet-hours-toggle'),
            onPressed: _openQuietHours,
            icon: Icon(_showQuietHours ? Icons.inbox_outlined : Icons.bedtime_outlined, size: 18),
            label: Text(_showQuietHours ? 'Quay lại hộp thư' : 'Giờ yên tĩnh'),
          ),
          if (!_showQuietHours) ...[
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
        ],
      ),
      children: _showQuietHours
          ? [_buildQuietHoursPanel(context)]
          : [
              Wrap(
                spacing: AppSpace.sm,
                runSpacing: AppSpace.sm,
                children: [
                  for (final option in const [
                    ('all', 'Tất cả'),
                    ('unread', 'Chưa đọc'),
                    ('pinned', 'Đã ghim'),
                  ])
                    ChoiceChip(
                      key: Key('notif-filter-${option.$1}'),
                      label: Text(
                        option.$1 == 'pinned' && (inbox?.pinnedCount ?? 0) > 0
                            ? '${option.$2} (${inbox!.pinnedCount})'
                            : option.$2,
                      ),
                      selected: _filter == option.$1,
                      onSelected: (_) {
                        setState(() => _filter = option.$1);
                        _load();
                      },
                    ),
                ],
              ),
              const SizedBox(height: AppSpace.sm),
              Wrap(
                spacing: AppSpace.sm,
                runSpacing: AppSpace.sm,
                children: [
                  for (final option in _categoryOptions)
                    FilterChip(
                      key: Key('notif-cat-${option.$1 ?? 'ALL'}'),
                      label: Text(option.$2),
                      selected: _category == option.$1,
                      onSelected: (_) {
                        setState(() => _category = option.$1);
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

  Widget _buildQuietHoursPanel(BuildContext context) {
    if (_prefsLoading) {
      return const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()));
    }
    return Column(
      key: const Key('notif-quiet-hours-panel'),
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const NoticeBanner(
          type: NoticeType.info,
          title: 'Giờ yên tĩnh theo từng loại thông báo',
          message: 'Thông báo thường phát sinh trong khung giờ yên tĩnh sẽ không rung chuông làm phiền '
              'nhưng vẫn được lưu đầy đủ trong hộp thư. Ca KHẨN (URGENT) vẫn xuyên qua giờ yên tĩnh.',
        ),
        const SizedBox(height: AppSpace.md),
        if (_prefsError != null) ...[
          NoticeBanner(
            type: NoticeType.error,
            message: _prefsError!,
            action: _preferences.isEmpty
                ? TextButton(onPressed: _loadPreferences, child: const Text('Thử lại'))
                : null,
          ),
          const SizedBox(height: AppSpace.md),
        ],
        Wrap(
          spacing: AppSpace.sm,
          runSpacing: AppSpace.sm,
          alignment: WrapAlignment.spaceBetween,
          children: [
            OutlinedButton.icon(
              key: const Key('quiet-hours-preset-night'),
              onPressed: _preferences.isEmpty || _prefsSaving ? null : _applyNightQuietPreset,
              icon: const Icon(Icons.nights_stay_outlined, size: 18),
              label: const Text('Áp dụng 22:00 – 07:00 cho tất cả'),
            ),
            FilledButton.icon(
              key: const Key('quiet-hours-save-button'),
              onPressed: _preferences.isEmpty || _prefsSaving ? null : _savePreferences,
              icon: _prefsSaving
                  ? const SizedBox(width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2))
                  : const Icon(Icons.save_outlined, size: 18),
              label: const Text('Lưu cài đặt giờ yên tĩnh'),
            ),
          ],
        ),
        const SizedBox(height: AppSpace.md),
        for (var i = 0; i < _preferences.length; i++)
          _QuietHoursCard(
            pref: _preferences[i],
            timeSlots: _timeSlots,
            onChanged: (updated) => _updatePreference(i, updated),
          ),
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
            : (_filter == 'pinned'
                ? 'Chưa có thông báo nào được ghim.'
                : 'Chưa có thông báo nào. Khi khách để lại góp ý dưới 4 sao, thông báo sẽ xuất hiện ở đây.'),
      );
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        for (final item in items)
          _NotificationTile(
            item: item,
            onTap: () => _open(item),
            onPin: () => _togglePin(item),
            onDelete: () => _delete(item),
            pinning: _pinningId == item.id,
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
    required this.onPin,
    required this.onDelete,
    this.pinning = false,
    this.deleting = false,
  });

  final PushNotificationItem item;
  final VoidCallback onTap;
  final VoidCallback onPin;
  final VoidCallback onDelete;
  final bool pinning;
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
                          if (item.pinned) ...[
                            Container(
                              key: Key('notif-pinned-badge-${item.id}'),
                              padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                              decoration: BoxDecoration(
                                color: const Color(0xFFFEF3C7),
                                borderRadius: BorderRadius.circular(4),
                              ),
                              child: const Text(
                                'ĐÃ GHIM',
                                style: TextStyle(
                                  color: Color(0xFFB45309),
                                  fontSize: 10,
                                  fontWeight: FontWeight.w700,
                                  letterSpacing: 0.4,
                                ),
                              ),
                            ),
                            const SizedBox(width: 6),
                          ],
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
                      Wrap(
                        spacing: 12,
                        runSpacing: 2,
                        children: [
                          Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Icon(Icons.schedule, size: 13, color: colors.textMuted),
                              const SizedBox(width: 4),
                              Text(_formatTime(item.createdAt), style: TextStyle(color: colors.textMuted, fontSize: 12)),
                            ],
                          ),
                          if (PushDeepLink.resolve(item) != null)
                            Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Icon(Icons.open_in_new, size: 13, color: colors.textMuted),
                                const SizedBox(width: 4),
                                Text('Mở hồ sơ', style: TextStyle(color: colors.textMuted, fontSize: 12)),
                              ],
                            ),
                        ],
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 4),
                IconButton(
                  key: Key('notif-pin-button-${item.id}'),
                  tooltip: item.pinned ? 'Bỏ ghim' : 'Ghim việc cần làm',
                  icon: pinning
                      ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2))
                      : Icon(
                          item.pinned ? Icons.push_pin : Icons.push_pin_outlined,
                          size: 20,
                        ),
                  color: item.pinned ? const Color(0xFFB45309) : colors.textMuted,
                  visualDensity: VisualDensity.compact,
                  padding: EdgeInsets.zero,
                  constraints: const BoxConstraints(minWidth: 36, minHeight: 36),
                  onPressed: pinning || deleting ? null : onPin,
                ),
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

class _QuietHoursCard extends StatelessWidget {
  const _QuietHoursCard({
    required this.pref,
    required this.timeSlots,
    required this.onChanged,
  });

  final NotificationPreference pref;
  final List<String> timeSlots;
  final ValueChanged<NotificationPreference> onChanged;

  @override
  Widget build(BuildContext context) {
    final slots = List<String>.from(timeSlots);
    if (pref.quietFrom != null && !slots.contains(pref.quietFrom)) {
      slots.add(pref.quietFrom!);
    }
    if (pref.quietTo != null && !slots.contains(pref.quietTo)) {
      slots.add(pref.quietTo!);
    }
    slots.sort();

    return Card(
      key: Key('quiet-card-${pref.category}'),
      margin: const EdgeInsets.only(bottom: AppSpace.md),
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.md),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(pref.label, style: Theme.of(context).textTheme.titleSmall),
                      if (pref.inQuietHoursNow)
                        const Text(
                          'Đang trong khung giờ yên tĩnh',
                          style: TextStyle(color: Color(0xFF2563EB), fontSize: 12, fontWeight: FontWeight.w600),
                        ),
                    ],
                  ),
                ),
                Switch(
                  key: Key('quiet-push-switch-${pref.category}'),
                  value: pref.pushEnabled,
                  onChanged: (val) => onChanged(pref.copyWith(pushEnabled: val)),
                ),
              ],
            ),
            const SizedBox(height: AppSpace.sm),
            Wrap(
              spacing: AppSpace.md,
              runSpacing: AppSpace.sm,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                SizedBox(
                  width: 260,
                  child: DropdownButtonFormField<int>(
                    key: Key('quiet-priority-${pref.category}'),
                    initialValue: pref.minPriority >= 2 ? 2 : 1,
                    isExpanded: true,
                    decoration: const InputDecoration(
                      labelText: 'Mức ưu tiên nhận đẩy',
                      isDense: true,
                    ),
                    items: const [
                      DropdownMenuItem(value: 1, child: Text('Tất cả mức độ', overflow: TextOverflow.ellipsis)),
                      DropdownMenuItem(value: 2, child: Text('Chỉ ca KHẨN (URGENT)', overflow: TextOverflow.ellipsis)),
                    ],
                    onChanged: pref.pushEnabled
                        ? (val) => onChanged(pref.copyWith(minPriority: val ?? 1))
                        : null,
                  ),
                ),
                Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Checkbox(
                      key: Key('quiet-enable-${pref.category}'),
                      value: pref.hasQuietHours,
                      onChanged: pref.pushEnabled
                          ? (checked) {
                              if (checked == true) {
                                onChanged(pref.copyWith(quietFrom: '22:00', quietTo: '07:00'));
                              } else {
                                onChanged(pref.copyWith(clearQuietHours: true));
                              }
                            }
                          : null,
                    ),
                    const Text('Bật giờ yên tĩnh'),
                  ],
                ),
                if (pref.hasQuietHours) ...[
                  SizedBox(
                    width: 150,
                    child: DropdownButtonFormField<String>(
                      key: Key('quiet-from-${pref.category}'),
                      initialValue: pref.quietFrom,
                      isExpanded: true,
                      decoration: const InputDecoration(labelText: 'Từ giờ', isDense: true),
                      items: [
                        for (final slot in slots) DropdownMenuItem(value: slot, child: Text(slot)),
                      ],
                      onChanged: pref.pushEnabled
                          ? (val) => onChanged(pref.copyWith(quietFrom: val))
                          : null,
                    ),
                  ),
                  SizedBox(
                    width: 150,
                    child: DropdownButtonFormField<String>(
                      key: Key('quiet-to-${pref.category}'),
                      initialValue: pref.quietTo,
                      isExpanded: true,
                      decoration: const InputDecoration(labelText: 'Đến giờ', isDense: true),
                      items: [
                        for (final slot in slots) DropdownMenuItem(value: slot, child: Text(slot)),
                      ],
                      onChanged: pref.pushEnabled
                          ? (val) => onChanged(pref.copyWith(quietTo: val))
                          : null,
                    ),
                  ),
                ],
              ],
            ),
          ],
        ),
      ),
    );
  }
}
