import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/models/account_models.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/form_label.dart';
import '../../core/widgets/notice_banner.dart';
import '../d3_03_branches/branch_api.dart';
import 'staff_api.dart';
import 'staff_models.dart';
import 'staff_validators.dart';

/// D3-04 · Quản lý nhân sự & phân quyền (E7.3): xem danh sách nhân sự, ma trận quyền chỉ đọc, thêm & sửa nhân sự.
class StaffPage extends StatefulWidget {
  const StaffPage({super.key, required this.session});

  final SessionController session;

  @override
  State<StaffPage> createState() => _StaffPageState();
}

class _StaffPageState extends State<StaffPage> {
  late final _staffApi = StaffApi(widget.session.api);
  late final _branchApi = BranchApi(widget.session.api);

  String? _loadedBusinessId;
  List<StaffMember> _staff = const [];
  List<RoleDefinition> _roles = const [];
  List<Branch> _branches = const [];
  bool _loading = false;
  String? _loadError;
  ({String text, NoticeType type})? _notice;

  final _searchCtrl = TextEditingController();
  String _roleFilter = 'ALL';
  String _statusFilter = 'ALL';

  bool get _isOwner => widget.session.membership?.isOwner ?? false;

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _onSessionChanged();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    _searchCtrl.dispose();
    super.dispose();
  }

  void _onSessionChanged() {
    final businessId = widget.session.business?.id;
    if (businessId == null) {
      _loadedBusinessId = null;
      if (_loading || _staff.isNotEmpty || _roles.isNotEmpty) {
        setState(() {
          _loading = false;
          _staff = const [];
          _roles = const [];
          _branches = const [];
        });
      }
      return;
    }
    if (businessId != _loadedBusinessId) {
      _loadedBusinessId = businessId;
      _load();
      return;
    }
    if (mounted) setState(() {});
  }

  Future<void> _load() async {
    final businessId = _loadedBusinessId;
    if (businessId == null) return;
    setState(() {
      _loading = true;
      _loadError = null;
    });
    try {
      final results = await Future.wait([
        _staffApi.listStaff(businessId),
        _staffApi.listRoles(businessId),
        _branchApi.list(businessId),
      ]);
      if (!mounted || businessId != _loadedBusinessId) return;
      final branches = results[2] as List<Branch>;
      setState(() {
        _staff = results[0] as List<StaffMember>;
        _roles = results[1] as List<RoleDefinition>;
        _branches = branches;
        _loading = false;
      });
      widget.session.syncBranches(branches);
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _loadError = e.message;
        _loading = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _loadError = 'Không tải được dữ liệu nhân sự & phân quyền, vui lòng thử lại.';
        _loading = false;
      });
    }
  }

  List<StaffMember> get _filteredStaff {
    final query = _searchCtrl.text.trim().toLowerCase();
    return _staff.where((member) {
      if (_roleFilter != 'ALL' && member.role != _roleFilter) return false;
      if (_statusFilter != 'ALL' && member.status != _statusFilter) return false;
      if (query.isEmpty) return true;
      final haystack = [
        member.displayName,
        member.email ?? '',
        member.staffCode ?? '',
      ].join(' ').toLowerCase();
      return haystack.contains(query);
    }).toList();
  }

  Future<void> _openFormDialog({StaffMember? member}) async {
    final businessId = _loadedBusinessId;
    if (businessId == null) return;

    final saved = await showDialog<StaffMember>(
      context: context,
      barrierDismissible: false,
      builder: (context) => _StaffFormDialog(
        api: _staffApi,
        businessId: businessId,
        branches: _branches,
        member: member,
      ),
    );
    if (saved == null || !mounted) return;

    await _load();
    if (!mounted) return;
    setState(() {
      _notice = (
        text: member == null
            ? 'Đã thêm nhân sự "${saved.displayName}".'
            : 'Đã cập nhật phân quyền cho "${saved.displayName}".',
        type: NoticeType.success,
      );
    });
  }

  @override
  Widget build(BuildContext context) {
    final business = widget.session.business;
    final filtered = _filteredStaff;

    return AdminPage(
      title: 'Nhân sự & phân quyền',
      subtitle: business == null
          ? 'Quản lý danh sách nhân sự, chi nhánh phụ trách và ma trận vai trò.'
          : 'Danh sách nhân sự và phân quyền của ${business.displayName ?? business.brandName}.',
      actions: _isOwner && business != null
          ? FilledButton.icon(
              onPressed: _loading ? null : () => _openFormDialog(),
              icon: const Icon(Icons.person_add_alt_1_outlined, size: 18),
              label: const Text('Thêm nhân sự'),
            )
          : null,
      children: [
        if (_notice != null) ...[
          NoticeBanner(message: _notice!.text, type: _notice!.type),
          const SizedBox(height: AppSpace.lg),
        ],
        if (!_isOwner && business != null) ...[
          const NoticeBanner(
            message: 'Bạn đang ở chế độ chỉ xem. Chỉ Chủ cơ sở mới được thêm, chỉnh sửa nhân sự hoặc đổi phân quyền.',
            type: NoticeType.info,
          ),
          const SizedBox(height: AppSpace.lg),
        ],
        if (_loading)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 48),
            child: Center(child: CircularProgressIndicator()),
          )
        else if (_loadError != null)
          _ErrorState(message: _loadError!, onRetry: _load)
        else ...[
          _buildFilterBar(context),
          const SizedBox(height: AppSpace.lg),
          if (_staff.isEmpty)
            _EmptyState(isOwner: _isOwner, onAdd: () => _openFormDialog())
          else if (filtered.isEmpty)
            const _FilteredEmptyState()
          else
            ResponsiveGrid(
              minItemWidth: 320,
              maxColumns: 2,
              children: [
                for (final member in filtered)
                  _StaffCard(
                    member: member,
                    canEdit: _isOwner,
                    onEdit: () => _openFormDialog(member: member),
                  ),
              ],
            ),
          const SizedBox(height: AppSpace.xl),
          _RolePermissionsMatrix(roles: _roles),
        ],
      ],
    );
  }

  Widget _buildFilterBar(BuildContext context) {
    return LayoutBuilder(
      builder: (context, constraints) {
        final compact = constraints.maxWidth < 760;
        final searchField = TextField(
          controller: _searchCtrl,
          onChanged: (_) => setState(() {}),
          decoration: InputDecoration(
            hintText: 'Tìm theo tên, email hoặc mã nhân sự...',
            prefixIcon: const Icon(Icons.search, size: 20),
            suffixIcon: _searchCtrl.text.isEmpty
                ? null
                : IconButton(
                    tooltip: 'Xóa tìm kiếm',
                    onPressed: () {
                      _searchCtrl.clear();
                      setState(() {});
                    },
                    icon: const Icon(Icons.close, size: 18),
                  ),
          ),
        );

        final roleDropdown = DropdownButtonFormField<String>(
          initialValue: _roleFilter,
          isExpanded: true,
          decoration: const InputDecoration(labelText: 'Vai trò'),
          items: [
            const DropdownMenuItem(value: 'ALL', child: Text('Tất cả vai trò', overflow: TextOverflow.ellipsis)),
            for (final role in staffRoleOrder)
              DropdownMenuItem(value: role, child: Text(staffRoleLabel(role), overflow: TextOverflow.ellipsis)),
          ],
          onChanged: (value) {
            if (value == null) return;
            setState(() => _roleFilter = value);
          },
        );

        final statusDropdown = DropdownButtonFormField<String>(
          initialValue: _statusFilter,
          isExpanded: true,
          decoration: const InputDecoration(labelText: 'Trạng thái'),
          items: const [
            DropdownMenuItem(value: 'ALL', child: Text('Tất cả trạng thái', overflow: TextOverflow.ellipsis)),
            DropdownMenuItem(value: 'ACTIVE', child: Text('Đang hoạt động', overflow: TextOverflow.ellipsis)),
            DropdownMenuItem(value: 'INACTIVE', child: Text('Ngưng kích hoạt', overflow: TextOverflow.ellipsis)),
          ],
          onChanged: (value) {
            if (value == null) return;
            setState(() => _statusFilter = value);
          },
        );

        if (compact) {
          return Column(
            children: [
              searchField,
              const SizedBox(height: AppSpace.md),
              roleDropdown,
              const SizedBox(height: AppSpace.md),
              statusDropdown,
            ],
          );
        }

        return Row(
          children: [
            Expanded(flex: 2, child: searchField),
            const SizedBox(width: AppSpace.md),
            Expanded(child: roleDropdown),
            const SizedBox(width: AppSpace.md),
            Expanded(child: statusDropdown),
          ],
        );
      },
    );
  }
}

class _StaffCard extends StatelessWidget {
  const _StaffCard({required this.member, required this.canEdit, required this.onEdit});

  final StaffMember member;
  final bool canEdit;
  final VoidCallback onEdit;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final theme = Theme.of(context);
    final active = member.isActive;

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.lg),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(member.displayName, style: theme.textTheme.titleMedium),
                      if (member.email != null) ...[
                        const SizedBox(height: 2),
                        Text(member.email!, style: theme.textTheme.bodySmall?.copyWith(color: c.textSecondary)),
                      ],
                      if (member.staffCode != null && member.staffCode!.isNotEmpty) ...[
                        const SizedBox(height: 2),
                        Text('Mã NV: ${member.staffCode}', style: theme.textTheme.bodySmall),
                      ],
                    ],
                  ),
                ),
                const SizedBox(width: AppSpace.sm),
                _StatusChip(label: staffStatusLabel(member.status), active: active),
              ],
            ),
            const SizedBox(height: AppSpace.md),
            Wrap(
              spacing: AppSpace.sm,
              runSpacing: AppSpace.sm,
              children: [
                Chip(
                  label: Text(staffRoleLabel(member.role)),
                  visualDensity: VisualDensity.compact,
                ),
                if (member.isOwner)
                  const Chip(
                    label: Text('Toàn bộ chi nhánh'),
                    visualDensity: VisualDensity.compact,
                  )
                else if (member.branchNames.isEmpty)
                  const Chip(
                    label: Text('Chưa gán chi nhánh'),
                    visualDensity: VisualDensity.compact,
                  )
                else
                  for (final branchName in member.branchNames)
                    Chip(
                      label: Text(branchName),
                      visualDensity: VisualDensity.compact,
                    ),
              ],
            ),
            if (canEdit) ...[
              const SizedBox(height: AppSpace.md),
              Align(
                alignment: Alignment.centerRight,
                child: OutlinedButton.icon(
                  onPressed: onEdit,
                  icon: const Icon(Icons.edit_outlined, size: 16),
                  label: const Text('Chỉnh sửa'),
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class _StatusChip extends StatelessWidget {
  const _StatusChip({required this.label, required this.active});

  final String label;
  final bool active;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: active ? c.successSoft : c.background,
        borderRadius: BorderRadius.circular(999),
        border: Border.all(color: active ? c.success : c.border),
      ),
      child: Text(
        label,
        style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: active ? c.success : c.textSecondary,
              fontWeight: FontWeight.w600,
            ),
      ),
    );
  }
}

class _RolePermissionsMatrix extends StatelessWidget {
  const _RolePermissionsMatrix({required this.roles});

  final List<RoleDefinition> roles;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final c = context.colors;

    return Card(
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.lg),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Ma trận vai trò & quyền hạn (Chỉ xem)', style: theme.textTheme.titleMedium),
            const SizedBox(height: AppSpace.xs),
            Text(
              '6 vai trò cố định theo hệ thống. Quyền hạn được gán sẵn theo từng vai trò và không chỉnh sửa trực tiếp tại đây.',
              style: theme.textTheme.bodySmall?.copyWith(color: c.textSecondary),
            ),
            const SizedBox(height: AppSpace.md),
            if (roles.isEmpty)
              Text('Chưa có dữ liệu vai trò.', style: theme.textTheme.bodyMedium?.copyWith(color: c.textSecondary))
            else
              Column(
                children: [
                  for (var i = 0; i < roles.length; i++) ...[
                    if (i > 0) const Divider(height: AppSpace.lg),
                    Row(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        SizedBox(
                          width: 170,
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(staffRoleLabel(roles[i].name), style: theme.textTheme.titleSmall),
                              Text(roles[i].name, style: theme.textTheme.bodySmall?.copyWith(color: c.textSecondary)),
                            ],
                          ),
                        ),
                        const SizedBox(width: AppSpace.md),
                        Expanded(
                          child: Wrap(
                            spacing: AppSpace.sm,
                            runSpacing: AppSpace.sm,
                            children: [
                              for (final perm in roles[i].permissions)
                                Chip(
                                  label: Text(permissionLabel(perm)),
                                  visualDensity: VisualDensity.compact,
                                ),
                            ],
                          ),
                        ),
                      ],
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

class _StaffFormDialog extends StatefulWidget {
  const _StaffFormDialog({
    required this.api,
    required this.businessId,
    required this.branches,
    this.member,
  });

  final StaffApi api;
  final String businessId;
  final List<Branch> branches;
  final StaffMember? member;

  @override
  State<_StaffFormDialog> createState() => _StaffFormDialogState();
}

class _StaffFormDialogState extends State<_StaffFormDialog> {
  final _formKey = GlobalKey<FormState>();
  late final _emailCtrl = TextEditingController(text: widget.member?.email ?? '');
  late final _staffCodeCtrl = TextEditingController(text: widget.member?.staffCode ?? '');

  late String _role = widget.member?.role ?? 'BRANCH_MANAGER';
  late String _status = widget.member?.status ?? 'ACTIVE';
  late final Set<String> _selectedBranchIds = {...?widget.member?.branchIds};

  bool _submitting = false;
  String? _branchError;
  String? _serverError;

  bool get _isEdit => widget.member != null;

  @override
  void dispose() {
    _emailCtrl.dispose();
    _staffCodeCtrl.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final validForm = _formKey.currentState?.validate() ?? false;
    final branchError = validateBranchSelection(
      role: _role,
      status: _status,
      branchIds: _selectedBranchIds.toList(),
    );
    setState(() {
      _branchError = branchError;
      _serverError = null;
    });
    if (!validForm || branchError != null) return;

    setState(() => _submitting = true);
    try {
      final result = _isEdit
          ? await widget.api.updateStaff(
              widget.businessId,
              widget.member!.membershipId,
              role: _role,
              status: _status,
              branchIds: _selectedBranchIds.toList(),
              staffCode: _staffCodeCtrl.text,
            )
          : await widget.api.addStaff(
              widget.businessId,
              email: _emailCtrl.text,
              role: _role,
              branchIds: _selectedBranchIds.toList(),
              staffCode: _staffCodeCtrl.text,
            );
      if (!mounted) return;
      Navigator.of(context).pop(result);
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _serverError = e.message;
        _submitting = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _serverError = 'Không lưu được thông tin nhân sự, vui lòng thử lại.';
        _submitting = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    return AlertDialog(
      title: Text(_isEdit ? 'Chỉnh sửa nhân sự' : 'Thêm nhân sự'),
      content: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 500),
        child: SingleChildScrollView(
          child: Form(
            key: _formKey,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (_serverError != null) ...[
                  NoticeBanner(message: _serverError!, type: NoticeType.error),
                  const SizedBox(height: AppSpace.md),
                ],
                if (_isEdit) ...[
                  Text(widget.member!.displayName, style: Theme.of(context).textTheme.titleMedium),
                  if (widget.member!.email != null)
                    Text(widget.member!.email!, style: Theme.of(context).textTheme.bodySmall?.copyWith(color: c.textSecondary)),
                  const SizedBox(height: AppSpace.md),
                ] else ...[
                  const FormLabel('Email tài khoản đã đăng ký', required: true),
                  TextFormField(
                    controller: _emailCtrl,
                    enabled: !_submitting,
                    keyboardType: TextInputType.emailAddress,
                    decoration: const InputDecoration(hintText: 'nhanvien@example.com'),
                    validator: validateStaffEmail,
                  ),
                  const SizedBox(height: AppSpace.md),
                ],
                const FormLabel('Vai trò', required: true),
                DropdownButtonFormField<String>(
                  initialValue: _role,
                  items: [
                    for (final role in staffRoleOrder) DropdownMenuItem(value: role, child: Text(staffRoleLabel(role))),
                  ],
                  onChanged: _submitting
                      ? null
                      : (value) {
                          if (value == null) return;
                          setState(() {
                            _role = value;
                            _branchError = null;
                          });
                        },
                ),
                const SizedBox(height: AppSpace.md),
                if (_isEdit) ...[
                  const FormLabel('Trạng thái', required: true),
                  DropdownButtonFormField<String>(
                    initialValue: _status,
                    items: const [
                      DropdownMenuItem(value: 'ACTIVE', child: Text('Đang hoạt động')),
                      DropdownMenuItem(value: 'INACTIVE', child: Text('Ngưng kích hoạt')),
                    ],
                    onChanged: _submitting
                        ? null
                        : (value) {
                            if (value == null) return;
                            setState(() {
                              _status = value;
                              _branchError = null;
                            });
                          },
                  ),
                  const SizedBox(height: AppSpace.md),
                ],
                const FormLabel('Mã nhân sự'),
                TextFormField(
                  controller: _staffCodeCtrl,
                  enabled: !_submitting,
                  decoration: const InputDecoration(hintText: 'VD: NV01 (không bắt buộc)'),
                  validator: validateStaffCode,
                ),
                const SizedBox(height: AppSpace.md),
                if (_role == 'OWNER')
                  const NoticeBanner(
                    message: 'Vai trò Chủ cơ sở tự động có quyền truy cập toàn bộ chi nhánh.',
                    type: NoticeType.info,
                  )
                else if (_status != 'ACTIVE')
                  const NoticeBanner(
                    message: 'Khi ngưng kích hoạt, quyền chi nhánh trước đó được giữ nguyên để phục vụ lịch sử.',
                    type: NoticeType.info,
                  )
                else ...[
                  const FormLabel('Chi nhánh phụ trách', required: true),
                  if (widget.branches.isEmpty)
                    Text('Chưa có chi nhánh nào trong cơ sở.', style: TextStyle(color: c.error))
                  else
                    Wrap(
                      spacing: AppSpace.sm,
                      runSpacing: AppSpace.sm,
                      children: [
                        for (final branch in widget.branches)
                          FilterChip(
                            label: Text(branch.name),
                            selected: _selectedBranchIds.contains(branch.id),
                            onSelected: _submitting
                                ? null
                                : (selected) {
                                    setState(() {
                                      if (selected) {
                                        _selectedBranchIds.add(branch.id);
                                      } else {
                                        _selectedBranchIds.remove(branch.id);
                                      }
                                      _branchError = null;
                                    });
                                  },
                          ),
                      ],
                    ),
                  if (_branchError != null) ...[
                    const SizedBox(height: AppSpace.xs),
                    Text(_branchError!, style: Theme.of(context).textTheme.bodySmall?.copyWith(color: c.error)),
                  ],
                ],
              ],
            ),
          ),
        ),
      ),
      actions: [
        TextButton(
          onPressed: _submitting ? null : () => Navigator.of(context).pop(),
          child: const Text('Hủy'),
        ),
        FilledButton(
          onPressed: _submitting ? null : _submit,
          child: _submitting
              ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2))
              : Text(_isEdit ? 'Lưu thay đổi' : 'Thêm nhân sự'),
        ),
      ],
    );
  }
}

class _ErrorState extends StatelessWidget {
  const _ErrorState({required this.message, required this.onRetry});

  final String message;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        NoticeBanner(message: message, type: NoticeType.error),
        const SizedBox(height: AppSpace.md),
        OutlinedButton.icon(
          onPressed: onRetry,
          icon: const Icon(Icons.refresh, size: 18),
          label: const Text('Thử lại'),
        ),
      ],
    );
  }
}

class _EmptyState extends StatelessWidget {
  const _EmptyState({required this.isOwner, required this.onAdd});

  final bool isOwner;
  final VoidCallback onAdd;

  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.xl),
        child: Column(
          children: [
            const Icon(Icons.groups_outlined, size: 40),
            const SizedBox(height: AppSpace.md),
            Text('Chưa có nhân sự nào', style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: AppSpace.xs),
            Text(
              isOwner
                  ? 'Thêm nhân sự bằng email đã đăng ký và gán vai trò, chi nhánh phụ trách.'
                  : 'Cơ sở hiện chưa có dữ liệu nhân sự.',
              textAlign: TextAlign.center,
            ),
            if (isOwner) ...[
              const SizedBox(height: AppSpace.lg),
              FilledButton.icon(
                onPressed: onAdd,
                icon: const Icon(Icons.person_add_alt_1_outlined, size: 18),
                label: const Text('Thêm nhân sự đầu tiên'),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class _FilteredEmptyState extends StatelessWidget {
  const _FilteredEmptyState();

  @override
  Widget build(BuildContext context) {
    return const Card(
      child: Padding(
        padding: EdgeInsets.all(AppSpace.xl),
        child: Center(child: Text('Không tìm thấy nhân sự phù hợp với bộ lọc hiện tại.')),
      ),
    );
  }
}
