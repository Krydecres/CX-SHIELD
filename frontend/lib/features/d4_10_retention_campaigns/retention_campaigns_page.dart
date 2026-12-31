import 'dart:typed_data';

import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'excel_downloader.dart';
import 'retention_api.dart';

/// D4-10 · Kịch bản tin nhắn chăm sóc khách hàng cũ tự động & Xuất Excel (SCRUM-304 / E9.3).
class RetentionCampaignsPage extends StatefulWidget {
  const RetentionCampaignsPage({
    super.key,
    required this.session,
    this.api,
    this.onSaveExcel,
  });

  final SessionController session;
  final RetentionApi? api;
  final Future<bool> Function(Uint8List bytes, String filename)? onSaveExcel;

  @override
  State<RetentionCampaignsPage> createState() => _RetentionCampaignsPageState();
}

class _RetentionCampaignsPageState extends State<RetentionCampaignsPage> {
  late final RetentionApi _api = widget.api ?? RetentionApi(widget.session.api);

  bool _loading = true;
  bool _exporting = false;
  String? _error;
  String? _notice;
  RetentionCampaignList? _data;
  ExecuteCampaignResult? _lastPreview;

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
    if (mounted) {
      _load();
    }
  }

  Future<void> _load() async {
    final businessId = _businessId;
    if (businessId == null || businessId.isEmpty) {
      setState(() {
        _loading = false;
        _error = 'Chưa chọn doanh nghiệp để tải kịch bản chăm sóc tự động.';
      });
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final result = await _api.listCampaigns(
        businessId,
        branchId: widget.session.selectedBranch?.id,
      );
      if (!mounted) return;
      setState(() {
        _data = result;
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
        _error = 'Không thể tải danh sách kịch bản chăm sóc tự động: $e';
        _loading = false;
      });
    }
  }

  Future<void> _toggleEnabled(RetentionCampaign item, bool enabled) async {
    final businessId = _businessId;
    if (businessId == null) return;
    setState(() {
      _error = null;
      _notice = null;
    });
    try {
      await _api.updateCampaign(businessId, item.id, {
        'branchId': item.branchId,
        'name': item.name,
        'triggerType': item.triggerType,
        'triggerDays': item.triggerDays,
        'channel': item.channel,
        'messageTemplate': item.messageTemplate,
        'rewardId': item.rewardId,
        'rewardLabel': item.rewardLabel,
        'enabled': enabled,
      });
      await _load();
      if (!mounted) return;
      setState(() {
        _notice = enabled
            ? 'Đã bật kịch bản "${item.name}".'
            : 'Đã tạm tắt kịch bản "${item.name}".';
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    }
  }

  Future<void> _executeCampaign(
    RetentionCampaign item, {
    required bool dryRun,
  }) async {
    final businessId = _businessId;
    if (businessId == null) return;
    setState(() {
      _error = null;
      _notice = null;
    });
    try {
      final res = await _api.executeCampaign(
        businessId,
        item.id,
        dryRun: dryRun,
      );
      if (!dryRun) {
        await _load();
      }
      if (!mounted) return;
      setState(() {
        _lastPreview = res;
        _notice = dryRun
            ? 'Xem trước "${item.name}": tìm thấy ${res.matchedCount} khách hàng đủ điều kiện.'
            : 'Đã đưa ${res.sentCount} tin ${_channelLabel(item.channel)} của kịch bản "${item.name}" vào hàng gửi, '
                  'hệ thống gửi trong khoảng 1 phút.'
                  '${res.skippedCount > 0 ? ' Bỏ qua ${res.skippedCount} khách đã nhận tin gần đây hoặc chưa có phần thưởng để cấp mã.' : ''}';
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    }
  }

  Future<void> _deleteCampaign(RetentionCampaign item) async {
    final businessId = _businessId;
    if (businessId == null) return;
    try {
      await _api.deleteCampaign(businessId, item.id);
      await _load();
      if (!mounted) return;
      setState(() => _notice = 'Đã xóa kịch bản "${item.name}".');
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    }
  }

  Future<void> _exportExcel() async {
    final businessId = _businessId;
    if (businessId == null || _exporting) return;
    setState(() {
      _exporting = true;
      _error = null;
      _notice = null;
    });
    try {
      final bytes = await _api.exportExcel(
        businessId,
        branchId: widget.session.selectedBranch?.id,
      );
      final saver = widget.onSaveExcel ?? saveExcelFile;
      await saver(bytes, 'retention-campaigns.xlsx');
      if (!mounted) return;
      setState(() {
        _exporting = false;
        _notice =
            'Đã xuất file Excel retention-campaigns.xlsx (${bytes.length} bytes).';
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _exporting = false;
        _error = e.message;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _exporting = false;
        _error = 'Xuất Excel thất bại: $e';
      });
    }
  }

  Future<void> _openEditor([RetentionCampaign? existing]) async {
    final businessId = _businessId;
    if (businessId == null) return;
    final payload = await showDialog<Map<String, dynamic>>(
      context: context,
      builder: (context) => _CampaignEditorDialog(
        existing: existing,
        branchId: widget.session.selectedBranch?.id,
      ),
    );
    if (payload == null) return;
    setState(() {
      _error = null;
      _notice = null;
    });
    try {
      if (existing == null) {
        await _api.createCampaign(businessId, payload);
        await _load();
        if (!mounted) return;
        setState(() => _notice = 'Đã tạo kịch bản chăm sóc tự động mới.');
      } else {
        await _api.updateCampaign(businessId, existing.id, payload);
        await _load();
        if (!mounted) return;
        setState(() => _notice = 'Đã cập nhật kịch bản "${payload['name']}".');
      }
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final canManage = _data?.canManage ?? false;
    final items = _data?.items ?? const <RetentionCampaign>[];

    return AdminPage(
      title: 'Kịch bản chăm sóc tự động',
      subtitle:
          'D4-10 · Tự động gửi Zalo OA / SMS dịp sinh nhật, 30 ngày chưa ghé, nhắc voucher sắp hết hạn & xuất Excel.',
      actions: Wrap(
        spacing: 8,
        runSpacing: 8,
        children: [
          OutlinedButton.icon(
            key: const Key('retention_export_excel_btn'),
            onPressed: _loading || _exporting ? null : _exportExcel,
            icon: const Icon(Icons.table_view_outlined, size: 18),
            label: Text(_exporting ? 'Đang xuất...' : 'Xuất Excel (.xlsx)'),
          ),
          if (canManage)
            FilledButton.icon(
              key: const Key('retention_create_btn'),
              onPressed: _loading ? null : () => _openEditor(),
              icon: const Icon(Icons.add, size: 18),
              label: const Text('Thêm kịch bản'),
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
        if (_loading)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 48),
            child: Center(child: CircularProgressIndicator()),
          )
        else ...[
          _SummaryRow(
            totalCampaigns: items.length,
            activeCount: _data?.activeCount ?? 0,
            totalSent: _data?.totalSentCount ?? 0,
          ),
          const SizedBox(height: 16),
          if (!canManage)
            Padding(
              padding: const EdgeInsets.only(bottom: 12),
              child: NoticeBanner(
                message:
                    'Tài khoản hiện tại chỉ có quyền xem, xem trước và xuất Excel. Liên hệ Chủ cơ sở hoặc Quản lý chi nhánh để chỉnh sửa hoặc gửi chiến dịch.',
                type: NoticeType.info,
              ),
            ),
          if (items.isEmpty)
            Container(
              padding: const EdgeInsets.all(24),
              decoration: BoxDecoration(
                color: c.surface,
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: c.border),
              ),
              child: const Text(
                'Chưa có kịch bản chăm sóc khách hàng nào. Nhấn "Thêm kịch bản" để khởi tạo.',
              ),
            )
          else
            ...items.map(
              (item) => Padding(
                padding: const EdgeInsets.only(bottom: 12),
                child: _CampaignCard(
                  item: item,
                  canManage: canManage,
                  onToggle: (v) => _toggleEnabled(item, v),
                  onPreview: () => _executeCampaign(item, dryRun: true),
                  onSendNow: () => _executeCampaign(item, dryRun: false),
                  onEdit: () => _openEditor(item),
                  onDelete: () => _deleteCampaign(item),
                ),
              ),
            ),
          if (_lastPreview != null) ...[
            const SizedBox(height: 8),
            _ExecutionPreviewPanel(result: _lastPreview!),
          ],
        ],
      ],
    );
  }
}

class _SummaryRow extends StatelessWidget {
  const _SummaryRow({
    required this.totalCampaigns,
    required this.activeCount,
    required this.totalSent,
  });

  final int totalCampaigns;
  final int activeCount;
  final int totalSent;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    Widget card(String label, String value, IconData icon) {
      return Expanded(
        child: Container(
          padding: const EdgeInsets.all(14),
          decoration: BoxDecoration(
            color: c.surface,
            borderRadius: BorderRadius.circular(12),
            border: Border.all(color: c.border),
          ),
          child: Row(
            children: [
              Icon(icon, color: c.accent),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(label, style: TextStyle(color: c.textMuted, fontSize: 12)),
                    const SizedBox(height: 2),
                    Text(
                      value,
                      style: TextStyle(
                        color: c.textPrimary,
                        fontSize: 20,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      );
    }

    return Row(
      children: [
        card('Tổng kịch bản', '$totalCampaigns', Icons.auto_mode_outlined),
        const SizedBox(width: 12),
        card('Đang bật', '$activeCount', Icons.check_circle_outline),
        const SizedBox(width: 12),
        card('Tin đã gửi', '$totalSent', Icons.send_outlined),
      ],
    );
  }
}

class _CampaignCard extends StatelessWidget {
  const _CampaignCard({
    required this.item,
    required this.canManage,
    required this.onToggle,
    required this.onPreview,
    required this.onSendNow,
    required this.onEdit,
    required this.onDelete,
  });

  final RetentionCampaign item;
  final bool canManage;
  final ValueChanged<bool> onToggle;
  final VoidCallback onPreview;
  final VoidCallback onSendNow;
  final VoidCallback onEdit;
  final VoidCallback onDelete;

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
          Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      item.name,
                      style: TextStyle(
                        color: c.textPrimary,
                        fontSize: 16,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(height: 6),
                    Wrap(
                      spacing: 8,
                      runSpacing: 6,
                      children: [
                        _TagChip(_triggerLabel(item.triggerType, item.triggerDays)),
                        _TagChip(_channelLabel(item.channel)),
                        if (item.rewardLabel != null &&
                            item.rewardLabel!.isNotEmpty)
                          _TagChip(item.rewardLabel!),
                        _TagChip('Đã gửi: ${item.totalSentCount}'),
                        if (item.pendingCount > 0)
                          _TagChip('Chờ gửi: ${item.pendingCount}'),
                        if (item.failedCount > 0)
                          _TagChip('Gửi lỗi: ${item.failedCount}'),
                      ],
                    ),
                    if (item.failedCount > 0 &&
                        (item.lastError ?? '').isNotEmpty) ...[
                      const SizedBox(height: 6),
                      Text(
                        'Lỗi gần nhất: ${item.lastError}',
                        style: TextStyle(color: c.textMuted, fontSize: 12),
                      ),
                    ],
                  ],
                ),
              ),
              Switch(
                key: Key('retention_toggle_${item.id}'),
                value: item.enabled,
                onChanged: canManage ? onToggle : null,
              ),
            ],
          ),
          const SizedBox(height: 10),
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              color: c.background,
              borderRadius: BorderRadius.circular(8),
              border: Border.all(color: c.border),
            ),
            child: Text(
              item.messageTemplate,
              style: TextStyle(color: c.textPrimary, fontSize: 13),
            ),
          ),
          const SizedBox(height: 12),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              OutlinedButton.icon(
                key: Key('retention_preview_${item.id}'),
                onPressed: onPreview,
                icon: const Icon(Icons.visibility_outlined, size: 16),
                label: const Text('Xem trước đối tượng'),
              ),
              if (canManage) ...[
                FilledButton.icon(
                  key: Key('retention_send_${item.id}'),
                  onPressed: item.enabled ? onSendNow : null,
                  icon: const Icon(Icons.send_outlined, size: 16),
                  label: const Text('Chạy gửi ngay'),
                ),
                OutlinedButton.icon(
                  onPressed: onEdit,
                  icon: const Icon(Icons.edit_outlined, size: 16),
                  label: const Text('Sửa'),
                ),
                TextButton.icon(
                  onPressed: onDelete,
                  icon: const Icon(Icons.delete_outline, size: 16),
                  label: const Text('Xóa'),
                ),
              ],
            ],
          ),
        ],
      ),
    );
  }
}

class _TagChip extends StatelessWidget {
  const _TagChip(this.text);

  final String text;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: c.background,
        borderRadius: BorderRadius.circular(999),
        border: Border.all(color: c.border),
      ),
      child: Text(text, style: TextStyle(color: c.textMuted, fontSize: 12)),
    );
  }
}

class _ExecutionPreviewPanel extends StatelessWidget {
  const _ExecutionPreviewPanel({required this.result});

  final ExecuteCampaignResult result;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    return Container(
      key: const Key('retention_preview_panel'),
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: c.surface,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: c.accent.withValues(alpha: 0.4)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            '${result.dryRun ? "Xem trước đối tượng" : "Kết quả gửi"} · ${result.campaignName}',
            style: TextStyle(
              color: c.textPrimary,
              fontSize: 15,
              fontWeight: FontWeight.w700,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            'Khớp: ${result.matchedCount} khách hàng · Đưa vào hàng gửi: ${result.sentCount} (${_channelLabel(result.channel)})',
            style: TextStyle(color: c.textMuted, fontSize: 13),
          ),
          const SizedBox(height: 10),
          if (result.recipients.isEmpty)
            const Text('Hiện chưa có khách hàng nào khớp điều kiện kịch bản này.')
          else
            ...result.recipients.map(
              (r) => Padding(
                padding: const EdgeInsets.only(bottom: 8),
                child: Container(
                  padding: const EdgeInsets.all(10),
                  decoration: BoxDecoration(
                    color: c.background,
                    borderRadius: BorderRadius.circular(8),
                    border: Border.all(color: c.border),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        '${r.customerName} (${r.customerPhone}) · ${r.matchReason}',
                        style: TextStyle(
                          color: c.textPrimary,
                          fontWeight: FontWeight.w600,
                          fontSize: 13,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        r.renderedMessage,
                        style: TextStyle(color: c.textMuted, fontSize: 12),
                      ),
                    ],
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}

class _CampaignEditorDialog extends StatefulWidget {
  const _CampaignEditorDialog({this.existing, this.branchId});

  final RetentionCampaign? existing;
  final String? branchId;

  @override
  State<_CampaignEditorDialog> createState() => _CampaignEditorDialogState();
}

class _CampaignEditorDialogState extends State<_CampaignEditorDialog> {
  late final TextEditingController _nameCtrl = TextEditingController(
    text: widget.existing?.name ?? '',
  );
  late final TextEditingController _daysCtrl = TextEditingController(
    text: '${widget.existing?.triggerDays ?? 30}',
  );
  late final TextEditingController _rewardCtrl = TextEditingController(
    text: widget.existing?.rewardLabel ?? '',
  );
  late final TextEditingController _templateCtrl = TextEditingController(
    text: widget.existing?.messageTemplate ??
        'Chào {customer_name}, {brand_name} gửi tặng bạn mã {voucher_code} ưu đãi cho lần ghé tiếp theo!',
  );

  late String _triggerType =
      widget.existing?.triggerType ?? 'INACTIVE_30_DAYS';
  late String _channel = widget.existing?.channel ?? 'ZALO_OA';
  late bool _enabled = widget.existing?.enabled ?? true;
  String? _validationError;

  @override
  void dispose() {
    _nameCtrl.dispose();
    _daysCtrl.dispose();
    _rewardCtrl.dispose();
    _templateCtrl.dispose();
    super.dispose();
  }

  void _onTriggerChanged(String next) {
    setState(() {
      _triggerType = next;
      if (widget.existing == null) {
        _daysCtrl.text = switch (next) {
          'BIRTHDAY' => '0',
          'INACTIVE_30_DAYS' => '30',
          _ => '3',
        };
      }
    });
  }

  void _submit() {
    final name = _nameCtrl.text.trim();
    final template = _templateCtrl.text.trim();
    final days = int.tryParse(_daysCtrl.text.trim());
    if (name.isEmpty) {
      setState(() => _validationError = 'Vui lòng nhập tên kịch bản.');
      return;
    }
    if (days == null || days < 0) {
      setState(() => _validationError = 'Số ngày kích hoạt phải là số nguyên không âm.');
      return;
    }
    if (template.length < 10) {
      setState(() => _validationError = 'Nội dung mẫu tin nhắn cần ít nhất 10 ký tự.');
      return;
    }
    Navigator.of(context).pop({
      'branchId': widget.existing?.branchId ?? widget.branchId,
      'name': name,
      'triggerType': _triggerType,
      'triggerDays': days,
      'channel': _channel,
      'messageTemplate': template,
      'rewardLabel': _rewardCtrl.text.trim().isEmpty
          ? null
          : _rewardCtrl.text.trim(),
      'enabled': _enabled,
    });
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text(
        widget.existing == null
            ? 'Thêm kịch bản chăm sóc tự động'
            : 'Chỉnh sửa kịch bản chăm sóc',
      ),
      content: SizedBox(
        width: 520,
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (_validationError != null) ...[
                NoticeBanner(
                  message: _validationError!,
                  type: NoticeType.error,
                ),
                const SizedBox(height: 10),
              ],
              TextField(
                key: const Key('retention_name_field'),
                controller: _nameCtrl,
                decoration: const InputDecoration(labelText: 'Tên kịch bản *'),
              ),
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                key: const Key('retention_trigger_field'),
                initialValue: _triggerType,
                decoration: const InputDecoration(labelText: 'Sự kiện kích hoạt'),
                items: const [
                  DropdownMenuItem(
                    value: 'BIRTHDAY',
                    child: Text('Chúc mừng sinh nhật khách hàng'),
                  ),
                  DropdownMenuItem(
                    value: 'INACTIVE_30_DAYS',
                    child: Text('Gửi voucher quay lại sau N ngày chưa ghé'),
                  ),
                  DropdownMenuItem(
                    value: 'VOUCHER_EXPIRING_3_DAYS',
                    child: Text('Nhắc voucher sắp hết hạn trước N ngày'),
                  ),
                ],
                onChanged: (v) {
                  if (v != null) _onTriggerChanged(v);
                },
              ),
              const SizedBox(height: 12),
              Row(
                children: [
                  Expanded(
                    child: DropdownButtonFormField<String>(
                      key: const Key('retention_channel_field'),
                      initialValue: _channel,
                      decoration: const InputDecoration(labelText: 'Kênh gửi'),
                      items: const [
                        DropdownMenuItem(
                          value: 'ZALO_OA',
                          child: Text('Zalo OA'),
                        ),
                        DropdownMenuItem(value: 'SMS', child: Text('SMS')),
                      ],
                      onChanged: (v) {
                        if (v != null) setState(() => _channel = v);
                      },
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: TextField(
                      key: const Key('retention_days_field'),
                      controller: _daysCtrl,
                      keyboardType: TextInputType.number,
                      decoration: const InputDecoration(
                        labelText: 'Số ngày kích hoạt',
                      ),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              TextField(
                controller: _rewardCtrl,
                decoration: const InputDecoration(
                  labelText: 'Ưu đãi / Voucher đính kèm (tùy chọn)',
                ),
              ),
              const SizedBox(height: 12),
              TextField(
                key: const Key('retention_template_field'),
                controller: _templateCtrl,
                minLines: 3,
                maxLines: 5,
                decoration: const InputDecoration(
                  labelText: 'Nội dung mẫu tin nhắn *',
                  helperText:
                      'Biến hỗ trợ: {customer_name}, {brand_name}, {voucher_code}, {expiry_date}',
                ),
              ),
              const SizedBox(height: 8),
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Kích hoạt kịch bản ngay'),
                value: _enabled,
                onChanged: (v) => setState(() => _enabled = v),
              ),
            ],
          ),
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('Hủy'),
        ),
        FilledButton(
          key: const Key('retention_dialog_save_btn'),
          onPressed: _submit,
          child: const Text('Lưu kịch bản'),
        ),
      ],
    );
  }
}

String _triggerLabel(String triggerType, int days) {
  switch (triggerType) {
    case 'BIRTHDAY':
      return days == 0 ? 'Sinh nhật đúng ngày' : 'Sinh nhật (trước $days ngày)';
    case 'INACTIVE_30_DAYS':
      return 'Chưa ghé $days ngày';
    case 'VOUCHER_EXPIRING_3_DAYS':
      return 'Nhắc voucher trước $days ngày';
    default:
      return triggerType;
  }
}

String _channelLabel(String channel) => channel == 'ZALO_OA' ? 'Zalo OA' : 'SMS';
