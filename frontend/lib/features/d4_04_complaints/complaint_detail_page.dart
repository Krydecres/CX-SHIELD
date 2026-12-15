import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import '../../core/widgets/voice_audio_player.dart';
import 'complaint_api.dart';
import 'complaint_models.dart';

/// D4-05 · Chi tiết, phân công và cập nhật tiến độ xử lý phản ánh.
class ComplaintDetailPage extends StatefulWidget {
  const ComplaintDetailPage({
    super.key,
    required this.session,
    required this.feedbackId,
    this.api,
  });

  final SessionController session;
  final String feedbackId;
  final ComplaintApi? api;

  @override
  State<ComplaintDetailPage> createState() => _ComplaintDetailPageState();
}

class _ComplaintDetailPageState extends State<ComplaintDetailPage> {
  late final _api = widget.api ?? ComplaintApi(widget.session.api);
  final _formKey = GlobalKey<FormState>();
  final _noteController = TextEditingController();
  final _voucherController = TextEditingController();
  String? _branchId;
  ComplaintItem? _item;
  List<ComplaintStaff> _staff = const [];
  List<ComplaintLog> _logs = const [];
  String _status = 'NEW';
  String _priority = 'NORMAL';
  String? _assignedToUserId;
  bool _loading = true;
  bool _saving = false;
  bool _escalating = false;
  String? _error;
  String? _notice;
  // Audit: phân loại thông báo tường minh thay vì đoán tiền tố "Đã" (lỗi gateway
  // "Đã có lỗi xảy ra..." từng hiển thị thành banner thành công xanh).
  bool _noticeIsSuccess = false;
  bool _logsLoadFailed = false;

  bool get _canEdit => widget.session.membership?.canManageFunnel ?? false;

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _branchId = widget.session.selectedBranch?.id;
    _load();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    _noteController.dispose();
    _voucherController.dispose();
    super.dispose();
  }

  void _onSessionChanged() {
    final branchId = widget.session.selectedBranch?.id;
    if (branchId != _branchId) {
      _branchId = branchId;
      _load();
    }
  }

  Future<void> _load() async {
    final branchId = _branchId;
    setState(() {
      _loading = true;
      _error = null;
    });
    if (branchId == null) {
      setState(() {
        _loading = false;
        _error = 'Chi nhánh chưa được chọn.';
      });
      return;
    }
    try {
      final item = await _api.get(branchId, widget.feedbackId);
      final businessId = widget.session.business?.id;
      // Audit: danh sách nhân viên là dữ liệu bổ trợ — lỗi tải không được chặn nội dung chính.
      List<ComplaintStaff> staff = const [];
      if (businessId != null) {
        try {
          staff = await _api.listStaff(businessId);
        } catch (_) {
          staff = const [];
        }
      }
      // SCRUM-165 (E18.2): nhật ký tiến độ là phần bổ trợ — lỗi tải không được làm hỏng trang,
      // nhưng phải phân biệt với "chưa có hoạt động" (audit).
      List<ComplaintLog> logs = const [];
      var logsFailed = false;
      try {
        logs = await _api.logs(branchId, widget.feedbackId);
      } catch (_) {
        logs = const [];
        logsFailed = true;
      }
      if (!mounted || branchId != _branchId) return;
      final ticket = item.ticket;
      final eligibleStaff = staff
          .where(
            (member) =>
                member.active &&
                (member.role == 'OWNER' || member.branchIds.contains(branchId)),
          )
          .toList();
      setState(() {
        _item = item;
        _staff = eligibleStaff;
        _logs = logs;
        _logsLoadFailed = logsFailed;
        _status = ticket?.status ?? item.status;
        _priority = ticket?.priority ?? 'NORMAL';
        _assignedToUserId =
            eligibleStaff.any(
              (member) => member.userId == ticket?.assignedToUserId,
            )
            ? ticket?.assignedToUserId
            : null;
        _noteController.text = ticket?.resolutionNote ?? '';
        _voucherController.text = ticket?.compensationVoucherId ?? '';
        _loading = false;
      });
    } on ApiException catch (e) {
      // Audit: bỏ qua lỗi của lần tải cũ khi người dùng đã chuyển chi nhánh.
      if (!mounted || branchId != _branchId) return;
      setState(() {
        _error = e.message;
        _loading = false;
      });
    } catch (e) {
      if (!mounted || branchId != _branchId) return;
      setState(() {
        _error = 'Không thể tải chi tiết phản ánh: $e';
        _loading = false;
      });
    }
  }

  Future<void> _save() async {
    // Audit HIGH: loại trừ lẫn nhau với Escalate — PUT dùng snapshot trước khi escalate
    // chạy sau POST sẽ âm thầm hoàn nguyên mức ưu tiên vừa tăng.
    if (_saving || _escalating) return;
    if (!_formKey.currentState!.validate() || _branchId == null) return;
    setState(() {
      _saving = true;
      _notice = null;
      _noticeIsSuccess = false;
    });
    try {
      final updated = await _api.updateTicket(
        _branchId!,
        widget.feedbackId,
        status: _status,
        priority: _priority,
        assignedToUserId: _assignedToUserId,
        resolutionNote: _noteController.text.trim().isEmpty
            ? null
            : _noteController.text.trim(),
        compensationVoucherId: _voucherController.text.trim().isEmpty
            ? null
            : _voucherController.text.trim(),
      );
      if (mounted) {
        setState(() {
          _item = updated;
          _notice = 'Đã cập nhật tiến độ xử lý.';
          _noticeIsSuccess = true;
        });
      }
      await _refreshLogs();
    } on ApiException catch (e) {
      if (mounted) {
        setState(() {
          _notice = e.message;
          _noticeIsSuccess = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _notice = 'Không thể cập nhật phản ánh: $e';
          _noticeIsSuccess = false;
        });
      }
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  Future<void> _refreshLogs() async {
    final branchId = _branchId;
    if (branchId == null) return;
    try {
      final logs = await _api.logs(branchId, widget.feedbackId);
      if (mounted) {
        setState(() {
          _logs = logs;
          _logsLoadFailed = false;
        });
      }
    } catch (_) {
      if (mounted) setState(() => _logsLoadFailed = true);
    }
  }

  /// SCRUM-165 (E18.2): leo thang xử lý — backend tăng ưu tiên, ghi nhật ký và thông báo người phụ trách.
  Future<void> _escalate() async {
    final branchId = _branchId;
    if (branchId == null || _escalating || _saving) return;
    setState(() {
      _escalating = true;
      _notice = null;
      _noticeIsSuccess = false;
    });
    try {
      final updated = await _api.escalate(branchId, widget.feedbackId);
      if (!mounted) return;
      setState(() {
        _item = updated;
        final ticket = updated.ticket;
        if (ticket != null) {
          _status = ticket.status;
          _priority = ticket.priority;
        }
        _notice = 'Đã leo thang xử lý. Mức ưu tiên mới: ${_priorityLabel(_priority)}.';
        _noticeIsSuccess = true;
      });
      await _refreshLogs();
    } on ApiException catch (e) {
      if (mounted) {
        setState(() {
          _notice = e.message;
          _noticeIsSuccess = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _notice = 'Không thể leo thang xử lý: $e';
          _noticeIsSuccess = false;
        });
      }
    } finally {
      if (mounted) setState(() => _escalating = false);
    }
  }

  @override
  Widget build(BuildContext context) => AdminPage(
    title: 'Chi tiết khiếu nại',
    subtitle: 'D4-05 · Phân công, ghi chú xử lý và gắn voucher đền bù.',
    actions: TextButton.icon(
      // Audit: mở trực tiếp bằng deep-link (không có stack) thì về danh sách
      // thay vì maybePop() vô hiệu.
      onPressed: () {
        if (Navigator.of(context).canPop()) {
          Navigator.of(context).pop();
        } else {
          context.go('/complaints');
        }
      },
      icon: const Icon(Icons.arrow_back),
      label: const Text('Quay lại danh sách'),
    ),
    children: [
      if (!_canEdit)
        const NoticeBanner(
          message: 'Bạn chỉ có quyền xem. Chủ cơ sở hoặc Quản lý chi nhánh mới được cập nhật xử lý.',
          type: NoticeType.warning,
        ),
      if (_loading)
        const Padding(
          padding: EdgeInsets.all(40),
          child: Center(child: CircularProgressIndicator()),
        )
      else if (_error != null)
        NoticeBanner(
          message: _error!,
          type: NoticeType.error,
          action: TextButton(onPressed: _load, child: const Text('Tải lại')),
        )
      else if (_item != null) ...[
        _ComplaintSummary(item: _item!),
        const SizedBox(height: 16),
        Form(
          key: _formKey,
          child: Column(
            children: [
              DropdownButtonFormField<String>(
                key: ValueKey('status-$_branchId'),
                initialValue: _status,
                decoration: const InputDecoration(
                  labelText: 'Trạng thái xử lý',
                ),
                items: const [
                  DropdownMenuItem(value: 'NEW', child: Text('Mới')),
                  DropdownMenuItem(
                    value: 'IN_PROGRESS',
                    child: Text('Đang xử lý'),
                  ),
                  DropdownMenuItem(
                    value: 'RESOLVED',
                    child: Text('Đã giải quyết'),
                  ),
                  DropdownMenuItem(
                    value: 'CLOSED_WITH_NOTE',
                    child: Text('Đóng kèm ghi chú'),
                  ),
                ],
                onChanged: _canEdit
                    ? (value) => setState(() => _status = value ?? 'NEW')
                    : null,
              ),
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                key: ValueKey('priority-$_branchId'),
                initialValue: _priority,
                decoration: const InputDecoration(labelText: 'Mức độ ưu tiên'),
                items: const [
                  DropdownMenuItem(value: 'LOW', child: Text('Thấp')),
                  DropdownMenuItem(value: 'NORMAL', child: Text('Bình thường')),
                  DropdownMenuItem(value: 'HIGH', child: Text('Cao')),
                  DropdownMenuItem(value: 'URGENT', child: Text('Khẩn cấp')),
                ],
                onChanged: _canEdit
                    ? (value) => setState(() => _priority = value ?? 'NORMAL')
                    : null,
              ),
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                key: ValueKey('assignee-$_branchId'),
                initialValue: _assignedToUserId ?? '',
                decoration: const InputDecoration(labelText: 'Người phụ trách'),
                items: [
                  const DropdownMenuItem(
                    value: '',
                    child: Text('Chưa phân công'),
                  ),
                  for (final member in _staff)
                    DropdownMenuItem(
                      value: member.userId,
                      child: Text(member.name),
                    ),
                ],
                onChanged: _canEdit
                    ? (value) => setState(
                        () => _assignedToUserId = value == null || value.isEmpty
                            ? null
                            : value,
                      )
                    : null,
              ),
              const SizedBox(height: 12),
              TextFormField(
                controller: _noteController,
                enabled: _canEdit,
                maxLines: 4,
                maxLength: 2000,
                decoration: const InputDecoration(
                  labelText: 'Ghi chú / hướng xử lý',
                  alignLabelWithHint: true,
                ),
              ),
              const SizedBox(height: 12),
              TextFormField(
                controller: _voucherController,
                enabled: _canEdit,
                decoration: const InputDecoration(
                  labelText: 'ID voucher đền bù (nếu có)',
                ),
                validator: (value) {
                  final text = value?.trim() ?? '';
                  if (text.isEmpty) return null;
                  return _isUuid(text)
                      ? null
                      : 'ID voucher phải là UUID hợp lệ.';
                },
              ),
              if (_notice != null) ...[
                const SizedBox(height: 12),
                NoticeBanner(
                  message: _notice!,
                  type: _noticeIsSuccess ? NoticeType.success : NoticeType.error,
                ),
              ],
              const SizedBox(height: 16),
              Align(
                alignment: Alignment.centerRight,
                child: Wrap(
                  spacing: 12,
                  runSpacing: 12,
                  children: [
                    FilledButton.tonalIcon(
                      key: const Key('complaint-escalate-button'),
                      onPressed: !_canEdit || _saving || _escalating ? null : _escalate,
                      icon: _escalating
                          ? const SizedBox.square(
                              dimension: 18,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : const Icon(Icons.trending_up_outlined),
                      label: const Text('Leo thang xử lý (Escalate)'),
                    ),
                    FilledButton.icon(
                      onPressed: !_canEdit || _saving || _escalating ? null : _save,
                      icon: _saving
                          ? const SizedBox.square(
                              dimension: 18,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : const Icon(Icons.save_outlined),
                      label: const Text('Lưu xử lý'),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 16),
        _ComplaintLogsSection(logs: _logs, loadFailed: _logsLoadFailed),
      ],
    ],
  );
}

class _ComplaintSummary extends StatelessWidget {
  const _ComplaintSummary({required this.item});

  final ComplaintItem item;

  @override
  Widget build(BuildContext context) => Card(
    child: Padding(
      padding: const EdgeInsets.all(20),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            '${item.starRating} sao${item.urgentCallback ? ' · Gọi lại khẩn cấp' : ''}',
            style: Theme.of(context).textTheme.titleMedium,
          ),
          const SizedBox(height: 8),
          // SCRUM-165 (E18.2): badge quá SLA khi backend đánh dấu overdue.
          if (item.overdue) ...[
            Row(
              children: [
                Icon(
                  Icons.warning_amber_rounded,
                  size: 18,
                  color: Theme.of(context).colorScheme.error,
                ),
                const SizedBox(width: 6),
                Expanded(
                  child: Text(
                    'Quá SLA${item.slaDueAt == null ? '' : ' · hạn xử lý ${_formatDateTime(item.slaDueAt!)}'}',
                    style: TextStyle(
                      color: Theme.of(context).colorScheme.error,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 8),
          ],
          Text(
            'Thời gian: ${item.submittedAt == null ? 'Không rõ' : item.submittedAt!.toString()}',
          ),
          Text('Vị trí: ${item.tableCode ?? 'Chưa ghi nhận'}'),
          Text('Số điện thoại: ${item.customerPhone ?? 'Chưa cung cấp'}'),
          const SizedBox(height: 12),
          Text('Nội dung', style: Theme.of(context).textTheme.titleSmall),
          Text(
            item.commentText?.isNotEmpty == true
                ? item.commentText!
                : 'Khách chưa nhập nội dung.',
          ),
          if (item.sttStatus?.isNotEmpty == true) ...[
            const SizedBox(height: 10),
            Wrap(
              spacing: 8,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                Text('Trạng thái STT:', style: Theme.of(context).textTheme.bodySmall),
                Chip(label: Text(item.sttStatus!)),
              ],
            ),
          ],
          if (item.voiceRecordUrl?.isNotEmpty == true) ...[
            const SizedBox(height: 12),
            Text('Ghi âm của khách', style: Theme.of(context).textTheme.titleSmall),
            const SizedBox(height: 8),
            VoiceAudioPlayer(
              key: const Key('complaint-voice-player'),
              url: resolveVoiceRecordUrl(item.voiceRecordUrl),
            ),
          ],
          if (item.transcriptText?.isNotEmpty == true) ...[
            const SizedBox(height: 12),
            Text(
              'Bản chuyển giọng nói thành chữ',
              style: Theme.of(context).textTheme.titleSmall,
            ),
            Text(item.transcriptText!),
          ],
        ],
      ),
    ),
  );
}

bool _isUuid(String value) => RegExp(
  r'^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$',
).hasMatch(value);

String _priorityLabel(String priority) => switch (priority) {
  'LOW' => 'Thấp',
  'HIGH' => 'Cao',
  'URGENT' => 'Khẩn cấp',
  _ => 'Bình thường',
};

String _formatDateTime(DateTime value) =>
    '${value.day.toString().padLeft(2, '0')}/${value.month.toString().padLeft(2, '0')}/${value.year} '
    '${value.hour.toString().padLeft(2, '0')}:${value.minute.toString().padLeft(2, '0')}';

/// SCRUM-165 (E18.2): dòng thời gian nhật ký tiến độ xử lý (ticket_logs) trên D4-05.
class _ComplaintLogsSection extends StatelessWidget {
  const _ComplaintLogsSection({required this.logs, required this.loadFailed});

  final List<ComplaintLog> logs;
  final bool loadFailed;

  @override
  Widget build(BuildContext context) => Card(
    child: Padding(
      padding: const EdgeInsets.all(20),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text('Nhật ký tiến độ xử lý', style: Theme.of(context).textTheme.titleSmall),
          const SizedBox(height: 12),
          if (logs.isEmpty)
            Text(
              loadFailed
                  ? 'Không tải được nhật ký tiến độ. Vui lòng tải lại trang.'
                  : 'Chưa có hoạt động xử lý nào được ghi lại.',
            )
          else ...[
            for (final entry in logs)
              Padding(
                padding: const EdgeInsets.only(bottom: 12),
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Padding(
                      padding: EdgeInsets.only(top: 6),
                      child: Icon(Icons.circle, size: 8),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            entry.actorLabel,
                            style: const TextStyle(fontWeight: FontWeight.w600),
                          ),
                          Text(entry.action),
                          Text(
                            entry.createdAt == null ? '' : _formatDateTime(entry.createdAt!),
                            style: Theme.of(context).textTheme.bodySmall,
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
          ],
        ],
      ),
    ),
  );
}
