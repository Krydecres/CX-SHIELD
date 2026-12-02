import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../core/session/session_controller.dart';
import '../d3_00_admin_shell/admin_shell.dart';
import 'api_keys_api.dart';
import 'api_keys_models.dart';
import 'webhooks_api.dart';
import 'webhooks_tab.dart';

class ApiKeysPage extends StatefulWidget {
  const ApiKeysPage({super.key, required this.session, this.api, this.webhooksApi});

  final SessionController session;
  final ApiKeysApi? api;
  final WebhooksApi? webhooksApi;

  @override
  State<ApiKeysPage> createState() => _ApiKeysPageState();
}

class _ApiKeysPageState extends State<ApiKeysPage> {
  late final ApiKeysApi _api = widget.api ?? ApiKeysApi(widget.session.api);
  late final WebhooksApi _webhooksApi =
      widget.webhooksApi ?? WebhooksApi(widget.session.api);

  String? _selectedBranchId;
  bool _loading = false;
  bool _submitting = false;
  String? _error;
  List<ApiKeyItem> _keys = const [];
  List<ApiRequestLogItem> _logs = const [];

  @override
  void initState() {
    super.initState();
    _selectedBranchId = widget.session.selectedBranch?.id ??
        (widget.session.branches.isNotEmpty ? widget.session.branches.first.id : null);
    _loadData();
  }

  Future<void> _loadData() async {
    final businessId = widget.session.business?.id;
    final branchId = _selectedBranchId;
    if (businessId == null || branchId == null) {
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final results = await Future.wait([
        _api.listKeys(businessId: businessId, branchId: branchId),
        _api.listLogs(businessId: businessId, branchId: branchId),
      ]);
      if (!mounted) return;
      setState(() {
        _keys = results[0] as List<ApiKeyItem>;
        _logs = results[1] as List<ApiRequestLogItem>;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() => _error = 'Không thể tải dữ liệu API Key: $e');
    } finally {
      if (mounted) {
        setState(() => _loading = false);
      }
    }
  }

  Future<void> _showCreateDialog() async {
    final controller = TextEditingController();
    final name = await showDialog<String>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Tạo API Key mới'),
        content: TextField(
          controller: controller,
          autofocus: true,
          decoration: const InputDecoration(
            labelText: 'Tên API Key',
            hintText: 'Ví dụ: Đồng bộ CRM, Data Warehouse',
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context), child: const Text('Hủy')),
          FilledButton(
            onPressed: () {
              final value = controller.text.trim();
              if (value.isNotEmpty) {
                Navigator.pop(context, value);
              }
            },
            child: const Text('Tạo key'),
          ),
        ],
      ),
    );
    WidgetsBinding.instance.addPostFrameCallback((_) => controller.dispose());
    if (name == null || name.isEmpty) return;
    await _createKey(name);
  }

  Future<void> _createKey(String name) async {
    final businessId = widget.session.business?.id;
    final branchId = _selectedBranchId;
    if (businessId == null || branchId == null) return;

    setState(() => _submitting = true);
    try {
      final created = await _api.createKey(
        businessId: businessId,
        branchId: branchId,
        name: name,
      );
      if (!mounted) return;
      await _showPlainKeyOnceDialog(created);
      await _loadData();
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Tạo API Key thất bại: $e')),
      );
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  Future<void> _revokeKey(ApiKeyItem item) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Xác nhận thu hồi API Key'),
        content: Text('API Key "${item.name}" sẽ ngừng hoạt động ngay lập tức. Bạn có chắc chắn?'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Hủy')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Xác nhận thu hồi')),
        ],
      ),
    );
    if (confirmed != true) return;

    final businessId = widget.session.business?.id;
    final branchId = _selectedBranchId;
    if (businessId == null || branchId == null) return;

    setState(() => _submitting = true);
    try {
      await _api.revokeKey(businessId: businessId, branchId: branchId, keyId: item.id);
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Đã thu hồi API Key "${item.name}".')),
      );
      await _loadData();
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Thu hồi thất bại: $e')),
      );
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  Future<void> _regenerateKey(ApiKeyItem item) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Xác nhận tạo lại API Key'),
        content: Text('Key cũ "${item.name}" sẽ bị thu hồi và thay bằng key mới. Bạn có chắc chắn?'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Hủy')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Xác nhận tạo lại')),
        ],
      ),
    );
    if (confirmed != true) return;

    final businessId = widget.session.business?.id;
    final branchId = _selectedBranchId;
    if (businessId == null || branchId == null) return;

    setState(() => _submitting = true);
    try {
      final created = await _api.regenerateKey(
        businessId: businessId,
        branchId: branchId,
        keyId: item.id,
      );
      if (!mounted) return;
      await _showPlainKeyOnceDialog(created);
      await _loadData();
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Tạo lại API Key thất bại: $e')),
      );
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  Future<void> _showPlainKeyOnceDialog(CreatedApiKey created) async {
    await showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (context) => AlertDialog(
        title: const Text('API Key đã được tạo'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              'Hãy sao chép và lưu trữ key này ngay bây giờ. Vì lý do bảo mật, bạn sẽ không thể xem lại key đầy đủ sau khi đóng hộp thoại.',
            ),
            const SizedBox(height: 12),
            SelectableText(
              created.plainKey,
              style: const TextStyle(fontFamily: 'monospace', fontWeight: FontWeight.bold),
            ),
          ],
        ),
        actions: [
          TextButton.icon(
            onPressed: () {
              Clipboard.setData(ClipboardData(text: created.plainKey));
              ScaffoldMessenger.of(context).showSnackBar(
                const SnackBar(content: Text('Đã sao chép API Key.')),
              );
            },
            icon: const Icon(Icons.copy),
            label: const Text('Sao chép'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Đã lưu'),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final branches = widget.session.branches;
    return AdminShell(
      session: widget.session,
      location: '/api-keys',
      child: DefaultTabController(
        length: 2,
        child: Column(
          children: [
            const TabBar(
              tabs: [
                Tab(text: 'API Keys'),
                Tab(text: 'Webhooks'),
              ],
            ),
            Expanded(
              child: TabBarView(
                children: [
                  SingleChildScrollView(
                    padding: const EdgeInsets.all(24),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                const Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text('Quản lý API Key', style: TextStyle(fontSize: 22, fontWeight: FontWeight.bold)),
                      SizedBox(height: 4),
                      Text('Tạo và quản lý API Key theo từng chi nhánh để đồng bộ dữ liệu đánh giá và khách hàng.'),
                    ],
                  ),
                ),
                const SizedBox(width: 16),
                FilledButton.icon(
                  onPressed: (_loading || _submitting || _selectedBranchId == null) ? null : _showCreateDialog,
                  icon: const Icon(Icons.add),
                  label: const Text('Tạo API Key'),
                ),
              ],
            ),
            const SizedBox(height: 16),
            if (branches.isNotEmpty)
              Row(
                children: [
                  const Text('Chi nhánh: ', style: TextStyle(fontWeight: FontWeight.w600)),
                  const SizedBox(width: 12),
                  DropdownButton<String>(
                    value: _selectedBranchId,
                    items: branches
                        .map((b) => DropdownMenuItem(value: b.id, child: Text(b.name)))
                        .toList(),
                    onChanged: (value) {
                      if (value != null && value != _selectedBranchId) {
                        setState(() => _selectedBranchId = value);
                        _loadData();
                      }
                    },
                  ),
                ],
              ),
            const SizedBox(height: 16),
            if (_loading)
              const Center(child: Padding(padding: EdgeInsets.all(32), child: CircularProgressIndicator()))
            else if (_error != null)
              Card(
                child: Padding(
                  padding: const EdgeInsets.all(16),
                  child: Row(
                    children: [
                      const Icon(Icons.error_outline, color: Colors.red),
                      const SizedBox(width: 12),
                      Expanded(child: Text(_error!)),
                      TextButton(onPressed: _loadData, child: const Text('Thử lại')),
                    ],
                  ),
                ),
              )
            else ...[
              const Text('Danh sách API Key', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600)),
              const SizedBox(height: 8),
              if (_keys.isEmpty)
                const Card(
                  child: Padding(
                    padding: EdgeInsets.all(16),
                    child: Text('Chưa có API Key nào cho chi nhánh này.'),
                  ),
                )
              else
                ..._keys.map(
                  (k) => Card(
                    child: ListTile(
                      title: Text('${k.name} (${k.keyPrefix}...)'),
                      subtitle: Text(
                        'Trạng thái: ${k.status} • Tạo: ${k.createdAt.toLocal().toString().substring(0, 16)}'
                        '${k.lastUsedAt != null ? ' • Dùng gần nhất: ${k.lastUsedAt!.toLocal().toString().substring(0, 16)}' : ''}',
                      ),
                      trailing: Wrap(
                        spacing: 8,
                        children: [
                          if (k.isActive)
                            OutlinedButton(
                              onPressed: _submitting ? null : () => _revokeKey(k),
                              child: const Text('Thu hồi'),
                            ),
                          TextButton(
                            onPressed: _submitting ? null : () => _regenerateKey(k),
                            child: const Text('Tạo lại'),
                          ),
                        ],
                      ),
                    ),
                  ),
                ),
              const SizedBox(height: 24),
              const Text('Lịch sử Request Logs', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w600)),
              const SizedBox(height: 8),
              if (_logs.isEmpty)
                const Card(
                  child: Padding(
                    padding: EdgeInsets.all(16),
                    child: Text('Chưa có request log nào.'),
                  ),
                )
              else
                ..._logs.map(
                  (log) => Card(
                    child: ListTile(
                      leading: Icon(
                        log.isSuccess ? Icons.check_circle_outline : Icons.error_outline,
                        color: log.isSuccess ? Colors.green : Colors.red,
                      ),
                      title: Text('${log.httpMethod} ${log.endpoint} (${log.httpStatus})'),
                      subtitle: Text(
                        '${log.createdAt.toLocal().toString().substring(0, 19)}'
                        '${log.ipAddress != null ? ' • IP: ${log.ipAddress}' : ''}'
                        '${log.errorMessage != null ? ' • ${log.errorMessage}' : ''}',
                      ),
                    ),
                  ),
                ),
            ],
          ],
        ),
      ),
                  WebhooksTab(
                    api: _webhooksApi,
                    businessId: widget.session.business?.id,
                    branchId: _selectedBranchId,
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
