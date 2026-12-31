import 'dart:async';

import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'urgent_api.dart';
import 'urgent_models.dart';

const _managerRoles = {'OWNER', 'BRANCH_MANAGER'};

/// X4-03 · Cảnh báo khẩn: khách yêu cầu gọi lại / vượt ngưỡng khủng hoảng (E26.2).
/// Danh sách tự làm mới mỗi 30 giây; nhân viên gọi lại khách rồi bấm "Đã xử lý".
class UrgentAlertsPage extends StatefulWidget {
  const UrgentAlertsPage({super.key, required this.session, this.refreshInterval = const Duration(seconds: 30)});

  final SessionController session;
  final Duration refreshInterval;

  @override
  State<UrgentAlertsPage> createState() => _UrgentAlertsPageState();
}

class _UrgentAlertsPageState extends State<UrgentAlertsPage> {
  late final _api = UrgentApi(widget.session.api);
  List<UrgentAlert>? _alerts;
  UrgentSettings? _settings;
  bool _openOnly = true;
  String? _error;
  String? _loadedKey;
  Timer? _timer;

  bool get _isManager => _managerRoles.contains(widget.session.membership?.role);

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _onSessionChanged();
    _timer = Timer.periodic(widget.refreshInterval, (_) => _loadAlerts());
  }

  @override
  void dispose() {
    _timer?.cancel();
    widget.session.removeListener(_onSessionChanged);
    super.dispose();
  }

  void _onSessionChanged() {
    final key = '${widget.session.business?.id}/${widget.session.selectedBranch?.id}';
    if (key != _loadedKey && widget.session.selectedBranch != null) {
      _loadedKey = key;
      _loadAlerts();
      if (_isManager) _loadSettings();
    }
  }

  (String, String)? get _ids {
    final b = widget.session.business?.id;
    final br = widget.session.selectedBranch?.id;
    return b == null || br == null ? null : (b, br);
  }

  Future<void> _loadAlerts() async {
    final ids = _ids;
    if (ids == null) return;
    try {
      final alerts = await _api.list(ids.$1, ids.$2, openOnly: _openOnly);
      if (mounted) {
        setState(() {
          _alerts = alerts;
          _error = null;
        });
      }
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    }
  }

  Future<void> _loadSettings() async {
    final ids = _ids;
    if (ids == null) return;
    try {
      final s = await _api.settings(ids.$1, ids.$2);
      if (mounted) setState(() => _settings = s);
    } on ApiException {
      // Không chặn danh sách cảnh báo khi không đọc được cấu hình.
    }
  }

  Future<void> _acknowledge(UrgentAlert alert) async {
    final ids = _ids;
    if (ids == null) return;
    final note = TextEditingController(text: 'Đã gọi lại khách.');
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Xác nhận đã xử lý'),
        content: TextField(
          controller: note,
          maxLines: 2,
          decoration: const InputDecoration(labelText: 'Ghi chú xử lý'),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Huỷ')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Xác nhận')),
        ],
      ),
    );
    final text = note.text.trim();
    note.dispose();
    if (ok != true) return;
    try {
      await _api.acknowledge(ids.$1, ids.$2, alert.feedbackId, text);
      _loadAlerts();
    } on ApiException catch (e) {
      if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
    }
  }

  Future<void> _editSettings() async {
    final ids = _ids;
    final current = _settings;
    if (ids == null || current == null) return;
    final saved = await showDialog<UrgentSettings>(
      context: context,
      builder: (context) => _SettingsDialog(
        initial: current,
        onSave: (s) => _api.saveSettings(ids.$1, ids.$2, s),
        onTest: () => _api.test(ids.$1, ids.$2),
      ),
    );
    if (saved != null && mounted) setState(() => _settings = saved);
  }

  @override
  Widget build(BuildContext context) {
    final branch = widget.session.selectedBranch;
    final s = _settings;
    return AdminPage(
      title: 'Cảnh báo khẩn',
      subtitle: '${branch?.name ?? 'Chưa chọn chi nhánh'} · khách yêu cầu gọi lại, vượt ngưỡng khủng hoảng',
      actions: _isManager
          ? OutlinedButton.icon(
              onPressed: s == null ? null : _editSettings,
              icon: const Icon(Icons.phone_in_talk_outlined),
              label: const Text('SMS Flash & cuộc gọi'),
            )
          : null,
      children: [
        if (_isManager && s != null) ...[
          NoticeBanner(
            type: s.enabled ? NoticeType.success : NoticeType.warning,
            message: s.enabled
                ? 'Đang bật: ${[if (s.smsFlash) 'SMS Flash', if (s.voiceCall) 'cuộc gọi'].join(' + ')} tới ${s.phones.join(', ')}.'
                : 'Chưa bật SMS Flash / cuộc gọi. Cảnh báo vẫn gửi qua kênh Zalo / Telegram / Email đã cấu hình.',
          ),
          const SizedBox(height: AppSpace.lg),
        ],
        Row(
          children: [
            FilterChip(
              label: const Text('Chỉ cảnh báo chưa xử lý'),
              selected: _openOnly,
              onSelected: (v) {
                setState(() => _openOnly = v);
                _loadAlerts();
              },
            ),
            const Spacer(),
            IconButton(tooltip: 'Làm mới', onPressed: _loadAlerts, icon: const Icon(Icons.refresh)),
          ],
        ),
        const SizedBox(height: AppSpace.md),
        if (_error != null)
          NoticeBanner(type: NoticeType.error, message: _error!)
        else if (_alerts == null)
          const Padding(padding: EdgeInsets.all(32), child: Center(child: CircularProgressIndicator()))
        else if (_alerts!.isEmpty)
          const NoticeBanner(type: NoticeType.success, message: 'Không có cảnh báo khẩn nào trong 7 ngày qua.')
        else
          for (final a in _alerts!) ...[
            _AlertCard(alert: a, onAcknowledge: () => _acknowledge(a)),
            const SizedBox(height: AppSpace.md),
          ],
      ],
    );
  }
}

class _AlertCard extends StatelessWidget {
  const _AlertCard({required this.alert, required this.onAcknowledge});

  final UrgentAlert alert;
  final VoidCallback onAcknowledge;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    final a = alert;
    final label = a.crisis ? 'KHỦNG HOẢNG' : (a.urgentCallback ? 'KHÁCH YÊU CẦU GỌI LẠI' : 'KHẨN');
    return Card(
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(12),
        side: BorderSide(color: a.open ? colors.error : colors.border, width: a.open ? 1.5 : 1),
      ),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Wrap(
              spacing: AppSpace.md,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                Chip(
                  label: Text(label),
                  backgroundColor: a.open ? colors.errorSoft : colors.successSoft,
                ),
                Text('${_tableLabel(a.tableCode)} · ${a.starRating ?? '—'} sao · ${formatTime(a.submittedAt)}'),
              ],
            ),
            if (a.comment != null && a.comment!.isNotEmpty) ...[
              const SizedBox(height: AppSpace.sm),
              Text('"${a.comment}"'),
            ],
            const SizedBox(height: AppSpace.sm),
            Text(
              'Đã báo ${a.sentCount} lần (SMS Flash / cuộc gọi)'
              '${a.failedCount > 0 ? ' · lỗi ${a.failedCount}: ${a.errors ?? ''}' : ''}',
              style: Theme.of(context).textTheme.bodySmall,
            ),
            const SizedBox(height: AppSpace.md),
            Wrap(
              spacing: AppSpace.md,
              runSpacing: AppSpace.sm,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                if (a.customerPhone != null)
                  FilledButton.tonalIcon(
                    onPressed: () => launchUrl(Uri(scheme: 'tel', path: a.customerPhone)),
                    icon: const Icon(Icons.call),
                    label: Text('Gọi khách ${a.customerPhone}'),
                  )
                else
                  const Text('Khách không để lại / không đồng ý cho xem SĐT.'),
                if (a.open)
                  FilledButton.icon(
                    key: Key('urgent-ack-${a.feedbackId}'),
                    onPressed: onAcknowledge,
                    icon: const Icon(Icons.check),
                    label: const Text('Đã xử lý'),
                  )
                else
                  Text('Đã xử lý ${formatTime(a.acknowledgedAt)}${a.acknowledgedBy == null ? '' : ' · ${a.acknowledgedBy}'}'),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _SettingsDialog extends StatefulWidget {
  const _SettingsDialog({required this.initial, required this.onSave, required this.onTest});

  final UrgentSettings initial;
  final Future<UrgentSettings> Function(UrgentSettings) onSave;
  final Future<List<UrgentDelivery>> Function() onTest;

  @override
  State<_SettingsDialog> createState() => _SettingsDialogState();
}

class _SettingsDialogState extends State<_SettingsDialog> {
  late bool _enabled = widget.initial.enabled;
  late bool _sms = widget.initial.smsFlash;
  late bool _call = widget.initial.voiceCall;
  late bool _onUrgent = widget.initial.onUrgentCallback;
  late bool _onCrisis = widget.initial.onCrisis;
  late final _phones = TextEditingController(text: widget.initial.phones.join(', '));
  String? _error;
  String? _info;
  bool _busy = false;

  @override
  void dispose() {
    _phones.dispose();
    super.dispose();
  }

  UrgentSettings get _value => UrgentSettings(
        enabled: _enabled,
        phones: _phones.text.split(RegExp(r'[,;\n]')).map((p) => p.trim()).where((p) => p.isNotEmpty).toList(),
        smsFlash: _sms,
        voiceCall: _call,
        onUrgentCallback: _onUrgent,
        onCrisis: _onCrisis,
      );

  Future<void> _save() async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final saved = await widget.onSave(_value);
      if (mounted) Navigator.pop(context, saved);
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _test() async {
    setState(() {
      _busy = true;
      _error = null;
      _info = null;
    });
    try {
      await widget.onSave(_value);
      final result = await widget.onTest();
      final ok = result.where((d) => d.sent).length;
      final errors = result.where((d) => !d.sent).map((d) => '${d.recipient}: ${d.error}').toSet();
      if (mounted) {
        setState(() => _info = 'Gửi thử thành công $ok/${result.length}.${errors.isEmpty ? '' : ' ${errors.join(' · ')}'}');
      }
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final i = widget.initial;
    return AlertDialog(
      title: const Text('SMS Flash & cuộc gọi cảnh báo khẩn'),
      content: SizedBox(
        width: 460,
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                value: _enabled,
                onChanged: (v) => setState(() => _enabled = v),
                title: const Text('Bật cảnh báo khẩn qua điện thoại'),
              ),
              TextField(
                key: const Key('urgent-phones'),
                controller: _phones,
                decoration: const InputDecoration(
                  labelText: 'Số điện thoại nhận (tối đa 5, cách nhau dấu phẩy)',
                  hintText: '0901234567, 0912345678',
                ),
              ),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                value: _sms,
                onChanged: (v) => setState(() => _sms = v ?? _sms),
                title: const Text('SMS Flash (hiện ngay trên màn hình)'),
                subtitle: i.smsConfigured ? null : const Text('Máy chủ chưa có khoá SMS (SMS_API_URL / SMS_API_KEY).'),
              ),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                value: _call,
                onChanged: (v) => setState(() => _call = v ?? _call),
                title: const Text('Gọi điện đọc nội dung cảnh báo'),
                subtitle:
                    i.voiceConfigured ? null : const Text('Máy chủ chưa có khoá cuộc gọi (VOICE_API_URL / VOICE_API_KEY).'),
              ),
              const Divider(),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                value: _onUrgent,
                onChanged: (v) => setState(() => _onUrgent = v ?? _onUrgent),
                title: const Text('Khi khách bấm "yêu cầu gọi lại"'),
              ),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                value: _onCrisis,
                onChanged: (v) => setState(() => _onCrisis = v ?? _onCrisis),
                title: const Text('Khi chi nhánh vượt ngưỡng khủng hoảng'),
              ),
              if (_error != null) NoticeBanner(type: NoticeType.error, message: _error!),
              if (_info != null) NoticeBanner(type: NoticeType.info, message: _info!),
            ],
          ),
        ),
      ),
      actions: [
        TextButton(onPressed: _busy ? null : () => Navigator.pop(context), child: const Text('Đóng')),
        OutlinedButton(onPressed: _busy ? null : _test, child: const Text('Lưu và gửi thử')),
        FilledButton(onPressed: _busy ? null : _save, child: const Text('Lưu')),
      ],
    );
  }
}

/// Tên QR thường đã có chữ "Bàn" nên không ghép thêm lần nữa.
String _tableLabel(String? code) {
  final name = code?.trim() ?? '';
  if (name.isEmpty) return 'Bàn —';
  return name.toLowerCase().startsWith('bàn') || int.tryParse(name) == null ? name : 'Bàn $name';
}
