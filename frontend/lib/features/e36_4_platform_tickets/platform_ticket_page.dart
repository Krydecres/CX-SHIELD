import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/form_label.dart';
import '../../core/widgets/notice_banner.dart';
import '../e33_3_support_tickets/ticket_page.dart' show formatTicketDue, ticketLabel;
import 'platform_ticket_api.dart';

/// D6-13 / E36.4 — console vận hành nền tảng: xem, phản hồi và đóng ticket
/// của toàn bộ cơ sở. Chỉ tài khoản PLATFORM_ADMIN được truy cập.
class PlatformTicketPage extends StatefulWidget {
  const PlatformTicketPage({super.key, required this.session});

  final SessionController session;

  @override
  State<PlatformTicketPage> createState() => _PlatformTicketPageState();
}

class _PlatformTicketPageState extends State<PlatformTicketPage> {
  late final PlatformTicketApi _api;
  List<PlatformTicket> _tickets = const [];
  PlatformTicketStats _stats = const PlatformTicketStats();
  PlatformTicketDetailData? _detail;
  bool _loading = true;
  bool? _hasAccess;
  String? _error;
  String? _statusFilter;
  String? _severityFilter;
  final _replyController = TextEditingController();

  @override
  void initState() {
    super.initState();
    _api = PlatformTicketApi(ApiClient());
    _load();
  }

  @override
  void dispose() {
    _replyController.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final access = await _api.access();
      if (!mounted) return;
      if (!access) {
        setState(() {
          _hasAccess = false;
          _loading = false;
          _error = 'Tài khoản này không có quyền PLATFORM_ADMIN. '
              'Liên hệ quản trị hệ thống để được cấp quyền vận hành nền tảng.';
        });
        return;
      }
      final results = await Future.wait([
        _api.list(status: _statusFilter, severity: _severityFilter),
        _api.stats(),
      ]);
      if (!mounted) return;
      setState(() {
        _hasAccess = true;
        _tickets = results[0] as List<PlatformTicket>;
        _stats = results[1] as PlatformTicketStats;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.toString();
        _loading = false;
      });
    }
  }

  Future<void> _open(PlatformTicket ticket) async {
    try {
      final detail = await _api.detail(ticket.ticket.id);
      if (mounted) setState(() => _detail = detail);
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    }
  }

  Future<void> _reply() async {
    final detail = _detail;
    if (detail == null || _replyController.text.trim().isEmpty) return;
    try {
      await _api.reply(detail.ticket.ticket.id, _replyController.text.trim());
      _replyController.clear();
      await _open(detail.ticket);
      await _load();
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    }
  }

  Future<void> _setStatus(String status) async {
    final detail = _detail;
    if (detail == null) return;
    try {
      await _api.setStatus(detail.ticket.ticket.id, status);
      await _open(detail.ticket);
      await _load();
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    }
  }

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    return AdminPage(
      title: 'Hỗ trợ nền tảng',
      subtitle: 'D6-13 · E36.4 · Xem, phản hồi và đóng ticket của toàn bộ cơ sở (PLATFORM_ADMIN).',
      actions: OutlinedButton.icon(
        onPressed: _load,
        icon: const Icon(Icons.refresh_outlined, size: 18),
        label: const Text('Tải lại'),
      ),
      children: [
        if (_error != null) ...[
          NoticeBanner(message: _error!, type: NoticeType.error),
          const SizedBox(height: AppSpace.lg),
        ],
        if (_hasAccess == false) const SizedBox.shrink() else ...[
          Wrap(
            spacing: AppSpace.md,
            runSpacing: AppSpace.md,
            children: [
              _metric('Tổng ticket', '${_stats.total}', colors),
              _metric('Đang mở', '${_stats.open}', colors),
              _metric('Quá hạn SLA', '${_stats.overdue}', colors),
              _metric('Tỷ lệ phản hồi', '${_stats.responseRate.toStringAsFixed(1)}%', colors),
            ],
          ),
          const SizedBox(height: AppSpace.lg),
          _filters(),
          const SizedBox(height: AppSpace.lg),
          if (_loading)
            const Center(child: Padding(padding: EdgeInsets.all(AppSpace.xxl), child: CircularProgressIndicator()))
          else if (_detail != null)
            _detailCard(colors)
          else
            Card(
              child: Column(
                children: [
                  if (_tickets.isEmpty) const ListTile(title: Text('Chưa có ticket nào.')),
                  for (final item in _tickets)
                    ListTile(
                      leading: Icon(
                        item.ticket.overdue ? Icons.warning_amber : Icons.confirmation_number_outlined,
                        color: item.ticket.overdue ? Colors.red : colors.accent,
                      ),
                      title: Text(item.ticket.title),
                      subtitle: Text(
                        '${item.businessName} · ${ticketLabel(item.ticket.status)} · ${ticketLabel(item.ticket.severity)} · ${ticketLabel(item.ticket.ticketType)}',
                      ),
                      trailing: const Icon(Icons.chevron_right),
                      onTap: () => _open(item),
                    ),
                ],
              ),
            ),
        ],
      ],
    );
  }

  Widget _filters() {
    return Wrap(
      spacing: AppSpace.md,
      runSpacing: AppSpace.md,
      children: [
        SizedBox(
          width: 220,
          child: DropdownButtonFormField<String>(
            initialValue: _statusFilter ?? 'ALL',
            decoration: const InputDecoration(labelText: 'Trạng thái', border: OutlineInputBorder()),
            items: const [
              DropdownMenuItem(value: 'ALL', child: Text('Tất cả trạng thái')),
              DropdownMenuItem(value: 'OPEN', child: Text('OPEN')),
              DropdownMenuItem(value: 'IN_PROGRESS', child: Text('IN_PROGRESS')),
              DropdownMenuItem(value: 'WAITING', child: Text('WAITING')),
              DropdownMenuItem(value: 'RESOLVED', child: Text('RESOLVED')),
              DropdownMenuItem(value: 'CLOSED', child: Text('CLOSED')),
            ],
            onChanged: (value) {
              setState(() => _statusFilter = value == 'ALL' ? null : value);
              _load();
            },
          ),
        ),
        SizedBox(
          width: 220,
          child: DropdownButtonFormField<String>(
            initialValue: _severityFilter ?? 'ALL',
            decoration: const InputDecoration(labelText: 'Mức khẩn cấp', border: OutlineInputBorder()),
            items: const [
              DropdownMenuItem(value: 'ALL', child: Text('Tất cả mức độ')),
              DropdownMenuItem(value: 'URGENT', child: Text('URGENT')),
              DropdownMenuItem(value: 'HIGH', child: Text('HIGH')),
              DropdownMenuItem(value: 'NORMAL', child: Text('NORMAL')),
              DropdownMenuItem(value: 'LOW', child: Text('LOW')),
            ],
            onChanged: (value) {
              setState(() => _severityFilter = value == 'ALL' ? null : value);
              _load();
            },
          ),
        ),
      ],
    );
  }

  Widget _detailCard(AppColors colors) {
    final detail = _detail!;
    final ticket = detail.ticket.ticket;
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.lg),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            TextButton.icon(
              onPressed: () => setState(() => _detail = null),
              icon: const Icon(Icons.arrow_back, size: 18),
              label: const Text('Danh sách ticket'),
            ),
            Text('${detail.ticket.businessName} · ${ticket.title}',
                style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: AppSpace.sm),
            Text('${ticketLabel(ticket.status)} · ${ticketLabel(ticket.severity)} · ${ticketLabel(ticket.ticketType)}'),
            Text('Hạn phản hồi: ${formatTicketDue(ticket.slaDueAt)}'),
            if (ticket.assignedTo != null) Text('Đang phụ trách: ${ticket.assignedTo}'),
            const Divider(height: AppSpace.xl),
            Text(ticket.description),
            if (ticket.attachmentUrls.isNotEmpty) ...[
              const SizedBox(height: AppSpace.md),
              const FormLabel('Ảnh chụp màn hình đính kèm'),
              Wrap(
                spacing: AppSpace.sm,
                children: [
                  for (final url in ticket.attachmentUrls)
                    InkWell(
                      onTap: () => launchUrl(Uri.parse(url), mode: LaunchMode.externalApplication),
                      child: Image.network(url, width: 84, height: 84, fit: BoxFit.cover),
                    ),
                ],
              ),
            ],
            const Divider(height: AppSpace.xl),
            Text('Cuộc trao đổi', style: Theme.of(context).textTheme.titleMedium),
            for (final message in detail.messages)
              ListTile(
                dense: true,
                leading: Icon(
                  message.senderType == 'STAFF' ? Icons.support_agent : Icons.person_outline,
                  color: message.senderType == 'STAFF' ? colors.accent : colors.textMuted,
                ),
                title: Text(message.content),
                subtitle: Text(message.senderType),
              ),
            if (detail.messages.isEmpty) const Text('Chưa có phản hồi.'),
            const SizedBox(height: AppSpace.md),
            const FormLabel('Phản hồi từ vận hành'),
            TextField(
              controller: _replyController,
              maxLines: 3,
              decoration: const InputDecoration(border: OutlineInputBorder()),
            ),
            const SizedBox(height: AppSpace.md),
            Wrap(
              spacing: AppSpace.sm,
              runSpacing: AppSpace.sm,
              children: [
                FilledButton.icon(
                  onPressed: _reply,
                  icon: const Icon(Icons.send, size: 18),
                  label: const Text('Gửi phản hồi'),
                ),
                OutlinedButton(onPressed: () => _setStatus('IN_PROGRESS'), child: const Text('Nhận xử lý')),
                OutlinedButton(onPressed: () => _setStatus('WAITING'), child: const Text('Chờ khách')),
                OutlinedButton(onPressed: () => _setStatus('RESOLVED'), child: const Text('Đã xử lý')),
                OutlinedButton(onPressed: () => _setStatus('CLOSED'), child: const Text('Đóng ticket')),
              ],
            ),
          ],
        ),
      ),
    );
  }

  Widget _metric(String label, String value, AppColors colors) {
    return SizedBox(
      width: 160,
      child: Card(
        child: Padding(
          padding: const EdgeInsets.all(AppSpace.lg),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(label, style: Theme.of(context).textTheme.bodySmall),
              const SizedBox(height: AppSpace.xs),
              Text(value, style: Theme.of(context).textTheme.headlineSmall?.copyWith(color: colors.accent)),
            ],
          ),
        ),
      ),
    );
  }
}
