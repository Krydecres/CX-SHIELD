import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import '../e36_1_platform_tenants/tenant_api.dart';
import 'feature_flag_api.dart';
import 'support_access_api.dart';

/// D6-12 / E36.3 — cờ tính năng theo gói hoặc theo cơ sở, và phiên truy cập hỗ trợ
/// có thời hạn. Chỉ tài khoản PLATFORM_ADMIN được truy cập.
class PlatformFlagsPage extends StatefulWidget {
  const PlatformFlagsPage({
    super.key,
    required this.session,
    this.flagApi,
    this.accessApi,
    this.tenantApi,
  });

  final SessionController session;
  final FeatureFlagApi? flagApi;
  final SupportAccessApi? accessApi;
  final TenantApi? tenantApi;

  @override
  State<PlatformFlagsPage> createState() => _PlatformFlagsPageState();
}

enum _Section { flags, access }

class _PlatformFlagsPageState extends State<PlatformFlagsPage> {
  late final _flagApi = widget.flagApi ?? FeatureFlagApi(widget.session.api);
  late final _accessApi = widget.accessApi ?? SupportAccessApi(widget.session.api);
  late final _tenantApi = widget.tenantApi ?? TenantApi(widget.session.api);

  _Section _section = _Section.flags;
  List<FeatureFlag> _flags = const [];
  List<SupportGrant> _grants = const [];
  List<PlatformTenant> _businesses = const [];
  List<PlanOption> _plans = const [];
  bool _loading = true;

  /// SCRUM-597: đang mở phiên hỗ trợ — chặn bấm lặp trong lúc tải hồ sơ.
  bool _entering = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final results = await Future.wait([
        _flagApi.list(),
        _accessApi.list(),
        _tenantApi.list(),
      ]);
      List<PlanOption> plans = const [];
      try {
        plans = await _flagApi.plans();
      } on ApiException {
        plans = const [];
      }
      if (!mounted) return;
      setState(() {
        _flags = results[0] as List<FeatureFlag>;
        _grants = results[1] as List<SupportGrant>;
        _businesses = results[2] as List<PlatformTenant>;
        _plans = plans;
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
        _error = 'Không tải được cấu hình vận hành: $e';
        _loading = false;
      });
    }
  }

  Future<void> _run(Future<void> Function() action, String message) async {
    try {
      await action();
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(message)));
      await _load();
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    }
  }

  Future<void> _toggleDefault(FeatureFlag flag, bool value) => _run(
    () => _flagApi.update(flag.id, defaultOn: value),
    '${flag.key}: ${value ? 'bật' : 'tắt'} mặc định.',
  );

  Future<void> _addOverride(FeatureFlag flag) async {
    final result = await showDialog<_OverrideResult>(
      context: context,
      builder: (_) => _OverrideDialog(flag: flag, businesses: _businesses, plans: _plans),
    );
    if (result == null) return;
    await _run(
      () => _flagApi.setOverride(
        flag.id,
        businessId: result.businessId,
        planId: result.planId,
        enabled: result.enabled,
        reason: result.reason,
      ),
      'Đã lưu ghi đè cho ${flag.key}.',
    );
  }

  Future<void> _removeOverride(FeatureFlag flag, FeatureFlagOverride override) => _run(
    () => _flagApi.removeOverride(override.id),
    'Đã bỏ ghi đè của ${override.targetLabel}.',
  );

  Future<void> _createFlag() async {
    final result = await showDialog<({String key, String? description, bool defaultOn})>(
      context: context,
      builder: (_) => const _CreateFlagDialog(),
    );
    if (result == null) return;
    await _run(
      () => _flagApi.create(key: result.key, description: result.description, defaultOn: result.defaultOn),
      'Đã tạo cờ ${result.key}.',
    );
  }

  Future<void> _openSession() async {
    if (_businesses.isEmpty) {
      setState(() => _error = 'Chưa có cơ sở nào để mở phiên hỗ trợ.');
      return;
    }
    final result = await showDialog<({String businessId, String reason, int minutes})>(
      context: context,
      builder: (_) => _GrantDialog(businesses: _businesses),
    );
    if (result == null) return;
    await _run(
      () => _accessApi.grant(
        businessId: result.businessId,
        reason: result.reason,
        minutes: result.minutes,
      ),
      'Đã mở phiên hỗ trợ trong ${result.minutes} phút.',
    );
  }

  Future<void> _endSession(SupportGrant grant) => _run(
    () => _accessApi.end(grant.id),
    'Đã kết thúc phiên hỗ trợ ${grant.businessName}.',
  );

  /// D6-12: vào cơ sở dưới quyền hỗ trợ. Backend ghi nhật ký rồi trả về cơ sở;
  /// hồ sơ được tải lại để có membership tạm thời hạn theo phiên.
  Future<void> _enterSession(SupportGrant grant) async {
    // SCRUM-597: reloadProfile gọi 7 API tuần tự (20–30 giây ở môi trường kiểm thử).
    // Bấm lặp sẽ tạo nhiều lượt tải chồng nhau và tranh chấp chi nhánh đang chọn.
    if (_entering) return;
    setState(() => _entering = true);
    try {
      final entered = await _accessApi.enter(grant.id);
      await widget.session.enterSupportBusiness(entered.businessId);
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text('Đang xem ${entered.businessName} dưới quyền hỗ trợ.')),
      );
      context.go('/dashboard');
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _entering = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return AdminPage(
      title: 'Cờ tính năng & Truy cập hỗ trợ',
      subtitle: 'D6-12 · Mở thử tính năng cho từng gói hoặc từng cơ sở; phiên hỗ trợ có lý do, tự hết hạn.',
      actions: OutlinedButton.icon(
        onPressed: _loading ? null : _load,
        icon: const Icon(Icons.refresh, size: 18),
        label: const Text('Làm mới'),
      ),
      children: [
        SegmentedButton<_Section>(
          segments: const [
            ButtonSegment(value: _Section.flags, label: Text('Cờ tính năng'), icon: Icon(Icons.toggle_on_outlined)),
            ButtonSegment(value: _Section.access, label: Text('Truy cập hỗ trợ'), icon: Icon(Icons.vpn_key_outlined)),
          ],
          selected: {_section},
          onSelectionChanged: (value) => setState(() => _section = value.first),
        ),
        const SizedBox(height: AppSpace.lg),
        if (_error != null) ...[
          NoticeBanner(
            message: _error!,
            type: NoticeType.error,
            action: TextButton(onPressed: _load, child: const Text('Thử lại')),
          ),
          const SizedBox(height: AppSpace.lg),
        ],
        if (_loading)
          const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()))
        else
          _section == _Section.flags ? _buildFlags(context) : _buildAccess(context),
      ],
    );
  }

  Widget _buildFlags(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            const Expanded(
              child: Text(
                'Bật/tắt mặc định cho toàn hệ thống; ghi đè theo cơ sở thắng ghi đè theo gói, và cả hai thắng mặc định.',
                style: TextStyle(fontSize: 13),
              ),
            ),
            const SizedBox(width: AppSpace.md),
            FilledButton.icon(
              onPressed: _createFlag,
              icon: const Icon(Icons.add, size: 18),
              label: const Text('Thêm cờ'),
            ),
          ],
        ),
        const SizedBox(height: AppSpace.lg),
        if (_flags.isEmpty)
          const NoticeBanner(message: 'Chưa có cờ tính năng nào.')
        else
          for (final flag in _flags) _FlagCard(
            flag: flag,
            onToggleDefault: (value) => _toggleDefault(flag, value),
            onAddOverride: () => _addOverride(flag),
            onRemoveOverride: (override) => _removeOverride(flag, override),
          ),
      ],
    );
  }

  Widget _buildAccess(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            const Expanded(
              child: Text(
                'Mỗi phiên gắn với một cơ sở, một lý do và một thời hạn. Mọi lần mở/kết thúc đều ghi vào nhật ký thao tác D5-14.',
                style: TextStyle(fontSize: 13),
              ),
            ),
            const SizedBox(width: AppSpace.md),
            FilledButton.icon(
              onPressed: _openSession,
              icon: const Icon(Icons.login, size: 18),
              label: const Text('Mở phiên hỗ trợ'),
            ),
          ],
        ),
        const SizedBox(height: AppSpace.lg),
        if (_grants.isEmpty)
          const NoticeBanner(message: 'Chưa có phiên hỗ trợ nào được mở.')
        else
          for (final grant in _grants)
            _GrantCard(
              grant: grant,
              entering: _entering,
              onEnter: () => _enterSession(grant),
              onEnd: () => _endSession(grant),
            ),
      ],
    );
  }
}

class _FlagCard extends StatelessWidget {
  const _FlagCard({
    required this.flag,
    required this.onToggleDefault,
    required this.onAddOverride,
    required this.onRemoveOverride,
  });

  final FeatureFlag flag;
  final ValueChanged<bool> onToggleDefault;
  final VoidCallback onAddOverride;
  final ValueChanged<FeatureFlagOverride> onRemoveOverride;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    return Card(
      margin: const EdgeInsets.only(bottom: AppSpace.md),
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.lg),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(flag.key, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15)),
                      if (flag.description != null && flag.description!.isNotEmpty)
                        Padding(
                          padding: const EdgeInsets.only(top: 2),
                          child: Text(
                            flag.description!,
                            style: TextStyle(fontSize: 12, color: colors.textSecondary),
                          ),
                        ),
                    ],
                  ),
                ),
                Text(
                  flag.defaultOn ? 'Mặc định bật' : 'Mặc định tắt',
                  style: TextStyle(fontSize: 12, color: colors.textMuted),
                ),
                const SizedBox(width: AppSpace.sm),
                Switch(value: flag.defaultOn, onChanged: onToggleDefault),
              ],
            ),
            if (flag.overrides.isNotEmpty) ...[
              const SizedBox(height: AppSpace.sm),
              for (final override in flag.overrides)
                Container(
                  margin: const EdgeInsets.only(bottom: AppSpace.xs),
                  padding: const EdgeInsets.symmetric(horizontal: AppSpace.md, vertical: AppSpace.sm),
                  decoration: BoxDecoration(
                    color: colors.secondarySoft,
                    borderRadius: BorderRadius.circular(8),
                  ),
                  child: Row(
                    children: [
                      Icon(
                        override.isPlanLevel ? Icons.workspace_premium_outlined : Icons.store_outlined,
                        size: 16,
                        color: colors.secondary,
                      ),
                      const SizedBox(width: AppSpace.sm),
                      Expanded(
                        child: Text(
                          '${override.targetLabel} · ${override.enabled ? 'bật' : 'tắt'}'
                          '${override.reason == null ? '' : ' · ${override.reason}'}',
                          style: const TextStyle(fontSize: 13),
                        ),
                      ),
                      IconButton(
                        tooltip: 'Bỏ ghi đè',
                        icon: const Icon(Icons.close, size: 16),
                        onPressed: () => onRemoveOverride(override),
                      ),
                    ],
                  ),
                ),
            ],
            Align(
              alignment: Alignment.centerRight,
              child: TextButton.icon(
                onPressed: onAddOverride,
                icon: const Icon(Icons.add, size: 18),
                label: const Text('Thêm ghi đè'),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _GrantCard extends StatelessWidget {
  const _GrantCard({required this.grant, required this.entering, required this.onEnter, required this.onEnd});

  final SupportGrant grant;

  /// Đang mở phiên: khoá nút để không tạo nhiều lượt tải hồ sơ chồng nhau (SCRUM-597).
  final bool entering;
  final VoidCallback onEnter;
  final VoidCallback onEnd;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    final (background, foreground) = switch (grant.state) {
      'ACTIVE' => (colors.successSoft, colors.success),
      'EXPIRED' => (colors.warningSoft, colors.warning),
      _ => (colors.secondarySoft, colors.textMuted),
    };
    final label = switch (grant.state) {
      'ACTIVE' => 'Đang mở',
      'EXPIRED' => 'Hết hạn',
      _ => 'Đã kết thúc',
    };
    final left = grant.minutesLeft;
    return Card(
      margin: const EdgeInsets.only(bottom: AppSpace.md),
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.lg),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Text(grant.businessName, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15)),
                      const SizedBox(width: AppSpace.sm),
                      Container(
                        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
                        decoration: BoxDecoration(color: background, borderRadius: BorderRadius.circular(10)),
                        child: Text(
                          label,
                          style: TextStyle(fontSize: 11, fontWeight: FontWeight.w600, color: foreground),
                        ),
                      ),
                      if (left != null) ...[
                        const SizedBox(width: AppSpace.sm),
                        Text('còn $left phút', style: TextStyle(fontSize: 12, color: colors.textMuted)),
                      ],
                    ],
                  ),
                  const SizedBox(height: 4),
                  Text(grant.reason, style: const TextStyle(fontSize: 13)),
                  const SizedBox(height: 2),
                  Text(
                    '${_formatDateTime(grant.grantedAt)} → ${_formatDateTime(grant.expiresAt)}',
                    style: TextStyle(fontSize: 12, color: colors.textMuted),
                  ),
                ],
              ),
            ),
            if (grant.active)
              Wrap(
                spacing: AppSpace.sm,
                children: [
                  FilledButton.tonalIcon(
                    onPressed: entering ? null : onEnter,
                    icon: entering
                        ? const SizedBox(width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2))
                        : const Icon(Icons.open_in_new, size: 16),
                    label: Text(entering ? 'Đang mở…' : 'Vào cơ sở'),
                  ),
                  TextButton(
                    onPressed: onEnd,
                    style: TextButton.styleFrom(foregroundColor: colors.error),
                    child: const Text('Kết thúc'),
                  ),
                ],
              ),
          ],
        ),
      ),
    );
  }
}

class _OverrideResult {
  const _OverrideResult({this.businessId, this.planId, required this.enabled, this.reason});

  final String? businessId;
  final String? planId;
  final bool enabled;
  final String? reason;
}

class _OverrideDialog extends StatefulWidget {
  const _OverrideDialog({required this.flag, required this.businesses, required this.plans});

  final FeatureFlag flag;
  final List<PlatformTenant> businesses;
  final List<PlanOption> plans;

  @override
  State<_OverrideDialog> createState() => _OverrideDialogState();
}

class _OverrideDialogState extends State<_OverrideDialog> {
  bool _byPlan = false;
  bool _enabled = true;
  String? _businessId;
  String? _planId;
  final _reasonController = TextEditingController();
  String? _error;

  @override
  void dispose() {
    _reasonController.dispose();
    super.dispose();
  }

  void _submit() {
    if (_byPlan && _planId == null) {
      setState(() => _error = 'Vui lòng chọn gói.');
      return;
    }
    if (!_byPlan && _businessId == null) {
      setState(() => _error = 'Vui lòng chọn cơ sở.');
      return;
    }
    Navigator.of(context).pop(
      _OverrideResult(
        businessId: _byPlan ? null : _businessId,
        planId: _byPlan ? _planId : null,
        enabled: _enabled,
        reason: _reasonController.text.trim().isEmpty ? null : _reasonController.text.trim(),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text('Ghi đè ${widget.flag.key}'),
      content: SizedBox(
        width: 440,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            SegmentedButton<bool>(
              segments: const [
                ButtonSegment(value: false, label: Text('Theo cơ sở')),
                ButtonSegment(value: true, label: Text('Theo gói')),
              ],
              selected: {_byPlan},
              onSelectionChanged: (value) => setState(() {
                _byPlan = value.first;
                _error = null;
              }),
            ),
            const SizedBox(height: AppSpace.md),
            if (_byPlan)
              DropdownButtonFormField<String>(
                initialValue: _planId,
                isExpanded: true,
                decoration: const InputDecoration(labelText: 'Gói', isDense: true),
                items: [
                  for (final plan in widget.plans) DropdownMenuItem(value: plan.id, child: Text(plan.name)),
                ],
                onChanged: (value) => setState(() => _planId = value),
              )
            else
              DropdownButtonFormField<String>(
                initialValue: _businessId,
                isExpanded: true,
                decoration: const InputDecoration(labelText: 'Cơ sở', isDense: true),
                items: [
                  for (final business in widget.businesses)
                    DropdownMenuItem(value: business.businessId, child: Text(business.name)),
                ],
                onChanged: (value) => setState(() => _businessId = value),
              ),
            const SizedBox(height: AppSpace.md),
            SwitchListTile(
              contentPadding: EdgeInsets.zero,
              title: Text(_enabled ? 'Bật tính năng' : 'Tắt tính năng'),
              value: _enabled,
              onChanged: (value) => setState(() => _enabled = value),
            ),
            TextField(
              controller: _reasonController,
              decoration: const InputDecoration(labelText: 'Lý do (không bắt buộc)', isDense: true),
            ),
            if (_error != null) ...[
              const SizedBox(height: AppSpace.sm),
              Text(_error!, style: TextStyle(color: context.colors.error, fontSize: 12)),
            ],
          ],
        ),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.of(context).pop(), child: const Text('Huỷ')),
        FilledButton(onPressed: _submit, child: const Text('Lưu')),
      ],
    );
  }
}

class _CreateFlagDialog extends StatefulWidget {
  const _CreateFlagDialog();

  @override
  State<_CreateFlagDialog> createState() => _CreateFlagDialogState();
}

class _CreateFlagDialogState extends State<_CreateFlagDialog> {
  final _keyController = TextEditingController();
  final _descriptionController = TextEditingController();
  bool _defaultOn = false;
  String? _error;

  @override
  void dispose() {
    _keyController.dispose();
    _descriptionController.dispose();
    super.dispose();
  }

  void _submit() {
    final key = _keyController.text.trim().toLowerCase();
    if (!RegExp(r'^[a-z][a-z0-9_]{1,63}$').hasMatch(key)) {
      setState(() => _error = 'Khóa chỉ gồm a-z, 0-9, dấu gạch dưới và bắt đầu bằng chữ thường.');
      return;
    }
    Navigator.of(context).pop((
      key: key,
      description: _descriptionController.text.trim().isEmpty ? null : _descriptionController.text.trim(),
      defaultOn: _defaultOn,
    ));
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('Thêm cờ tính năng'),
      content: SizedBox(
        width: 420,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(
              controller: _keyController,
              decoration: InputDecoration(labelText: 'Khóa cờ', hintText: 'vd: new_checkout', errorText: _error, isDense: true),
              onChanged: (_) => setState(() => _error = null),
            ),
            const SizedBox(height: AppSpace.md),
            TextField(
              controller: _descriptionController,
              decoration: const InputDecoration(labelText: 'Mô tả', isDense: true),
            ),
            SwitchListTile(
              contentPadding: EdgeInsets.zero,
              title: const Text('Bật mặc định'),
              value: _defaultOn,
              onChanged: (value) => setState(() => _defaultOn = value),
            ),
          ],
        ),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.of(context).pop(), child: const Text('Huỷ')),
        FilledButton(onPressed: _submit, child: const Text('Tạo')),
      ],
    );
  }
}

class _GrantDialog extends StatefulWidget {
  const _GrantDialog({required this.businesses});

  final List<PlatformTenant> businesses;

  @override
  State<_GrantDialog> createState() => _GrantDialogState();
}

class _GrantDialogState extends State<_GrantDialog> {
  String? _businessId;
  final _reasonController = TextEditingController();
  int _minutes = 60;
  String? _error;

  @override
  void dispose() {
    _reasonController.dispose();
    super.dispose();
  }

  void _submit() {
    if (_businessId == null) {
      setState(() => _error = 'Vui lòng chọn cơ sở.');
      return;
    }
    final reason = _reasonController.text.trim();
    if (reason.length < 5) {
      setState(() => _error = 'Vui lòng ghi lý do cụ thể (ít nhất 5 ký tự).');
      return;
    }
    Navigator.of(context).pop((businessId: _businessId!, reason: reason, minutes: _minutes));
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('Mở phiên hỗ trợ'),
      content: SizedBox(
        width: 440,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            DropdownButtonFormField<String>(
              initialValue: _businessId,
              isExpanded: true,
              decoration: const InputDecoration(labelText: 'Cơ sở', isDense: true),
              items: [
                for (final business in widget.businesses)
                  DropdownMenuItem(value: business.businessId, child: Text(business.name)),
              ],
              onChanged: (value) => setState(() {
                _businessId = value;
                _error = null;
              }),
            ),
            const SizedBox(height: AppSpace.md),
            Wrap(
              spacing: AppSpace.sm,
              children: [
                for (final minutes in const [30, 60, 120, 240])
                  ChoiceChip(
                    label: Text('$minutes phút'),
                    selected: _minutes == minutes,
                    onSelected: (_) => setState(() => _minutes = minutes),
                  ),
              ],
            ),
            const SizedBox(height: AppSpace.md),
            TextField(
              controller: _reasonController,
              maxLines: 2,
              decoration: const InputDecoration(
                labelText: 'Lý do hỗ trợ',
                hintText: 'vd: Tái hiện lỗi in mã QR tại quầy',
                isDense: true,
              ),
              onChanged: (_) => setState(() => _error = null),
            ),
            if (_error != null) ...[
              const SizedBox(height: AppSpace.sm),
              Text(_error!, style: TextStyle(color: context.colors.error, fontSize: 12)),
            ],
          ],
        ),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.of(context).pop(), child: const Text('Huỷ')),
        FilledButton(onPressed: _submit, child: const Text('Mở phiên')),
      ],
    );
  }
}

String _formatDateTime(DateTime? value) {
  if (value == null) return '—';
  final day = '${value.day.toString().padLeft(2, '0')}/${value.month.toString().padLeft(2, '0')}';
  final time = '${value.hour.toString().padLeft(2, '0')}:${value.minute.toString().padLeft(2, '0')}';
  return '$time $day';
}
