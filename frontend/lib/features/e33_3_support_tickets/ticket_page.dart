import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/form_label.dart';
import '../../core/widgets/notice_banner.dart';
import 'ticket_api.dart';

/// SCRUM-471 / E33.3 — D6-06 Gửi yêu cầu hỗ trợ & theo dõi ticket.
class TicketPage extends StatefulWidget {
  const TicketPage({super.key, required this.session});

  final SessionController session;

  @override
  State<TicketPage> createState() => _TicketPageState();
}

class _TicketPageState extends State<TicketPage> {
  late final TicketApi _api;
  List<Ticket> _tickets = const [];
  TicketStatsData _stats = const TicketStatsData();
  TicketDetailData? _detail;
  bool _loading = true;
  String? _error;

  final _title = TextEditingController();
  final _description = TextEditingController();
  final _replyController = TextEditingController();
  String _severity = 'NORMAL';
  String _type = 'TECHNICAL';
  final List<String> _attachments = [];
  bool _uploading = false;

  String? get _businessId => widget.session.business?.id;
  bool get _isOwner => (widget.session.membership?.role ?? '').toUpperCase() == 'OWNER';

  @override
  void initState() {
    super.initState();
    _api = TicketApi(ApiClient());
    _load();
  }

  @override
  void dispose() {
    _title.dispose();
    _description.dispose();
    _replyController.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    final bizId = _businessId;
    if (bizId == null) {
      setState(() {
        _loading = false;
        _error = 'Chưa chọn cơ sở.';
      });
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final results = await Future.wait([_api.list(bizId), _api.stats(bizId)]);
      if (mounted) {
        setState(() {
          _tickets = results[0] as List<Ticket>;
          _stats = results[1] as TicketStatsData;
          _loading = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _error = e.toString();
          _loading = false;
        });
      }
    }
  }

  Future<void> _pickAttachment() async {
    final picked = await ImagePicker().pickImage(source: ImageSource.gallery, imageQuality: 85);
    if (picked == null) return;
    setState(() => _uploading = true);
    try {
      final bytes = await picked.readAsBytes();
      // Ảnh đính kèm lưu trong CSDL qua API của backend (không dùng Supabase Storage).
      final url = await _api.client.uploadFile(
        bytes: bytes,
        fileName: picked.name,
        contentType: picked.mimeType ?? 'image/jpeg',
        purpose: 'TICKET_ATTACHMENT',
      );
      if (!mounted) return;
      setState(() => _attachments.add(url));
    } catch (e) {
      if (mounted) setState(() => _error = 'Không tải được ảnh đính kèm: $e');
    } finally {
      if (mounted) setState(() => _uploading = false);
    }
  }

  Future<void> _create() async {
    final bizId = _businessId;
    if (bizId == null || _title.text.trim().isEmpty || _description.text.trim().isEmpty) return;
    try {
      await _api.create(bizId, {
        'title': _title.text.trim(),
        'description': _description.text.trim(),
        'severity': _severity,
        'ticketType': _type,
        'attachmentUrls': List<String>.from(_attachments),
      });
      _title.clear();
      _description.clear();
      _attachments.clear();
      await _load();
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    }
  }

  Future<void> _open(Ticket ticket) async {
    final bizId = _businessId;
    if (bizId == null) return;
    try {
      final detail = await _api.detail(bizId, ticket.id);
      if (mounted) setState(() => _detail = detail);
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    }
  }

  Future<void> _reply() async {
    final bizId = _businessId;
    final ticket = _detail?.ticket;
    if (bizId == null || ticket == null || _replyController.text.trim().isEmpty) return;
    try {
      await _api.reply(bizId, ticket.id, _replyController.text.trim());
      _replyController.clear();
      await _open(ticket);
      await _load();
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    }
  }

  Future<void> _setStatus(String status) async {
    final bizId = _businessId;
    final ticket = _detail?.ticket;
    if (bizId == null || ticket == null) return;
    try {
      await _api.setStatus(bizId, ticket.id, status);
      await _open(ticket);
      await _load();
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    }
  }

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    return AdminPage(
      title: 'Yêu cầu hỗ trợ',
      subtitle: 'D6-06 · Gửi ticket, theo dõi phản hồi và cam kết thời gian xử lý (SLA).',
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
        if (_loading)
          const Center(child: Padding(padding: EdgeInsets.all(AppSpace.xxl), child: CircularProgressIndicator()))
        else if (_detail != null)
          _detailCard(colors)
        else ...[
          Card(
            child: Column(
              children: [
                if (_tickets.isEmpty) const ListTile(title: Text('Chưa có yêu cầu hỗ trợ nào.')),
                for (final ticket in _tickets)
                  ListTile(
                    leading: Icon(
                      ticket.overdue ? Icons.warning_amber : Icons.confirmation_number_outlined,
                      color: ticket.overdue ? Colors.red : colors.accent,
                    ),
                    title: Text(ticket.title),
                    subtitle: Text('${ticketLabel(ticket.status)} · ${ticketLabel(ticket.severity)} · ${ticketLabel(ticket.ticketType)}'),
                    trailing: const Icon(Icons.chevron_right),
                    onTap: () => _open(ticket),
                  ),
              ],
            ),
          ),
          const SizedBox(height: AppSpace.lg),
          _createCard(colors),
        ],
      ],
    );
  }

  Widget _createCard(AppColors colors) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.lg),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Gửi yêu cầu mới', style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: AppSpace.md),
            Row(
              children: [
                Expanded(
                  child: DropdownButtonFormField<String>(
                    isExpanded: true,
                    initialValue: _type,
                    onChanged: (v) => setState(() => _type = v ?? 'TECHNICAL'),
                    items: const ['TECHNICAL', 'BILLING', 'ACCOUNT', 'FEATURE', 'OTHER']
                        .map((e) => DropdownMenuItem(value: e, child: Text(ticketLabel(e))))
                        .toList(),
                    decoration: const InputDecoration(labelText: 'Loại yêu cầu', border: OutlineInputBorder()),
                  ),
                ),
                const SizedBox(width: AppSpace.md),
                Expanded(
                  child: DropdownButtonFormField<String>(
                    isExpanded: true,
                    initialValue: _severity,
                    onChanged: (v) => setState(() => _severity = v ?? 'NORMAL'),
                    items: const ['LOW', 'NORMAL', 'HIGH', 'URGENT']
                        .map((e) => DropdownMenuItem(value: e, child: Text(ticketLabel(e))))
                        .toList(),
                    decoration: const InputDecoration(labelText: 'Mức khẩn cấp', border: OutlineInputBorder()),
                  ),
                ),
              ],
            ),
            const SizedBox(height: AppSpace.md),
            _field('Tiêu đề', _title),
            const SizedBox(height: AppSpace.md),
            _field('Mô tả chi tiết', _description, maxLines: 3),
            const SizedBox(height: AppSpace.md),
            Wrap(
              spacing: AppSpace.sm,
              runSpacing: AppSpace.sm,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                OutlinedButton.icon(
                  onPressed: _uploading ? null : _pickAttachment,
                  icon: _uploading
                      ? const SizedBox.square(dimension: 16, child: CircularProgressIndicator(strokeWidth: 2))
                      : const Icon(Icons.attach_file, size: 18),
                  label: Text(_uploading ? 'Đang tải ảnh...' : 'Đính kèm ảnh chụp màn hình'),
                ),
                for (final url in _attachments)
                  Chip(
                    avatar: Image.network(url, width: 24, height: 24, fit: BoxFit.cover),
                    label: const Text('Ảnh đã đính kèm'),
                    onDeleted: () => setState(() => _attachments.remove(url)),
                  ),
              ],
            ),
            const SizedBox(height: AppSpace.md),
            FilledButton.icon(
              onPressed: _create,
              icon: const Icon(Icons.send, size: 18),
              label: const Text('Gửi yêu cầu'),
            ),
          ],
        ),
      ),
    );
  }

  Widget _detailCard(AppColors colors) {
    final detail = _detail!;
    final ticket = detail.ticket;
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.lg),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            TextButton.icon(
              onPressed: () => setState(() => _detail = null),
              icon: const Icon(Icons.arrow_back, size: 18),
              label: const Text('Danh sách'),
            ),
            Text(ticket.title, style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: AppSpace.sm),
            Text('${ticketLabel(ticket.status)} · ${ticketLabel(ticket.severity)} · ${ticketLabel(ticket.ticketType)}'),
            Text('Hạn phản hồi: ${formatTicketDue(ticket.slaDueAt)}'),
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
                title: Text(message.content),
                subtitle: Text(message.senderType),
              ),
            if (detail.messages.isEmpty) const Text('Chưa có phản hồi.'),
            const SizedBox(height: AppSpace.md),
            _field('Phản hồi của bạn', _replyController, maxLines: 2),
            const SizedBox(height: AppSpace.md),
            Row(
              children: [
                FilledButton.icon(
                  onPressed: _reply,
                  icon: const Icon(Icons.send, size: 18),
                  label: const Text('Gửi'),
                ),
                const SizedBox(width: AppSpace.sm),
                if (_isOwner)
                  OutlinedButton(onPressed: () => _setStatus('RESOLVED'), child: const Text('Đánh dấu xử lý xong')),
                if (_isOwner && ticket.status == 'RESOLVED')
                  OutlinedButton(onPressed: () => _setStatus('CLOSED'), child: const Text('Đóng ticket')),
              ],
            ),
          ],
        ),
      ),
    );
  }

  Widget _field(String label, TextEditingController controller, {int maxLines = 1}) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        FormLabel(label),
        TextField(
          controller: controller,
          maxLines: maxLines,
          decoration: const InputDecoration(border: OutlineInputBorder()),
        ),
      ],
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

/// Nhãn tiếng Việt cho mã trạng thái, mức khẩn cấp và loại yêu cầu hỗ trợ.
String ticketLabel(String code) => switch (code) {
      'OPEN' => 'Đang mở',
      'IN_PROGRESS' => 'Đang xử lý',
      'WAITING' => 'Chờ phản hồi',
      'RESOLVED' => 'Đã xử lý',
      'CLOSED' => 'Đã đóng',
      'LOW' => 'Thấp',
      'NORMAL' => 'Bình thường',
      'HIGH' => 'Cao',
      'URGENT' => 'Khẩn cấp',
      'TECHNICAL' => 'Kỹ thuật',
      'BILLING' => 'Thanh toán',
      'ACCOUNT' => 'Tài khoản',
      'FEATURE' => 'Đề xuất tính năng',
      'OTHER' => 'Khác',
      _ => code,
    };

String formatTicketDue(DateTime? value) {
  final date = value?.toLocal();
  if (date == null) return '—';
  String two(int number) => number.toString().padLeft(2, '0');
  return '${two(date.hour)}:${two(date.minute)} ${two(date.day)}/${two(date.month)}/${date.year}';
}
