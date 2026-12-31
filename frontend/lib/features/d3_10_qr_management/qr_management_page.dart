import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../core/session/session_controller.dart';
import 'qr_management_api.dart';
import 'qr_management_models.dart';

class D310QrManagementPage extends StatefulWidget {
  const D310QrManagementPage({
    super.key,
    required this.session,
    this.api,
    this.staffOptions = const [],
    this.shiftOptions = const [],
  });

  final SessionController session;
  final QrManagementApi? api;
  final List<QrStaffOption> staffOptions;
  final List<QrShiftOption> shiftOptions;

  @override
  State<D310QrManagementPage> createState() => _D310QrManagementPageState();
}

class _D310QrManagementPageState extends State<D310QrManagementPage> {
  late final QrManagementApi _api = widget.api ?? QrManagementApi(widget.session.api);

  bool _loading = true;
  String? _error;
  List<QrManagementItem> _items = [];

  String _selectedBranchId = '';
  String _selectedType = 'ALL';
  String _selectedStatus = 'ALL';
  final _searchController = TextEditingController();

  static const _qrTypes = <String, String>{
    'ALL': 'Tất cả loại',
    'TABLE': 'Bàn',
    'AREA': 'Khu vực',
    'STAFF': 'Nhân viên',
    'SHIFT': 'Ca trực',
    'DEPARTMENT': 'Bộ phận',
  };

  @override
  void initState() {
    super.initState();
    final defaultBranch = widget.session.selectedBranch ??
        (widget.session.branches.isNotEmpty ? widget.session.branches.first : null);
    _selectedBranchId = defaultBranch?.id ?? 'b0eebc99-9c0b-4ef8-bb6d-6bb9bd380a22';
    _loadData();
  }

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  Future<void> _loadData() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final list = await _api.getQrCodes(
        branchId: _selectedBranchId,
        type: _selectedType,
        status: _selectedStatus,
        keyword: _searchController.text,
      );
      if (!mounted) return;
      setState(() {
        _items = list;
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

  void _showSnack(String message, {bool isError = false}) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(message),
        backgroundColor: isError ? Colors.red : Colors.green,
      ),
    );
  }

  Future<void> _openCreateOrEditDialog({QrManagementItem? existing}) async {
    final isEdit = existing != null;
    String type = existing?.type ?? 'TABLE';
    final nameController = TextEditingController(text: existing?.name ?? '');
    final codeController = TextEditingController(text: existing?.code ?? '');
    String? selectedMembershipId = existing?.membershipId ??
        (widget.staffOptions.isNotEmpty ? widget.staffOptions.first.membershipId : null);
    String? selectedShiftId = existing?.shiftId ??
        (widget.shiftOptions.isNotEmpty ? widget.shiftOptions.first.shiftId : null);
    String? formError;
    bool submitting = false;

    await showDialog<void>(
      context: context,
      builder: (ctx) {
        return StatefulBuilder(
          builder: (ctx, setDialogState) {
            return AlertDialog(
              title: Text(isEdit ? 'Chỉnh sửa mã QR' : 'Tạo mã QR mới'),
              content: SizedBox(
                width: 440,
                child: SingleChildScrollView(
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      DropdownButtonFormField<String>(isExpanded: true,
                        value: type,
                        decoration: const InputDecoration(labelText: 'Loại đối tượng'),
                        items: const [
                          DropdownMenuItem(value: 'TABLE', child: Text('Theo bàn (TABLE)')),
                          DropdownMenuItem(value: 'AREA', child: Text('Theo khu vực (AREA)')),
                          DropdownMenuItem(value: 'STAFF', child: Text('Theo nhân viên (STAFF)')),
                          DropdownMenuItem(value: 'SHIFT', child: Text('Theo ca trực (SHIFT)')),
                          DropdownMenuItem(value: 'DEPARTMENT', child: Text('Theo bộ phận (DEPARTMENT)')),
                        ],
                        onChanged: isEdit
                            ? null
                            : (val) {
                                if (val != null) {
                                  setDialogState(() {
                                    type = val;
                                    formError = null;
                                  });
                                }
                              },
                      ),
                      const SizedBox(height: 12),
                      if (type == 'STAFF')
                        widget.staffOptions.isNotEmpty
                            ? DropdownButtonFormField<String>(isExpanded: true,
                                value: selectedMembershipId,
                                decoration: const InputDecoration(labelText: 'Nhân viên'),
                                items: widget.staffOptions
                                    .map((s) => DropdownMenuItem(
                                          value: s.membershipId,
                                          child: Text(s.displayName),
                                        ))
                                    .toList(),
                                onChanged: (val) => setDialogState(() => selectedMembershipId = val),
                              )
                            : TextField(
                                decoration: const InputDecoration(
                                  labelText: 'Membership ID nhân viên',
                                  hintText: 'Nhập UUID nhân viên',
                                ),
                                onChanged: (val) => selectedMembershipId = val.trim(),
                              )
                      else if (type == 'SHIFT')
                        widget.shiftOptions.isNotEmpty
                            ? DropdownButtonFormField<String>(isExpanded: true,
                                value: selectedShiftId,
                                decoration: const InputDecoration(labelText: 'Ca trực'),
                                items: widget.shiftOptions
                                    .map((s) => DropdownMenuItem(
                                          value: s.shiftId,
                                          child: Text(s.name),
                                        ))
                                    .toList(),
                                onChanged: (val) => setDialogState(() => selectedShiftId = val),
                              )
                            : TextField(
                                decoration: const InputDecoration(
                                  labelText: 'Shift ID ca trực',
                                  hintText: 'Nhập UUID ca trực',
                                ),
                                onChanged: (val) => selectedShiftId = val.trim(),
                              ),
                      const SizedBox(height: 12),
                      TextField(
                        controller: nameController,
                        decoration: InputDecoration(
                          labelText: type == 'TABLE'
                              ? 'Tên bàn (VD: Bàn 01)'
                              : type == 'AREA'
                                  ? 'Tên khu vực (VD: Khu VIP)'
                                  : type == 'DEPARTMENT'
                                      ? 'Tên bộ phận (VD: Bếp, Bar, Phục vụ)'
                                      : 'Tên hiển thị',
                        ),
                      ),
                      if (!isEdit) ...[
                        const SizedBox(height: 12),
                        TextField(
                          controller: codeController,
                          decoration: const InputDecoration(
                            labelText: 'Mã QR (tùy chọn, để trống để tự sinh)',
                          ),
                        ),
                      ],
                      if (formError != null) ...[
                        const SizedBox(height: 12),
                        Text(formError!, style: const TextStyle(color: Colors.red, fontSize: 13)),
                      ],
                    ],
                  ),
                ),
              ),
              actions: [
                TextButton(
                  onPressed: submitting ? null : () => Navigator.of(ctx).pop(),
                  child: const Text('Hủy'),
                ),
                FilledButton(
                  onPressed: submitting
                      ? null
                      : () async {
                          final name = nameController.text.trim();
                          if ((type == 'TABLE' || type == 'AREA' || type == 'DEPARTMENT') && name.isEmpty) {
                            setDialogState(() => formError = 'Vui lòng nhập tên đối tượng');
                            return;
                          }
                          if (type == 'STAFF' && (selectedMembershipId == null || selectedMembershipId!.isEmpty)) {
                            setDialogState(() => formError = 'Vui lòng chọn nhân viên');
                            return;
                          }
                          if (type == 'SHIFT' && (selectedShiftId == null || selectedShiftId!.isEmpty)) {
                            setDialogState(() => formError = 'Vui lòng chọn ca trực');
                            return;
                          }

                          setDialogState(() {
                            submitting = true;
                            formError = null;
                          });
                          try {
                            if (isEdit) {
                              await _api.updateQrCode(
                                id: existing.id,
                                branchId: existing.branchId,
                                type: type,
                                name: name.isEmpty ? existing.name : name,
                                membershipId: type == 'STAFF' ? selectedMembershipId : null,
                                shiftId: type == 'SHIFT' ? selectedShiftId : null,
                              );
                            } else {
                              await _api.createQrCode(
                                branchId: _selectedBranchId,
                                type: type,
                                name: name.isEmpty ? type : name,
                                code: codeController.text,
                                membershipId: type == 'STAFF' ? selectedMembershipId : null,
                                shiftId: type == 'SHIFT' ? selectedShiftId : null,
                              );
                            }
                            if (ctx.mounted) Navigator.of(ctx).pop();
                            _showSnack(isEdit ? 'Cập nhật mã QR thành công' : 'Tạo mã QR thành công');
                            await _loadData();
                          } catch (e) {
                            setDialogState(() {
                              submitting = false;
                              formError = e.toString();
                            });
                          }
                        },
                  child: Text(submitting ? 'Đang lưu...' : (isEdit ? 'Lưu' : 'Tạo QR')),
                ),
              ],
            );
          },
        );
      },
    );
  }

  Future<void> _confirmAndRun({
    required String title,
    required String message,
    required Future<void> Function() action,
    required String successMessage,
  }) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(title),
        content: Text(message),
        actions: [
          TextButton(onPressed: () => Navigator.of(ctx).pop(false), child: const Text('Hủy')),
          FilledButton(onPressed: () => Navigator.of(ctx).pop(true), child: const Text('Xác nhận')),
        ],
      ),
    );
    if (confirmed != true) return;
    try {
      await action();
      _showSnack(successMessage);
      await _loadData();
    } catch (e) {
      _showSnack(e.toString(), isError: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    final branches = widget.session.branches;
    return Scaffold(
      backgroundColor: Colors.grey.shade50,
      body: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Row(
              children: [
                const Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Quản lý mã QR (D3-10)',
                        style: TextStyle(fontSize: 22, fontWeight: FontWeight.w700, color: Colors.black87),
                      ),
                      SizedBox(height: 4),
                      Text(
                        'Quản lý mã QR theo bàn, khu vực, nhân viên, ca trực và bộ phận',
                        style: TextStyle(color: Colors.black54),
                      ),
                    ],
                  ),
                ),
                FilledButton.icon(
                  onPressed: () => _openCreateOrEditDialog(),
                  icon: const Icon(Icons.add),
                  label: const Text('Tạo mã QR'),
                ),
              ],
            ),
            const SizedBox(height: 16),
            Wrap(
              spacing: 12,
              runSpacing: 12,
              children: [
                if (branches.isNotEmpty)
                  SizedBox(
                    width: 220,
                    child: DropdownButtonFormField<String>(isExpanded: true,
                      value: branches.any((b) => b.id == _selectedBranchId) ? _selectedBranchId : branches.first.id,
                      decoration: const InputDecoration(labelText: 'Chi nhánh', isDense: true),
                      items: branches
                          .map((b) => DropdownMenuItem(value: b.id, child: Text(b.name)))
                          .toList(),
                      onChanged: (val) {
                        if (val != null) {
                          setState(() => _selectedBranchId = val);
                          _loadData();
                        }
                      },
                    ),
                  ),
                SizedBox(
                  width: 180,
                  child: DropdownButtonFormField<String>(isExpanded: true,
                    value: _selectedType,
                    decoration: const InputDecoration(labelText: 'Loại QR', isDense: true),
                    items: _qrTypes.entries
                        .map((e) => DropdownMenuItem(value: e.key, child: Text(e.value)))
                        .toList(),
                    onChanged: (val) {
                      if (val != null) {
                        setState(() => _selectedType = val);
                        _loadData();
                      }
                    },
                  ),
                ),
                SizedBox(
                  width: 160,
                  child: DropdownButtonFormField<String>(isExpanded: true,
                    value: _selectedStatus,
                    decoration: const InputDecoration(labelText: 'Trạng thái', isDense: true),
                    items: const [
                      DropdownMenuItem(value: 'ALL', child: Text('Tất cả')),
                      DropdownMenuItem(value: 'ACTIVE', child: Text('Đang hoạt động')),
                      DropdownMenuItem(value: 'INACTIVE', child: Text('Ngừng hoạt động')),
                    ],
                    onChanged: (val) {
                      if (val != null) {
                        setState(() => _selectedStatus = val);
                        _loadData();
                      }
                    },
                  ),
                ),
                SizedBox(
                  width: 240,
                  child: TextField(
                    controller: _searchController,
                    decoration: InputDecoration(
                      labelText: 'Tìm theo tên hoặc mã QR',
                      isDense: true,
                      suffixIcon: IconButton(
                        icon: const Icon(Icons.search),
                        onPressed: _loadData,
                      ),
                    ),
                    onSubmitted: (_) => _loadData(),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 16),
            Expanded(
              child: _loading
                  ? const Center(child: CircularProgressIndicator())
                  : _error != null
                      ? Center(
                          child: Column(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Text(_error!, style: const TextStyle(color: Colors.red)),
                              const SizedBox(height: 12),
                              OutlinedButton(onPressed: _loadData, child: const Text('Thử lại')),
                            ],
                          ),
                        )
                      : _items.isEmpty
                          ? const Center(child: Text('Chưa có mã QR nào phù hợp bộ lọc'))
                          : ListView.separated(
                              itemCount: _items.length,
                              separatorBuilder: (_, __) => const SizedBox(height: 8),
                              itemBuilder: (context, index) {
                                final item = _items[index];
                                // Điện thoại: 5 nút không đủ chỗ cạnh tên mã nên đặt xuống dưới.
                                final narrow = MediaQuery.sizeOf(context).width < 600;
                                final actions = Wrap(
                                  spacing: 4,
                                  children: [
                                    IconButton(
                                      tooltip: 'Thiết kế / In ấn (D3-09)',
                                      icon: const Icon(Icons.print_outlined),
                                      onPressed: () => context.go('/print-materials'),
                                    ),
                                    IconButton(
                                      tooltip: 'Chỉnh sửa',
                                      icon: const Icon(Icons.edit_outlined),
                                      onPressed: () => _openCreateOrEditDialog(existing: item),
                                    ),
                                    IconButton(
                                      tooltip: item.isActive ? 'Tắt QR' : 'Bật QR',
                                      icon: Icon(item.isActive ? Icons.pause_circle_outline : Icons.play_circle_outline),
                                      onPressed: () => _confirmAndRun(
                                        title: item.isActive ? 'Tắt mã QR' : 'Bật mã QR',
                                        message: 'Xác nhận đổi trạng thái mã QR ${item.code}?',
                                        action: () => _api.updateStatus(
                                          id: item.id,
                                          status: item.isActive ? 'INACTIVE' : 'ACTIVE',
                                        ),
                                        successMessage: 'Đã cập nhật trạng thái mã QR',
                                      ),
                                    ),
                                    IconButton(
                                      tooltip: 'Tái tạo mã QR (Regenerate)',
                                      icon: const Icon(Icons.refresh),
                                      onPressed: () => _confirmAndRun(
                                        title: 'Tái tạo mã QR',
                                        message: 'Mã QR cũ (${item.code}) sẽ ngừng hoạt động và tạo mã mới. Tiếp tục?',
                                        action: () => _api.regenerateQrCode(item.id),
                                        successMessage: 'Đã tái tạo mã QR mới',
                                      ),
                                    ),
                                    IconButton(
                                      tooltip: 'Vô hiệu hóa (Soft delete)',
                                      icon: const Icon(Icons.delete_outline, color: Colors.red),
                                      onPressed: () => _confirmAndRun(
                                        title: 'Vô hiệu hóa mã QR',
                                        message: 'Mã QR ${item.code} sẽ bị vô hiệu hóa. Tiếp tục?',
                                        action: () => _api.deleteQrCode(item.id),
                                        successMessage: 'Đã vô hiệu hóa mã QR',
                                      ),
                                    ),
                                  ],
                                );
                                final tile = ListTile(
                                  leading: CircleAvatar(
                                    backgroundColor: item.isActive
                                        ? Colors.indigo.withValues(alpha: 0.12)
                                        : Colors.grey.withValues(alpha: 0.15),
                                    child: Icon(
                                      Icons.qr_code_2,
                                      color: item.isActive ? Colors.indigo : Colors.grey,
                                    ),
                                  ),
                                  title: Text('${item.name} (${item.code})'),
                                  subtitle: Text(
                                    'Loại: ${_qrTypes[item.type] ?? item.type} • Trạng thái: ${item.status == 'ACTIVE' ? 'Đang bật' : 'Đã tắt'}',
                                  ),
                                  trailing: narrow ? null : actions,
                                );
                                return Card(
                                  child: narrow
                                      ? Column(
                                          crossAxisAlignment: CrossAxisAlignment.end,
                                          children: [tile, actions],
                                        )
                                      : tile,
                                );
                              },
                            ),
            ),
          ],
        ),
      ),
    );
  }
}
