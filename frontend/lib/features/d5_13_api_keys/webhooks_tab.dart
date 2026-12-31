import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import 'webhooks_api.dart';
import 'webhooks_models.dart';

class WebhooksTab extends StatefulWidget {
  const WebhooksTab({
    super.key,
    required this.api,
    required this.businessId,
    required this.branchId,
  });

  final WebhooksApi api;
  final String? businessId;
  final String? branchId;

  @override
  State<WebhooksTab> createState() => _WebhooksTabState();
}

class _WebhooksTabState extends State<WebhooksTab> {
  static const _targetTypes = ['SLACK', 'LARK', 'DISCORD', 'CALL_CENTER'];
  static const _eventLabels = {
    'new_review': 'Đánh giá mới (new_review)',
    'one_star_alert': 'Cảnh báo 1 sao (one_star_alert)',
    'voucher_used': 'Voucher đã dùng (voucher_used)',
  };

  bool _loading = false;
  bool _submitting = false;
  String? _error;
  List<WebhookItem> _webhooks = const [];
  List<WebhookDeliveryItem> _deliveries = const [];

  @override
  void initState() {
    super.initState();
    _loadData();
  }

  @override
  void didUpdateWidget(covariant WebhooksTab oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.branchId != widget.branchId || oldWidget.businessId != widget.businessId) {
      _loadData();
    }
  }

  Future<void> _loadData() async {
    final businessId = widget.businessId;
    final branchId = widget.branchId;
    if (businessId == null || branchId == null) return;
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final results = await Future.wait([
        widget.api.listWebhooks(businessId: businessId, branchId: branchId),
        widget.api.listDeliveries(businessId: businessId, branchId: branchId),
      ]);
      if (!mounted) return;
      setState(() {
        _webhooks = results[0] as List<WebhookItem>;
        _deliveries = results[1] as List<WebhookDeliveryItem>;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = 'Không thể tải dữ liệu Webhook: $e');
    } finally {
      if (mounted) {
        setState(() => _loading = false);
      }
    }
  }

  Future<void> _showWebhookForm({WebhookItem? existing}) async {
    final businessId = widget.businessId;
    final branchId = widget.branchId;
    if (businessId == null || branchId == null) return;

    final nameCtrl = TextEditingController(text: existing?.name ?? '');
    final urlCtrl = TextEditingController();
    final headerCtrl = TextEditingController(text: existing?.authHeaderName ?? '');
    final secretCtrl = TextEditingController();

    String targetType = existing?.targetType ?? 'SLACK';
    final selectedEvents = Set<String>.from(
      existing?.events ?? const ['new_review', 'one_star_alert'],
    );
    bool isActive = existing?.isActive ?? true;
    var saving = false;
    String? formError;

    final saved = await showDialog<bool>(
      context: context,
      builder: (context) => StatefulBuilder(
        builder: (context, setDialogState) => AlertDialog(
          title: Text(existing == null ? 'Tạo Webhook mới' : 'Chỉnh sửa Webhook'),
          content: SizedBox(
            width: 460,
            child: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  TextField(
                    controller: nameCtrl,
                    decoration: const InputDecoration(
                      labelText: 'Tên Webhook',
                      hintText: 'Ví dụ: Slack CSKH',
                    ),
                  ),
                  const SizedBox(height: 12),
                  DropdownButtonFormField<String>(
                    initialValue: targetType,
                    decoration: const InputDecoration(labelText: 'Nền tảng'),
                    items: _targetTypes
                        .map((t) => DropdownMenuItem(value: t, child: Text(t)))
                        .toList(),
                    onChanged: (v) {
                      if (v != null) setDialogState(() => targetType = v);
                    },
                  ),
                  const SizedBox(height: 12),
                  TextField(
                    controller: urlCtrl,
                    decoration: InputDecoration(
                      labelText: 'Endpoint URL (https://...)',
                      hintText: existing != null
                          ? 'Nhập URL mới nếu muốn thay đổi'
                          : 'https://hooks.slack.com/services/...',
                    ),
                  ),
                  if (targetType == 'CALL_CENTER') ...[
                    const SizedBox(height: 12),
                    TextField(
                      controller: headerCtrl,
                      decoration: const InputDecoration(
                        labelText: 'Auth Header Name (tùy chọn)',
                        hintText: 'Ví dụ: Authorization hoặc X-API-Key',
                      ),
                    ),
                    const SizedBox(height: 12),
                    TextField(
                      controller: secretCtrl,
                      obscureText: true,
                      decoration: InputDecoration(
                        labelText: existing?.hasAuthSecret == true
                            ? 'Auth Secret (để trống nếu giữ nguyên)'
                            : 'Auth Secret / Token (tùy chọn)',
                      ),
                    ),
                  ],
                  const SizedBox(height: 12),
                  const Text('Sự kiện đăng ký', style: TextStyle(fontWeight: FontWeight.w600)),
                  ..._eventLabels.entries.map(
                    (entry) => CheckboxListTile(
                      dense: true,
                      contentPadding: EdgeInsets.zero,
                      title: Text(entry.value),
                      value: selectedEvents.contains(entry.key),
                      onChanged: (checked) {
                        setDialogState(() {
                          if (checked == true) {
                            selectedEvents.add(entry.key);
                          } else {
                            selectedEvents.remove(entry.key);
                          }
                        });
                      },
                    ),
                  ),
                  SwitchListTile(
                    dense: true,
                    contentPadding: EdgeInsets.zero,
                    title: const Text('Kích hoạt ngay'),
                    value: isActive,
                    onChanged: (v) => setDialogState(() => isActive = v),
                  ),
                  if (formError != null)
                    Text(formError!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
                ],
              ),
            ),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Hủy')),
            FilledButton(
              onPressed: saving
                  ? null
                  : () async {
                      final missing = nameCtrl.text.trim().isEmpty
                          ? 'Vui lòng nhập tên Webhook.'
                          : urlCtrl.text.trim().isEmpty
                          ? 'Vui lòng nhập Endpoint URL.'
                          : selectedEvents.isEmpty
                          ? 'Vui lòng chọn ít nhất một sự kiện.'
                          : null;
                      if (missing != null) {
                        setDialogState(() => formError = missing);
                        return;
                      }
                      setDialogState(() {
                        saving = true;
                        formError = null;
                      });
                      try {
                        if (existing == null) {
                          await widget.api.createWebhook(
                            businessId: businessId,
                            branchId: branchId,
                            name: nameCtrl.text.trim(),
                            targetType: targetType,
                            endpointUrl: urlCtrl.text.trim(),
                            authHeaderName: headerCtrl.text.trim(),
                            authSecret: secretCtrl.text.trim(),
                            events: selectedEvents.toList(),
                            isActive: isActive,
                          );
                        } else {
                          await widget.api.updateWebhook(
                            businessId: businessId,
                            branchId: branchId,
                            webhookId: existing.id,
                            name: nameCtrl.text.trim(),
                            targetType: targetType,
                            endpointUrl: urlCtrl.text.trim(),
                            authHeaderName: headerCtrl.text.trim(),
                            authSecret: secretCtrl.text.trim(),
                            events: selectedEvents.toList(),
                            isActive: isActive,
                          );
                        }
                        if (context.mounted) Navigator.pop(context, true);
                      } catch (e) {
                        // Giữ hộp thoại mở để người dùng sửa, không phải nhập lại từ đầu.
                        if (context.mounted) {
                          setDialogState(() {
                            saving = false;
                            formError = e is ApiException ? e.message : 'Không thể lưu Webhook: $e';
                          });
                        }
                      }
                    },
              child: Text(existing == null ? 'Tạo Webhook' : 'Lưu thay đổi'),
            ),
          ],
        ),
      ),
    );

    if (saved == true && mounted) await _loadData();

    WidgetsBinding.instance.addPostFrameCallback((_) {
      nameCtrl.dispose();
      urlCtrl.dispose();
      headerCtrl.dispose();
      secretCtrl.dispose();
    });
  }

  Future<void> _confirmToggle(WebhookItem item) async {
    final businessId = widget.businessId;
    final branchId = widget.branchId;
    if (businessId == null || branchId == null) return;
    final nextState = !item.isActive;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(nextState ? 'Bật Webhook?' : 'Tắt Webhook?'),
        content: Text('Bạn có chắc muốn ${nextState ? "bật" : "tắt"} webhook "${item.name}"?'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Hủy')),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Xác nhận'),
          ),
        ],
      ),
    );
    if (confirmed != true) return;
    setState(() => _submitting = true);
    try {
      await widget.api.toggleWebhook(
        businessId: businessId,
        branchId: branchId,
        webhookId: item.id,
        isActive: nextState,
      );
      await _loadData();
    } catch (e) {
      if (mounted) setState(() => _error = 'Không thể cập nhật trạng thái: $e');
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  Future<void> _confirmDelete(WebhookItem item) async {
    final businessId = widget.businessId;
    final branchId = widget.branchId;
    if (businessId == null || branchId == null) return;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Xóa Webhook?'),
        content: Text('Bạn có chắc muốn xóa webhook "${item.name}"?'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Hủy')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Xóa')),
        ],
      ),
    );
    if (confirmed != true) return;
    setState(() => _submitting = true);
    try {
      await widget.api.deleteWebhook(
        businessId: businessId,
        branchId: branchId,
        webhookId: item.id,
      );
      await _loadData();
    } catch (e) {
      if (mounted) setState(() => _error = 'Không thể xóa Webhook: $e');
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  Future<void> _testWebhook(WebhookItem item) async {
    final businessId = widget.businessId;
    final branchId = widget.branchId;
    if (businessId == null || branchId == null) return;
    setState(() => _submitting = true);
    try {
      final result = await widget.api.testWebhook(
        businessId: businessId,
        branchId: branchId,
        webhookId: item.id,
      );
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Gửi thử ${result.status} (HTTP ${result.httpStatus ?? "-"})')),
        );
      }
      await _loadData();
    } catch (e) {
      if (mounted) setState(() => _error = 'Gửi thử thất bại: $e');
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return ListView(
      padding: const EdgeInsets.all(24),
      children: [
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            const Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Webhooks gửi sự kiện ra ngoài',
                    style: TextStyle(fontSize: 18, fontWeight: FontWeight.w600),
                  ),
                  SizedBox(height: 4),
                  Text(
                    'Cấu hình Slack, Lark, Discord hoặc Tổng đài để nhận sự kiện đánh giá mới, cảnh báo 1 sao và voucher đã dùng.',
                  ),
                ],
              ),
            ),
            FilledButton.icon(
              onPressed: _submitting ? null : () => _showWebhookForm(),
              icon: const Icon(Icons.add),
              label: const Text('Thêm Webhook'),
            ),
          ],
        ),
        const SizedBox(height: 16),
        if (_error != null)
          Card(
            color: Colors.red.shade50,
            child: Padding(
              padding: const EdgeInsets.all(12),
              child: Text(_error!, style: TextStyle(color: Colors.red.shade900)),
            ),
          ),
        if (_loading)
          const Padding(
            padding: EdgeInsets.all(32),
            child: Center(child: CircularProgressIndicator()),
          )
        else ...[
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: _webhooks.isEmpty
                  ? const Padding(
                      padding: EdgeInsets.symmetric(vertical: 24),
                      child: Center(child: Text('Chưa có Webhook nào.')),
                    )
                  : Column(
                      children: _webhooks
                          .map(
                            (w) => ListTile(
                              title: Text('${w.name} (${w.targetType})'),
                              subtitle: Text(
                                '${w.endpointUrlMasked} · Sự kiện: ${w.events.join(", ")}',
                              ),
                              trailing: Wrap(
                                spacing: 8,
                                crossAxisAlignment: WrapCrossAlignment.center,
                                children: [
                                  Chip(label: Text(w.isActive ? 'Đang bật' : 'Đang tắt')),
                                  IconButton(
                                    tooltip: 'Gửi thử',
                                    onPressed: _submitting ? null : () => _testWebhook(w),
                                    icon: const Icon(Icons.send_outlined),
                                  ),
                                  IconButton(
                                    tooltip: w.isActive ? 'Tắt' : 'Bật',
                                    onPressed: _submitting ? null : () => _confirmToggle(w),
                                    icon: Icon(
                                      w.isActive
                                          ? Icons.pause_circle_outline
                                          : Icons.play_circle_outline,
                                    ),
                                  ),
                                  IconButton(
                                    tooltip: 'Sửa',
                                    onPressed: _submitting
                                        ? null
                                        : () => _showWebhookForm(existing: w),
                                    icon: const Icon(Icons.edit_outlined),
                                  ),
                                  IconButton(
                                    tooltip: 'Xóa',
                                    onPressed: _submitting ? null : () => _confirmDelete(w),
                                    icon: const Icon(Icons.delete_outline),
                                  ),
                                ],
                              ),
                            ),
                          )
                          .toList(),
                    ),
            ),
          ),
          const SizedBox(height: 24),
          const Text(
            'Lịch sử gửi Webhook (Deliveries)',
            style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
          ),
          const SizedBox(height: 8),
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: _deliveries.isEmpty
                  ? const Padding(
                      padding: EdgeInsets.symmetric(vertical: 24),
                      child: Center(child: Text('Chưa có lịch sử gửi Webhook.')),
                    )
                  : Column(
                      children: _deliveries
                          .map(
                            (d) => ListTile(
                              dense: true,
                              title: Text(
                                '${d.eventType} · ${d.status} (HTTP ${d.httpStatus ?? "-"})',
                              ),
                              subtitle: Text(
                                'Lần thử: ${d.attemptCount} · ${d.createdAt.toLocal().toString().substring(0, 16)}'
                                '${d.errorMessage != null ? " · Lỗi: ${d.errorMessage}" : ""}',
                              ),
                            ),
                          )
                          .toList(),
                    ),
            ),
          ),
        ],
      ],
    );
  }
}
