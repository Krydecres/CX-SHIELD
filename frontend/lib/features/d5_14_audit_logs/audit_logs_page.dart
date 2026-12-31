import 'dart:convert';

import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/models/account_models.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import '../d3_03_branches/branch_api.dart';
import 'audit_log_api.dart';
import 'audit_log_models.dart';

/// D5-14 · Nhật ký thao tác hệ thống (E24.1): tra cứu, lọc, phân trang, xem chi tiết before/after và xuất Excel.
class AuditLogsPage extends StatefulWidget {
  const AuditLogsPage({super.key, required this.session});

  final SessionController session;

  @override
  State<AuditLogsPage> createState() => _AuditLogsPageState();
}

class _AuditLogsPageState extends State<AuditLogsPage> {
  late final _auditApi = AuditLogApi(widget.session.api);
  late final _branchApi = BranchApi(widget.session.api);

  String? _loadedBusinessId;
  List<AuditLogEntry> _items = const [];
  List<Branch> _branches = const [];
  int _page = 0;
  bool _hasMore = false;
  bool _loading = false;
  bool _exporting = false;
  String? _loadError;
  ({String text, NoticeType type})? _notice;

  final _searchCtrl = TextEditingController();
  String _actionFilter = 'ALL';
  String _objectTypeFilter = 'ALL';
  String _branchFilter = 'ALL';

  bool get _canView {
    final role = widget.session.membership?.role;
    return role == 'OWNER' || role == 'BRANCH_MANAGER';
  }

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
    if (businessId == null || !_canView) {
      _loadedBusinessId = null;
      if (_loading || _items.isNotEmpty) {
        setState(() {
          _loading = false;
          _items = const [];
        });
      }
      return;
    }
    if (businessId != _loadedBusinessId) {
      _loadedBusinessId = businessId;
      _page = 0;
      _load();
      return;
    }
    if (mounted) setState(() {});
  }

  Future<void> _load() async {
    final businessId = _loadedBusinessId;
    if (businessId == null || !_canView) return;
    setState(() {
      _loading = true;
      _loadError = null;
    });
    try {
      final results = await Future.wait([
        _auditApi.list(
          businessId,
          action: _actionFilter,
          objectType: _objectTypeFilter,
          branchId: _branchFilter,
          q: _searchCtrl.text,
          page: _page,
        ),
        _branchApi.list(businessId),
      ]);
      if (!mounted || businessId != _loadedBusinessId) return;
      final pageData = results[0] as AuditLogPage;
      final branches = results[1] as List<Branch>;
      setState(() {
        _items = pageData.items;
        _hasMore = pageData.hasMore;
        _branches = branches;
        _loading = false;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _loadError = e.message;
        _loading = false;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _loadError = 'Không tải được nhật ký thao tác, vui lòng thử lại.';
        _loading = false;
      });
    }
  }

  Future<void> _exportExcel() async {
    final businessId = _loadedBusinessId;
    if (businessId == null || _exporting) return;
    setState(() {
      _exporting = true;
      _notice = null;
    });
    try {
      final bytes = await _auditApi.exportExcel(
        businessId,
        action: _actionFilter,
        objectType: _objectTypeFilter,
        branchId: _branchFilter,
        q: _searchCtrl.text,
      );
      if (!mounted) return;
      setState(() {
        _exporting = false;
        _notice = (
          text: 'Đã xuất file Excel nhật ký thao tác (${bytes.length} bytes).',
          type: NoticeType.success,
        );
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _exporting = false;
        _notice = (text: e.message, type: NoticeType.error);
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _exporting = false;
        _notice = (text: 'Không thể xuất file Excel, vui lòng thử lại.', type: NoticeType.error);
      });
    }
  }

  void _openDetailDialog(AuditLogEntry entry) {
    showDialog<void>(
      context: context,
      builder: (context) => _AuditDetailDialog(entry: entry),
    );
  }

  @override
  Widget build(BuildContext context) {
    final business = widget.session.business;

    return AdminPage(
      title: 'Nhật ký thao tác hệ thống',
      subtitle: business == null
          ? 'Theo dõi lịch sử thay đổi dữ liệu và phân quyền.'
          : 'Lịch sử thao tác của ${business.displayName ?? business.brandName}.',
      actions: _canView && business != null
          ? FilledButton.icon(
              onPressed: _loading || _exporting ? null : _exportExcel,
              icon: _exporting
                  ? const SizedBox(width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2))
                  : const Icon(Icons.download_outlined, size: 18),
              label: const Text('Xuất Excel'),
            )
          : null,
      children: [
        if (!_canView) ...[
          const NoticeBanner(
            message: 'Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được phép xem nhật ký thao tác hệ thống.',
            type: NoticeType.warning,
          ),
        ] else ...[
          if (_notice != null) ...[
            NoticeBanner(message: _notice!.text, type: _notice!.type),
            const SizedBox(height: AppSpace.lg),
          ],
          _buildFilters(context),
          const SizedBox(height: AppSpace.lg),
          if (_loading)
            const Padding(
              padding: EdgeInsets.symmetric(vertical: 48),
              child: Center(child: CircularProgressIndicator()),
            )
          else if (_loadError != null)
            _ErrorView(message: _loadError!, onRetry: _load)
          else if (_items.isEmpty)
            const _EmptyView()
          else ...[
            Column(
              children: [
                for (final item in _items) ...[
                  _AuditLogCard(entry: item, onTap: () => _openDetailDialog(item)),
                  const SizedBox(height: AppSpace.md),
                ],
              ],
            ),
            const SizedBox(height: AppSpace.md),
            _PaginationBar(
              page: _page,
              hasMore: _hasMore,
              onPrev: _page > 0
                  ? () {
                      setState(() => _page -= 1);
                      _load();
                    }
                  : null,
              onNext: _hasMore
                  ? () {
                      setState(() => _page += 1);
                      _load();
                    }
                  : null,
            ),
          ],
        ],
      ],
    );
  }

  Widget _buildFilters(BuildContext context) {
    return LayoutBuilder(
      builder: (context, constraints) {
        final compact = constraints.maxWidth < 760;
        final searchField = TextField(
          controller: _searchCtrl,
          onSubmitted: (_) {
            setState(() => _page = 0);
            _load();
          },
          decoration: InputDecoration(
            hintText: 'Tìm theo mã đối tượng, lý do...',
            prefixIcon: const Icon(Icons.search, size: 20),
            suffixIcon: IconButton(
              tooltip: 'Tìm kiếm',
              onPressed: () {
                setState(() => _page = 0);
                _load();
              },
              icon: const Icon(Icons.arrow_forward, size: 18),
            ),
          ),
        );

        final actionDropdown = DropdownButtonFormField<String>(
          initialValue: _actionFilter,
          isExpanded: true,
          decoration: const InputDecoration(labelText: 'Hành động'),
          items: [
            const DropdownMenuItem(value: 'ALL', child: Text('Tất cả hành động', overflow: TextOverflow.ellipsis)),
            for (final action in auditActionOptions)
              DropdownMenuItem(value: action, child: Text(auditActionLabel(action), overflow: TextOverflow.ellipsis)),
          ],
          onChanged: (value) {
            if (value == null) return;
            setState(() {
              _actionFilter = value;
              _page = 0;
            });
            _load();
          },
        );

        final objectDropdown = DropdownButtonFormField<String>(
          initialValue: _objectTypeFilter,
          isExpanded: true,
          decoration: const InputDecoration(labelText: 'Đối tượng'),
          items: const [
            DropdownMenuItem(value: 'ALL', child: Text('Tất cả đối tượng', overflow: TextOverflow.ellipsis)),
            DropdownMenuItem(value: 'BRANCH', child: Text('Chi nhánh', overflow: TextOverflow.ellipsis)),
            DropdownMenuItem(value: 'MEMBERSHIP', child: Text('Nhân sự', overflow: TextOverflow.ellipsis)),
            DropdownMenuItem(value: 'AUDIT_LOG', child: Text('Nhật ký thao tác', overflow: TextOverflow.ellipsis)),
          ],
          onChanged: (value) {
            if (value == null) return;
            setState(() {
              _objectTypeFilter = value;
              _page = 0;
            });
            _load();
          },
        );

        final branchDropdown = DropdownButtonFormField<String>(
          initialValue: _branchFilter,
          isExpanded: true,
          decoration: const InputDecoration(labelText: 'Chi nhánh'),
          items: [
            const DropdownMenuItem(value: 'ALL', child: Text('Tất cả chi nhánh', overflow: TextOverflow.ellipsis)),
            for (final branch in _branches)
              DropdownMenuItem(value: branch.id, child: Text(branch.name, overflow: TextOverflow.ellipsis)),
          ],
          onChanged: (value) {
            if (value == null) return;
            setState(() {
              _branchFilter = value;
              _page = 0;
            });
            _load();
          },
        );

        if (compact) {
          return Column(
            children: [
              searchField,
              const SizedBox(height: AppSpace.md),
              actionDropdown,
              const SizedBox(height: AppSpace.md),
              objectDropdown,
              const SizedBox(height: AppSpace.md),
              branchDropdown,
            ],
          );
        }

        return Row(
          children: [
            Expanded(flex: 2, child: searchField),
            const SizedBox(width: AppSpace.md),
            Expanded(child: actionDropdown),
            const SizedBox(width: AppSpace.md),
            Expanded(child: objectDropdown),
            const SizedBox(width: AppSpace.md),
            Expanded(child: branchDropdown),
          ],
        );
      },
    );
  }
}

class _AuditLogCard extends StatelessWidget {
  const _AuditLogCard({required this.entry, required this.onTap});

  final AuditLogEntry entry;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final theme = Theme.of(context);
    final localTime = entry.createdAt.toLocal();
    final timeStr =
        '${localTime.year}-${localTime.month.toString().padLeft(2, '0')}-${localTime.day.toString().padLeft(2, '0')} '
        '${localTime.hour.toString().padLeft(2, '0')}:${localTime.minute.toString().padLeft(2, '0')}';

    return Card(
      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(12),
        child: Padding(
          padding: const EdgeInsets.all(AppSpace.lg),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              SizedBox(
                width: double.infinity,
                child: Wrap(
                  alignment: WrapAlignment.spaceBetween,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  spacing: AppSpace.sm,
                  runSpacing: AppSpace.xs,
                  children: [
                    Wrap(
                      spacing: AppSpace.sm,
                      runSpacing: AppSpace.xs,
                      children: [
                        Chip(label: Text(auditActionLabel(entry.action)), visualDensity: VisualDensity.compact),
                        Chip(label: Text(auditObjectTypeLabel(entry.objectType)), visualDensity: VisualDensity.compact),
                      ],
                    ),
                    Text(timeStr, style: theme.textTheme.bodySmall?.copyWith(color: c.textSecondary)),
                  ],
                ),
              ),
              const SizedBox(height: AppSpace.sm),
              Text(entry.actorDisplay, style: theme.textTheme.titleSmall),
              const SizedBox(height: 2),
              Text(
                'Chi nhánh: ${entry.branchName ?? 'Toàn cơ sở'}${entry.objectId != null ? ' · ID: ${entry.objectId}' : ''}',
                style: theme.textTheme.bodySmall?.copyWith(color: c.textSecondary),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _AuditDetailDialog extends StatelessWidget {
  const _AuditDetailDialog({required this.entry});

  final AuditLogEntry entry;

  @override
  Widget build(BuildContext context) {
    const encoder = JsonEncoder.withIndent('  ');
    final beforeText = entry.beforeData == null || entry.beforeData!.isEmpty ? 'Không có' : encoder.convert(entry.beforeData);
    final afterText = entry.afterData == null || entry.afterData!.isEmpty ? 'Không có' : encoder.convert(entry.afterData);

    return AlertDialog(
      title: Text('${auditActionLabel(entry.action)} · ${auditObjectTypeLabel(entry.objectType)}'),
      content: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 560),
        child: SingleChildScrollView(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            mainAxisSize: MainAxisSize.min,
            children: [
              Text('Người thực hiện: ${entry.actorDisplay}'),
              if (entry.actorRole != null) Text('Vai trò: ${entry.actorRole}'),
              Text('Chi nhánh: ${entry.branchName ?? 'Toàn cơ sở'}'),
              if (entry.reason != null && entry.reason!.isNotEmpty) Text('Lý do: ${entry.reason}'),
              const SizedBox(height: AppSpace.md),
              Text('Dữ liệu trước (before):', style: Theme.of(context).textTheme.titleSmall),
              const SizedBox(height: AppSpace.xs),
              SelectableText(beforeText),
              const SizedBox(height: AppSpace.md),
              Text('Dữ liệu sau (after):', style: Theme.of(context).textTheme.titleSmall),
              const SizedBox(height: AppSpace.xs),
              SelectableText(afterText),
            ],
          ),
        ),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.of(context).pop(), child: const Text('Đóng')),
      ],
    );
  }
}

class _PaginationBar extends StatelessWidget {
  const _PaginationBar({required this.page, required this.hasMore, this.onPrev, this.onNext});

  final int page;
  final bool hasMore;
  final VoidCallback? onPrev;
  final VoidCallback? onNext;

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisAlignment: MainAxisAlignment.end,
      children: [
        OutlinedButton(onPressed: onPrev, child: const Text('Trang trước')),
        const SizedBox(width: AppSpace.md),
        Text('Trang ${page + 1}'),
        const SizedBox(width: AppSpace.md),
        OutlinedButton(onPressed: hasMore ? onNext : null, child: const Text('Trang sau')),
      ],
    );
  }
}

class _ErrorView extends StatelessWidget {
  const _ErrorView({required this.message, required this.onRetry});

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

class _EmptyView extends StatelessWidget {
  const _EmptyView();

  @override
  Widget build(BuildContext context) {
    return const Card(
      child: Padding(
        padding: EdgeInsets.all(AppSpace.xl),
        child: Center(child: Text('Chưa có nhật ký thao tác nào phù hợp.')),
      ),
    );
  }
}
