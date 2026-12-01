import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/models/account_models.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/form_label.dart';
import '../../core/widgets/notice_banner.dart';
import 'branch_api.dart';
import 'branch_validators.dart';

/// D3-03 · Quản lý chi nhánh thuộc cơ sở (E7.2): xem danh sách, thêm mới và chỉnh sửa.
class BranchesPage extends StatefulWidget {
  const BranchesPage({super.key, required this.session});

  final SessionController session;

  @override
  State<BranchesPage> createState() => _BranchesPageState();
}

class _BranchesPageState extends State<BranchesPage> {
  late final _api = BranchApi(widget.session.api);

  String? _loadedBusinessId;
  List<Branch> _branches = const [];
  bool _loading = false;
  String? _loadError;
  ({String text, NoticeType type})? _notice;

  bool get _isOwner => widget.session.membership?.isOwner ?? false;
  bool get _canEdit => widget.session.membership?.canEditBranch ?? false;

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _onSessionChanged();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    super.dispose();
  }

  void _onSessionChanged() {
    final businessId = widget.session.business?.id;
    if (businessId == null) {
      _loadedBusinessId = null;
      if (_loading || _branches.isNotEmpty) {
        setState(() {
          _loading = false;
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
      final list = await _api.list(businessId);
      if (!mounted || businessId != _loadedBusinessId) return;
      setState(() {
        _branches = list;
        _loading = false;
      });
      widget.session.syncBranches(list);
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _loadError = e.message;
        _loading = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _loadError = 'Không tải được danh sách chi nhánh, vui lòng thử lại.';
        _loading = false;
      });
    }
  }

  Future<void> _openFormDialog({Branch? branch}) async {
    final businessId = _loadedBusinessId;
    if (businessId == null) return;

    final saved = await showDialog<Branch>(
      context: context,
      barrierDismissible: false,
      builder: (context) => _BranchFormDialog(
        api: _api,
        businessId: businessId,
        branch: branch,
        suggestedCode: branch == null ? suggestNextBranchCode(_branches) : branch.code,
      ),
    );
    if (saved == null || !mounted) return;

    final updatedList = branch == null
        ? [..._branches, saved]
        : _branches.map((item) => item.id == saved.id ? saved : item).toList();
    setState(() {
      _branches = updatedList;
      _notice = (
        text: branch == null
            ? 'Đã thêm chi nhánh "${saved.name}" (${saved.code}).'
            : 'Đã cập nhật thông tin chi nhánh "${saved.name}".',
        type: NoticeType.success,
      );
    });
    widget.session.syncBranches(updatedList);
  }

  @override
  Widget build(BuildContext context) {
    final business = widget.session.business;
    final selectedId = widget.session.selectedBranch?.id;
    final activeCount = _branches.where((b) => (b.status ?? 'ACTIVE').toUpperCase() == 'ACTIVE').length;

    return AdminPage(
      title: 'Quản lý chi nhánh',
      subtitle: business == null
          ? 'Quản lý các chi nhánh trực thuộc cơ sở kinh doanh.'
          : 'Danh sách chi nhánh thuộc ${business.brandName}. Thêm mới hoặc cập nhật thông tin chi nhánh.',
      actions: Wrap(
        spacing: AppSpace.sm,
        runSpacing: AppSpace.sm,
        children: [
          OutlinedButton.icon(
            onPressed: _loading || business == null ? null : _load,
            icon: const Icon(Icons.refresh, size: 18),
            label: const Text('Làm mới'),
          ),
          if (_isOwner && business != null)
            FilledButton.icon(
              onPressed: _loading ? null : () => _openFormDialog(),
              icon: const Icon(Icons.add, size: 18),
              label: const Text('Thêm chi nhánh'),
            ),
        ],
      ),
      children: [
        if (business == null)
          const NoticeBanner(message: 'Chưa có thông tin cơ sở để quản lý chi nhánh.', type: NoticeType.warning)
        else if (_loading)
          const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()))
        else if (_loadError != null)
          NoticeBanner(
            message: _loadError!,
            type: NoticeType.error,
            action: TextButton(onPressed: _load, child: const Text('Tải lại chi nhánh')),
          )
        else ...[
          if (!_isOwner && _canEdit) ...[
            const NoticeBanner(
              message: 'Bạn có quyền xem và chỉnh sửa chi nhánh được phân quyền. Chỉ Chủ cơ sở được thêm chi nhánh mới.',
            ),
            const SizedBox(height: AppSpace.lg),
          ] else if (!_canEdit) ...[
            const NoticeBanner(
              message: 'Bạn chỉ có quyền xem. Chủ cơ sở hoặc Quản lý chi nhánh mới được chỉnh sửa thông tin chi nhánh.',
              type: NoticeType.warning,
            ),
            const SizedBox(height: AppSpace.lg),
          ],
          if (_notice != null) ...[
            NoticeBanner(
              message: _notice!.text,
              type: _notice!.type,
              action: IconButton(
                tooltip: 'Đóng thông báo',
                icon: const Icon(Icons.close, size: 18),
                onPressed: () => setState(() => _notice = null),
              ),
            ),
            const SizedBox(height: AppSpace.lg),
          ],
          if (_branches.isEmpty)
            _EmptyBranchesCard(canCreate: _isOwner, onAdd: () => _openFormDialog())
          else ...[
            _SummaryBar(totalCount: _branches.length, activeCount: activeCount),
            const SizedBox(height: AppSpace.lg),
            ResponsiveGrid(
              minItemWidth: 320,
              maxColumns: 3,
              children: [
                for (final branch in _branches)
                  _BranchCard(
                    branch: branch,
                    isSelected: branch.id == selectedId,
                    canEdit: _canEdit,
                    onSelect: () => widget.session.selectBranch(branch),
                    onEdit: () => _openFormDialog(branch: branch),
                  ),
              ],
            ),
          ],
        ],
      ],
    );
  }
}

class _SummaryBar extends StatelessWidget {
  const _SummaryBar({required this.totalCount, required this.activeCount});

  final int totalCount;
  final int activeCount;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: AppSpace.lg, vertical: AppSpace.md),
      decoration: BoxDecoration(
        color: context.colors.secondarySoft,
        borderRadius: BorderRadius.circular(10),
        border: Border.all(color: context.colors.secondaryBorder),
      ),
      child: Wrap(
        spacing: AppSpace.xl,
        runSpacing: AppSpace.sm,
        crossAxisAlignment: WrapCrossAlignment.center,
        children: [
          Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(Icons.store_outlined, size: 18, color: context.colors.secondary),
              const SizedBox(width: AppSpace.sm),
              Flexible(
                child: Text(
                  'Tổng số chi nhánh: $totalCount',
                  style: TextStyle(fontWeight: FontWeight.w600, color: context.colors.secondary),
                ),
              ),
            ],
          ),
          Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(Icons.check_circle_outline, size: 18, color: context.colors.success),
              const SizedBox(width: AppSpace.sm),
              Flexible(
                child: Text(
                  'Đang hoạt động: $activeCount',
                  style: TextStyle(fontWeight: FontWeight.w600, color: context.colors.textPrimary),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _EmptyBranchesCard extends StatelessWidget {
  const _EmptyBranchesCard({required this.canCreate, required this.onAdd});

  final bool canCreate;
  final VoidCallback onAdd;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.xxl),
        child: Column(
          children: [
            Icon(Icons.store_mall_directory_outlined, size: 44, color: context.colors.textMuted),
            const SizedBox(height: AppSpace.md),
            Text('Chưa có chi nhánh nào', style: theme.textTheme.titleMedium),
            const SizedBox(height: AppSpace.xs),
            Text(
              canCreate
                  ? 'Hãy thêm chi nhánh đầu tiên để cấu hình mã QR, kênh cảnh báo và theo dõi số liệu.'
                  : 'Cơ sở hiện chưa có chi nhánh nào được phân quyền cho tài khoản của bạn.',
              textAlign: TextAlign.center,
              style: theme.textTheme.bodySmall,
            ),
            if (canCreate) ...[
              const SizedBox(height: AppSpace.lg),
              FilledButton.icon(
                onPressed: onAdd,
                icon: const Icon(Icons.add, size: 18),
                label: const Text('Thêm chi nhánh'),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

class _BranchCard extends StatelessWidget {
  const _BranchCard({
    required this.branch,
    required this.isSelected,
    required this.canEdit,
    required this.onSelect,
    required this.onEdit,
  });

  final Branch branch;
  final bool isSelected;
  final bool canEdit;
  final VoidCallback onSelect;
  final VoidCallback onEdit;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return HoverCard(
      child: Card(
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(12),
          side: BorderSide(color: isSelected ? context.colors.accent : context.colors.border, width: isSelected ? 1.5 : 1),
        ),
        child: Padding(
          padding: const EdgeInsets.all(AppSpace.xl),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Expanded(
                    child: Wrap(
                      spacing: AppSpace.xs,
                      runSpacing: AppSpace.xs,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        Container(
                          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                          decoration: BoxDecoration(
                            color: context.colors.secondarySoft,
                            borderRadius: BorderRadius.circular(6),
                            border: Border.all(color: context.colors.secondaryBorder),
                          ),
                          child: Text(
                            branch.code,
                            style: TextStyle(
                              color: context.colors.secondary,
                              fontWeight: FontWeight.w700,
                              fontSize: 12.5,
                            ),
                          ),
                        ),
                        if (isSelected)
                          Container(
                            padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
                            decoration: BoxDecoration(
                              color: context.colors.accentSoft,
                              borderRadius: BorderRadius.circular(6),
                            ),
                            child: Text(
                              'Đang chọn',
                              style: TextStyle(
                                color: context.colors.accent,
                                fontWeight: FontWeight.w600,
                                fontSize: 12,
                              ),
                            ),
                          ),
                      ],
                    ),
                  ),
                  const SizedBox(width: AppSpace.sm),
                  _BranchStatusChip(status: branch.status),
                ],
              ),
              const SizedBox(height: AppSpace.md),
              Text(branch.name, style: theme.textTheme.titleMedium),
              const SizedBox(height: AppSpace.md),
              _DetailRow(
                icon: Icons.location_on_outlined,
                value: branch.address,
                placeholder: 'Chưa cập nhật địa chỉ',
              ),
              const SizedBox(height: AppSpace.sm),
              _DetailRow(
                icon: Icons.phone_outlined,
                value: branch.hotline,
                placeholder: 'Chưa cập nhật hotline',
              ),
              const Spacer(),
              const Divider(height: AppSpace.xl),
              Wrap(
                spacing: AppSpace.sm,
                runSpacing: AppSpace.sm,
                alignment: WrapAlignment.spaceBetween,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  TextButton.icon(
                    onPressed: isSelected ? null : onSelect,
                    icon: Icon(isSelected ? Icons.check_circle_outline : Icons.swap_horiz, size: 18),
                    label: Text(isSelected ? 'Đang làm việc' : 'Chọn làm việc'),
                  ),
                  if (canEdit)
                    OutlinedButton.icon(
                      onPressed: onEdit,
                      icon: const Icon(Icons.edit_outlined, size: 17),
                      label: const Text('Chỉnh sửa'),
                    ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _DetailRow extends StatelessWidget {
  const _DetailRow({required this.icon, required this.value, required this.placeholder});

  final IconData icon;
  final String? value;
  final String placeholder;

  @override
  Widget build(BuildContext context) {
    final hasValue = value != null && value!.trim().isNotEmpty;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Padding(
          padding: const EdgeInsets.only(top: 2),
          child: Icon(icon, size: 16, color: context.colors.textMuted),
        ),
        const SizedBox(width: AppSpace.sm),
        Expanded(
          child: Text(
            hasValue ? value!.trim() : placeholder,
            style: TextStyle(
              fontSize: 13.5,
              color: hasValue ? context.colors.textPrimary : context.colors.textMuted,
            ),
          ),
        ),
      ],
    );
  }
}

class _BranchStatusChip extends StatelessWidget {
  const _BranchStatusChip({required this.status});

  final String? status;

  @override
  Widget build(BuildContext context) {
    final normalized = (status ?? 'ACTIVE').toUpperCase();
    final (color, background) = switch (normalized) {
      'ACTIVE' => (context.colors.success, context.colors.successSoft),
      'INACTIVE' => (context.colors.warning, context.colors.warningSoft),
      'CLOSED' => (context.colors.error, context.colors.errorSoft),
      _ => (context.colors.secondary, context.colors.secondarySoft),
    };
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(999),
        border: Border.all(color: color.withValues(alpha: 0.4)),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Container(width: 8, height: 8, decoration: BoxDecoration(color: color, shape: BoxShape.circle)),
          const SizedBox(width: 6),
          Text(
            branchStatusLabel(normalized),
            style: TextStyle(color: color, fontWeight: FontWeight.w600, fontSize: 12.5),
          ),
        ],
      ),
    );
  }
}

class _BranchFormDialog extends StatefulWidget {
  const _BranchFormDialog({
    required this.api,
    required this.businessId,
    required this.branch,
    required this.suggestedCode,
  });

  final BranchApi api;
  final String businessId;
  final Branch? branch;
  final String suggestedCode;

  @override
  State<_BranchFormDialog> createState() => _BranchFormDialogState();
}

class _BranchFormDialogState extends State<_BranchFormDialog> {
  final _formKey = GlobalKey<FormState>();
  late final _code = TextEditingController(text: widget.suggestedCode);
  late final _name = TextEditingController(text: widget.branch?.name ?? '');
  late final _address = TextEditingController(text: widget.branch?.address ?? '');
  late final _hotline = TextEditingController(text: widget.branch?.hotline ?? '');
  late String _status = _initialStatus(widget.branch?.status);

  bool _saving = false;
  String? _error;
  Map<String, String> _serverErrors = const {};

  bool get _isEditing => widget.branch != null;

  static String _initialStatus(String? raw) {
    final normalized = raw?.toUpperCase();
    if (normalized != null && branchStatuses.contains(normalized)) return normalized;
    return 'ACTIVE';
  }

  @override
  void dispose() {
    _code.dispose();
    _name.dispose();
    _address.dispose();
    _hotline.dispose();
    super.dispose();
  }

  String? _withServerError(String field, String? localError) => localError ?? _serverErrors[field];

  void _clearFieldError(String field) {
    if (_serverErrors.containsKey(field)) {
      setState(() {
        _serverErrors = Map.of(_serverErrors)..remove(field);
      });
    }
  }

  Future<void> _submit() async {
    setState(() {
      _serverErrors = const {};
      _error = null;
    });
    if (!_formKey.currentState!.validate()) return;
    setState(() => _saving = true);

    try {
      final saved = _isEditing
          ? await widget.api.update(
              widget.businessId,
              widget.branch!.id,
              code: _code.text,
              name: _name.text,
              address: _address.text,
              hotline: _hotline.text,
              status: _status,
            )
          : await widget.api.create(
              widget.businessId,
              code: _code.text,
              name: _name.text,
              address: _address.text,
              hotline: _hotline.text,
              status: _status,
            );
      if (mounted) Navigator.of(context).pop(saved);
    } on ApiException catch (e) {
      if (!mounted) return;
      final errors = Map<String, String>.from(e.fieldErrors);
      if (e.code == 'DUPLICATE_BRANCH_CODE' && !errors.containsKey('code')) {
        errors['code'] = e.message;
      }
      setState(() {
        _error = e.message;
        _serverErrors = errors;
        _saving = false;
      });
      _formKey.currentState?.validate();
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _error = 'Không lưu được thông tin chi nhánh, vui lòng thử lại.';
        _saving = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text(_isEditing ? 'Chỉnh sửa chi nhánh' : 'Thêm chi nhánh mới'),
      content: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 480),
        child: SingleChildScrollView(
          child: Form(
            key: _formKey,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (_error != null) ...[
                  NoticeBanner(message: _error!, type: NoticeType.error),
                  const SizedBox(height: AppSpace.md),
                ],
                const FormLabel('Mã chi nhánh', required: true),
                TextFormField(
                  controller: _code,
                  enabled: !_saving,
                  textInputAction: TextInputAction.next,
                  textCapitalization: TextCapitalization.characters,
                  decoration: const InputDecoration(
                    hintText: 'Ví dụ: CN02 hoặc CN-Q3',
                    helperText: 'Gồm 2–32 ký tự chữ không dấu, số, dấu - hoặc _.',
                  ),
                  onChanged: (_) => _clearFieldError('code'),
                  validator: (v) => _withServerError('code', validateBranchCode(v)),
                ),
                const SizedBox(height: AppSpace.md),
                const FormLabel('Tên chi nhánh', required: true),
                TextFormField(
                  controller: _name,
                  enabled: !_saving,
                  textInputAction: TextInputAction.next,
                  decoration: const InputDecoration(hintText: 'Ví dụ: Chi nhánh Quận 3 - Võ Văn Tần'),
                  onChanged: (_) => _clearFieldError('name'),
                  validator: (v) => _withServerError('name', validateRequiredBranchName(v)),
                ),
                const SizedBox(height: AppSpace.md),
                const FormLabel('Địa chỉ'),
                TextFormField(
                  controller: _address,
                  enabled: !_saving,
                  textInputAction: TextInputAction.next,
                  maxLines: 2,
                  minLines: 1,
                  decoration: const InputDecoration(hintText: 'Số nhà, tên đường, quận/huyện, thành phố'),
                  onChanged: (_) => _clearFieldError('address'),
                  validator: (v) => _withServerError('address', validateBranchAddress(v)),
                ),
                const SizedBox(height: AppSpace.md),
                const FormLabel('Số hotline'),
                TextFormField(
                  controller: _hotline,
                  enabled: !_saving,
                  keyboardType: TextInputType.phone,
                  textInputAction: TextInputAction.next,
                  decoration: const InputDecoration(hintText: 'Ví dụ: 0901234567 hoặc 02838221122'),
                  onChanged: (_) => _clearFieldError('hotline'),
                  validator: (v) => _withServerError('hotline', validateBranchHotline(v)),
                ),
                const SizedBox(height: AppSpace.md),
                const FormLabel('Trạng thái'),
                DropdownButtonFormField<String>(
                  initialValue: _status,
                  isExpanded: true,
                  items: [
                    for (final s in branchStatuses)
                      DropdownMenuItem(value: s, child: Text(branchStatusLabel(s))),
                  ],
                  onChanged: _saving
                      ? null
                      : (value) {
                          if (value != null) {
                            _clearFieldError('status');
                            setState(() => _status = value);
                          }
                        },
                  validator: (v) => _withServerError('status', null),
                ),
              ],
            ),
          ),
        ),
      ),
      actions: [
        TextButton(
          onPressed: _saving ? null : () => Navigator.of(context).pop(),
          child: const Text('Hủy'),
        ),
        FilledButton(
          onPressed: _saving ? null : _submit,
          child: _saving
              ? SizedBox.square(
                  dimension: 18,
                  child: CircularProgressIndicator(strokeWidth: 2, color: context.colors.onAccent),
                )
              : Text(_isEditing ? 'Lưu thay đổi' : 'Tạo chi nhánh'),
        ),
      ],
    );
  }
}
