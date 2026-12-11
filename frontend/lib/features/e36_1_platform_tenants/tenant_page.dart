import 'dart:async';

import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'tenant_api.dart';

/// D6-10 / E36.1 — console quản trị cơ sở thuê bao: gói đang dùng, ngày hết hạn,
/// hạn mức chi nhánh/mã QR và trạng thái dùng thử; gia hạn, tạm khoá, mở lại.
class PlatformTenantPage extends StatefulWidget {
  const PlatformTenantPage({super.key, required this.session, this.api});

  final SessionController session;
  final TenantApi? api;

  @override
  State<PlatformTenantPage> createState() => _PlatformTenantPageState();
}

class _PlatformTenantPageState extends State<PlatformTenantPage> {
  late final _api = widget.api ?? TenantApi(widget.session.api);
  final _searchController = TextEditingController();
  Timer? _debounce;

  List<PlatformTenant> _tenants = const [];
  TenantStats _stats = const TenantStats();
  bool _loading = true;
  String? _error;
  String _state = 'ALL';

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _debounce?.cancel();
    _searchController.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final results = await Future.wait([
        _api.list(state: _state, search: _searchController.text),
        _api.stats(),
      ]);
      if (!mounted) return;
      setState(() {
        _tenants = results[0] as List<PlatformTenant>;
        _stats = results[1] as TenantStats;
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
        _error = 'Không tải được danh sách cơ sở: $e';
        _loading = false;
      });
    }
  }

  void _onSearchChanged(String value) {
    _debounce?.cancel();
    _debounce = Timer(const Duration(milliseconds: 350), _load);
  }

  Future<void> _extend(PlatformTenant tenant) async {
    final result = await showDialog<({int days, String? note})>(
      context: context,
      builder: (_) => _ExtendDialog(tenant: tenant),
    );
    if (result == null) return;
    await _run(
      () => _api.extend(tenant.businessId, days: result.days, note: result.note),
      'Đã gia hạn ${tenant.name} thêm ${result.days} ngày.',
    );
  }

  Future<void> _suspend(PlatformTenant tenant) async {
    final reason = await showDialog<String>(
      context: context,
      builder: (_) => const _ReasonDialog(
        title: 'Tạm khoá cơ sở',
        message: 'Cơ sở sẽ không truy cập được hệ thống cho tới khi được mở lại. Lý do được ghi vào nhật ký thao tác.',
        hint: 'Ví dụ: quá hạn thanh toán 15 ngày',
        confirmLabel: 'Tạm khoá',
        destructive: true,
      ),
    );
    if (reason == null) return;
    await _run(
      () => _api.suspend(tenant.businessId, reason: reason.isEmpty ? null : reason),
      'Đã tạm khoá ${tenant.name}.',
    );
  }

  Future<void> _reactivate(PlatformTenant tenant) async {
    final reason = await showDialog<String>(
      context: context,
      builder: (_) => _ReasonDialog(
        title: 'Mở lại cơ sở',
        message: 'Mở lại quyền truy cập cho ${tenant.name}.',
        hint: 'Ví dụ: đã thanh toán đủ',
        confirmLabel: 'Mở lại',
      ),
    );
    if (reason == null) return;
    await _run(
      () => _api.reactivate(tenant.businessId, reason: reason.isEmpty ? null : reason),
      'Đã mở lại ${tenant.name}.',
    );
  }

  Future<void> _run(Future<PlatformTenant> Function() action, String successMessage) async {
    try {
      await action();
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(successMessage)));
      await _load();
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    }
  }

  @override
  Widget build(BuildContext context) {
    return AdminPage(
      title: 'Cơ sở thuê bao',
      subtitle: 'D6-10 · Gói, hạn mức, dùng thử và trạng thái hoạt động của mọi cơ sở.',
      actions: OutlinedButton.icon(
        onPressed: _loading ? null : _load,
        icon: const Icon(Icons.refresh, size: 18),
        label: const Text('Làm mới'),
      ),
      children: [
        _buildStats(context),
        const SizedBox(height: AppSpace.lg),
        _buildFilters(context),
        const SizedBox(height: AppSpace.lg),
        if (_error != null) ...[
          NoticeBanner(
            message: _error!,
            type: NoticeType.error,
            action: TextButton(onPressed: _load, child: const Text('Thử lại')),
          ),
          const SizedBox(height: AppSpace.lg),
        ],
        _buildBody(context),
      ],
    );
  }

  Widget _buildStats(BuildContext context) {
    return Wrap(
      spacing: AppSpace.sm,
      runSpacing: AppSpace.sm,
      children: [
        _StatPill(label: 'Tổng cơ sở', value: _stats.total),
        _StatPill(label: 'Đang hoạt động', value: _stats['ACTIVE'], tone: _PillTone.success),
        _StatPill(label: 'Sắp hết hạn', value: _stats['EXPIRING_SOON'], tone: _PillTone.warning),
        _StatPill(label: 'Quá hạn', value: _stats['EXPIRED'], tone: _PillTone.danger),
        _StatPill(label: 'Tạm khoá', value: _stats['SUSPENDED'], tone: _PillTone.danger),
        _StatPill(label: 'Dùng thử', value: _stats['TRIAL'], tone: _PillTone.info),
      ],
    );
  }

  Widget _buildFilters(BuildContext context) {
    final search = TextField(
      controller: _searchController,
      onChanged: _onSearchChanged,
      decoration: const InputDecoration(
        labelText: 'Tìm cơ sở',
        hintText: 'Tên cơ sở, ngành hoặc số điện thoại',
        prefixIcon: Icon(Icons.search),
        isDense: true,
      ),
    );
    final state = DropdownButtonFormField<String>(
      initialValue: _state,
      isExpanded: true,
      decoration: const InputDecoration(labelText: 'Trạng thái', isDense: true),
      items: [
        for (final option in _stateOptions) DropdownMenuItem(value: option.$1, child: Text(option.$2)),
      ],
      onChanged: (value) {
        if (value == null) return;
        setState(() => _state = value);
        _load();
      },
    );
    return LayoutBuilder(
      builder: (context, constraints) {
        if (constraints.maxWidth < compactWidth) {
          return Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [search, const SizedBox(height: AppSpace.md), state],
          );
        }
        return Row(
          children: [
            Expanded(flex: 2, child: search),
            const SizedBox(width: AppSpace.md),
            SizedBox(width: 220, child: state),
          ],
        );
      },
    );
  }

  Widget _buildBody(BuildContext context) {
    if (_loading && _tenants.isEmpty) {
      return const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()));
    }
    if (_tenants.isEmpty) {
      return const NoticeBanner(message: 'Không có cơ sở nào khớp bộ lọc.');
    }
    return LayoutBuilder(
      builder: (context, constraints) {
        if (constraints.maxWidth < compactWidth) {
          return Column(
            children: [for (final tenant in _tenants) _TenantCard(tenant: tenant, onAction: _onAction)],
          );
        }
        return SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          child: DataTable(
            columnSpacing: AppSpace.xl,
            columns: const [
              DataColumn(label: Text('Cơ sở')),
              DataColumn(label: Text('Gói')),
              DataColumn(label: Text('Hết hạn')),
              DataColumn(label: Text('Chi nhánh')),
              DataColumn(label: Text('Mã QR')),
              DataColumn(label: Text('Trạng thái')),
              DataColumn(label: Text('')),
            ],
            rows: [
              for (final tenant in _tenants)
                DataRow(
                  cells: [
                    DataCell(_TenantName(tenant: tenant)),
                    DataCell(_planLabel(tenant)),
                    DataCell(_expiryLabel(context, tenant)),
                    DataCell(_limitLabel(context, tenant.branchUsed, tenant.branchLimit, tenant.branchLimitReached)),
                    DataCell(_limitLabel(context, tenant.qrUsed, tenant.qrLimit, tenant.qrLimitReached)),
                    DataCell(_StateChip(state: tenant.state)),
                    DataCell(_actionButton(tenant)),
                  ],
                ),
            ],
          ),
        );
      },
    );
  }

  void _onAction(PlatformTenant tenant, String action) {
    switch (action) {
      case 'extend':
        _extend(tenant);
      case 'suspend':
        _suspend(tenant);
      case 'reactivate':
        _reactivate(tenant);
    }
  }

  Widget _actionButton(PlatformTenant tenant) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        TextButton(
          onPressed: () => _extend(tenant),
          child: const Text('Gia hạn'),
        ),
        if (tenant.suspended)
          TextButton(
            onPressed: () => _reactivate(tenant),
            child: const Text('Mở lại'),
          )
        else
          TextButton(
            onPressed: () => _suspend(tenant),
            style: TextButton.styleFrom(foregroundColor: context.colors.error),
            child: const Text('Tạm khoá'),
          ),
      ],
    );
  }
}

const _stateOptions = [
  ('ALL', 'Tất cả trạng thái'),
  ('ACTIVE', 'Đang hoạt động'),
  ('TRIAL', 'Dùng thử'),
  ('EXPIRING_SOON', 'Sắp hết hạn'),
  ('EXPIRED', 'Quá hạn'),
  ('SUSPENDED', 'Tạm khoá'),
  ('NO_PLAN', 'Chưa có gói'),
];

Widget _planLabel(PlatformTenant tenant) {
  if (tenant.planName == null) return const Text('—');
  return Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    mainAxisAlignment: MainAxisAlignment.center,
    children: [
      Text(tenant.planName!, style: const TextStyle(fontWeight: FontWeight.w500)),
      Text(_cycleLabel(tenant.billingCycle), style: const TextStyle(fontSize: 12, color: Colors.grey)),
    ],
  );
}

Widget _expiryLabel(BuildContext context, PlatformTenant tenant) {
  if (tenant.endDate == null) return const Text('—');
  final days = tenant.daysRemaining;
  final note = days == null
      ? null
      : days >= 0
      ? 'còn $days ngày'
      : 'quá ${-days} ngày';
  final color = tenant.overdue
      ? context.colors.error
      : tenant.expiringSoon
      ? context.colors.warning
      : context.colors.textSecondary;
  return Column(
    crossAxisAlignment: CrossAxisAlignment.start,
    mainAxisAlignment: MainAxisAlignment.center,
    children: [
      Text(_formatDate(tenant.endDate!)),
      if (note != null) Text(note, style: TextStyle(fontSize: 12, color: color)),
    ],
  );
}

Widget _limitLabel(BuildContext context, int used, int? limit, bool reached) {
  if (limit == null) return Text('$used', style: TextStyle(color: context.colors.textSecondary));
  return Text(
    '$used/$limit',
    style: TextStyle(
      fontWeight: reached ? FontWeight.w600 : FontWeight.w400,
      color: reached ? context.colors.error : context.colors.textPrimary,
    ),
  );
}

String _cycleLabel(String? cycle) => switch (cycle) {
  'MONTHLY' => 'Theo tháng',
  'YEARLY' => 'Theo năm',
  'LIFETIME' => 'Vĩnh viễn',
  _ => '—',
};

String _formatDate(DateTime date) =>
    '${date.day.toString().padLeft(2, '0')}/${date.month.toString().padLeft(2, '0')}/${date.year}';

String stateLabel(String state) => switch (state) {
  'ACTIVE' => 'Đang hoạt động',
  'TRIAL' => 'Dùng thử',
  'EXPIRING_SOON' => 'Sắp hết hạn',
  'EXPIRED' => 'Quá hạn',
  'SUSPENDED' => 'Tạm khoá',
  _ => 'Chưa có gói',
};

class _TenantName extends StatelessWidget {
  const _TenantName({required this.tenant});

  final PlatformTenant tenant;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        Text(tenant.name, style: const TextStyle(fontWeight: FontWeight.w600)),
        Text(
          [if (tenant.industry?.isNotEmpty == true) tenant.industry!, if (tenant.phone?.isNotEmpty == true) tenant.phone!]
              .join(' · '),
          style: TextStyle(fontSize: 12, color: context.colors.textMuted),
        ),
      ],
    );
  }
}

class _StateChip extends StatelessWidget {
  const _StateChip({required this.state});

  final String state;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    final (background, foreground) = switch (state) {
      'ACTIVE' => (colors.successSoft, colors.success),
      'TRIAL' => (colors.secondarySoft, colors.secondary),
      'EXPIRING_SOON' => (colors.warningSoft, colors.warning),
      'EXPIRED' => (colors.errorSoft, colors.error),
      'SUSPENDED' => (colors.errorSoft, colors.error),
      _ => (colors.secondarySoft, colors.textMuted),
    };
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(color: background, borderRadius: BorderRadius.circular(12)),
      child: Text(stateLabel(state), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: foreground)),
    );
  }
}

class _TenantCard extends StatelessWidget {
  const _TenantCard({required this.tenant, required this.onAction});

  final PlatformTenant tenant;
  final void Function(PlatformTenant tenant, String action) onAction;

  @override
  Widget build(BuildContext context) {
    return Card(
      margin: const EdgeInsets.only(bottom: AppSpace.md),
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.lg),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(child: _TenantName(tenant: tenant)),
                _StateChip(state: tenant.state),
              ],
            ),
            const SizedBox(height: AppSpace.md),
            _row(context, 'Gói', '${tenant.planName ?? '—'} · ${_cycleLabel(tenant.billingCycle)}'),
            _row(
              context,
              'Hết hạn',
              tenant.endDate == null
                  ? '—'
                  : '${_formatDate(tenant.endDate!)}${tenant.daysRemaining == null ? '' : ' (${tenant.daysRemaining! >= 0 ? 'còn ${tenant.daysRemaining} ngày' : 'quá ${-tenant.daysRemaining!} ngày'})'}',
            ),
            if (tenant.trial)
              _row(context, 'Dùng thử đến', '${_formatDate(tenant.trialEndDate!)} (${tenant.trialDaysRemaining} ngày)'),
            _row(context, 'Chi nhánh', '${tenant.branchUsed}/${tenant.branchLimit ?? '—'}'),
            _row(context, 'Mã QR', '${tenant.qrUsed}/${tenant.qrLimit ?? '—'}'),
            const SizedBox(height: AppSpace.sm),
            Row(
              mainAxisAlignment: MainAxisAlignment.end,
              children: [
                TextButton(onPressed: () => onAction(tenant, 'extend'), child: const Text('Gia hạn')),
                if (tenant.suspended)
                  TextButton(onPressed: () => onAction(tenant, 'reactivate'), child: const Text('Mở lại'))
                else
                  TextButton(onPressed: () => onAction(tenant, 'suspend'), child: const Text('Tạm khoá')),
              ],
            ),
          ],
        ),
      ),
    );
  }

  Widget _row(BuildContext context, String label, String value) => Padding(
    padding: const EdgeInsets.only(bottom: 4),
    child: Row(
      children: [
        SizedBox(
          width: 110,
          child: Text(label, style: TextStyle(fontSize: 13, color: context.colors.textSecondary)),
        ),
        Expanded(child: Text(value, style: const TextStyle(fontSize: 13))),
      ],
    ),
  );
}

enum _PillTone { neutral, success, warning, danger, info }

class _StatPill extends StatelessWidget {
  const _StatPill({required this.label, required this.value, this.tone = _PillTone.neutral});

  final String label;
  final int value;
  final _PillTone tone;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    final foreground = switch (tone) {
      _PillTone.success => colors.success,
      _PillTone.warning => colors.warning,
      _PillTone.danger => colors.error,
      _PillTone.info => colors.secondary,
      _PillTone.neutral => colors.textPrimary,
    };
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: AppSpace.lg, vertical: AppSpace.md),
      decoration: BoxDecoration(
        color: colors.surface,
        borderRadius: BorderRadius.circular(10),
        border: Border.all(color: colors.border),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Text('$value', style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, color: foreground)),
          const SizedBox(width: AppSpace.sm),
          Text(label, style: TextStyle(fontSize: 13, color: colors.textSecondary)),
        ],
      ),
    );
  }
}

/// Hộp thoại gia hạn: chọn nhanh 30/90/180/365 ngày hoặc nhập số khác, kèm ghi chú.
class _ExtendDialog extends StatefulWidget {
  const _ExtendDialog({required this.tenant});

  final PlatformTenant tenant;

  @override
  State<_ExtendDialog> createState() => _ExtendDialogState();
}

class _ExtendDialogState extends State<_ExtendDialog> {
  final _daysController = TextEditingController(text: '30');
  final _noteController = TextEditingController();
  String? _error;

  @override
  void dispose() {
    _daysController.dispose();
    _noteController.dispose();
    super.dispose();
  }

  void _submit() {
    final days = int.tryParse(_daysController.text.trim());
    if (days == null || days < 1 || days > 3650) {
      setState(() => _error = 'Số ngày phải từ 1 đến 3650.');
      return;
    }
    Navigator.of(context).pop((days: days, note: _noteController.text.trim().isEmpty ? null : _noteController.text.trim()));
  }

  @override
  Widget build(BuildContext context) {
    final tenant = widget.tenant;
    return AlertDialog(
      title: const Text('Gia hạn thuê bao'),
      content: SizedBox(
        width: 420,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              tenant.name,
              style: const TextStyle(fontWeight: FontWeight.w600),
            ),
            Text(
              tenant.endDate == null
                  ? 'Chưa có ngày hết hạn'
                  : 'Hết hạn hiện tại: ${_formatDate(tenant.endDate!)}',
              style: TextStyle(fontSize: 13, color: context.colors.textSecondary),
            ),
            const SizedBox(height: AppSpace.md),
            Wrap(
              spacing: AppSpace.sm,
              children: [
                for (final days in const [30, 90, 180, 365])
                  ChoiceChip(
                    label: Text('$days ngày'),
                    selected: _daysController.text == '$days',
                    // Chọn nhanh một mốc thì xoá luôn lỗi cũ để không còn dòng đỏ vô nghĩa.
                    onSelected: (_) => setState(() {
                      _daysController.text = '$days';
                      _error = null;
                    }),
                  ),
              ],
            ),
            const SizedBox(height: AppSpace.md),
            TextField(
              controller: _daysController,
              keyboardType: TextInputType.number,
              decoration: InputDecoration(
                labelText: 'Số ngày gia hạn',
                errorText: _error,
                isDense: true,
              ),
              onChanged: (_) => setState(() => _error = null),
            ),
            const SizedBox(height: AppSpace.md),
            TextField(
              controller: _noteController,
              decoration: const InputDecoration(labelText: 'Ghi chú (không bắt buộc)', isDense: true),
            ),
          ],
        ),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.of(context).pop(), child: const Text('Huỷ')),
        FilledButton(onPressed: _submit, child: const Text('Gia hạn')),
      ],
    );
  }
}

class _ReasonDialog extends StatefulWidget {
  const _ReasonDialog({
    required this.title,
    required this.message,
    required this.hint,
    required this.confirmLabel,
    this.destructive = false,
  });

  final String title;
  final String message;
  final String hint;
  final String confirmLabel;
  final bool destructive;

  @override
  State<_ReasonDialog> createState() => _ReasonDialogState();
}

class _ReasonDialogState extends State<_ReasonDialog> {
  final _controller = TextEditingController();

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text(widget.title),
      content: SizedBox(
        width: 420,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(widget.message, style: TextStyle(color: context.colors.textSecondary)),
            const SizedBox(height: AppSpace.md),
            TextField(
              controller: _controller,
              maxLines: 2,
              decoration: InputDecoration(labelText: widget.hint, isDense: true),
            ),
          ],
        ),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.of(context).pop(), child: const Text('Huỷ')),
        FilledButton(
          style: widget.destructive
              ? FilledButton.styleFrom(backgroundColor: context.colors.error, foregroundColor: context.colors.surface)
              : null,
          onPressed: () => Navigator.of(context).pop(_controller.text.trim()),
          child: Text(widget.confirmLabel),
        ),
      ],
    );
  }
}
