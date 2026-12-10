import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'checklist_api.dart';

/// SCRUM-470 / E33.2 — D6-05 Checklist thiết lập ban đầu & hướng dẫn tương tác.
class ChecklistPage extends StatefulWidget {
  const ChecklistPage({super.key, required this.session});

  final SessionController session;

  @override
  State<ChecklistPage> createState() => _ChecklistPageState();
}

class _ChecklistPageState extends State<ChecklistPage> {
  late final ChecklistApi _api;
  ChecklistData? _data;
  bool _loading = true;
  String? _error;

  String? get _businessId => widget.session.business?.id;

  /// SCRUM-594: chỉ OWNER/BRANCH_MANAGER được sửa checklist; vai trò khác chỉ xem.
  bool get _canEdit {
    final role = (widget.session.membership?.role ?? '').toUpperCase();
    return role == 'OWNER' || role == 'BRANCH_MANAGER';
  }

  @override
  void initState() {
    super.initState();
    _api = ChecklistApi(ApiClient());
    _load();
  }

  Future<void> _load() async {
    final bizId = _businessId;
    if (bizId == null) {
      setState(() {
        _loading = false;
        _error = 'Chưa chọn cơ sở.';
      });
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final data = await _api.get(bizId);
      if (mounted) {
        setState(() {
          _data = data;
          _loading = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _error = e.toString();
          _loading = false;
        });
      }
    }
  }

  Future<void> _mark(ChecklistStep step, {bool skipped = false}) async {
    final bizId = _businessId;
    if (bizId == null) return;
    try {
      final data = await _api.mark(bizId, step.id, skipped: skipped);
      if (mounted) setState(() => _data = data);
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    }
  }

  Future<void> _reset() async {
    final bizId = _businessId;
    if (bizId == null) return;
    try {
      final data = await _api.reset(bizId);
      if (mounted) setState(() => _data = data);
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    }
  }

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    final data = _data;
    return AdminPage(
      title: 'Thiết lập ban đầu',
      subtitle: 'D6-05 · Checklist thiết lập cơ sở và hướng dẫn tương tác trong ứng dụng.',
      actions: _canEdit
          ? OutlinedButton.icon(
              onPressed: _reset,
              icon: const Icon(Icons.restart_alt, size: 18),
              label: const Text('Đặt lại'),
            )
          : null,
      children: [
        if (_error != null) ...[
          NoticeBanner(message: _error!, type: NoticeType.error),
          const SizedBox(height: AppSpace.lg),
        ],
        if (_loading)
          const Center(child: Padding(padding: EdgeInsets.all(AppSpace.xxl), child: CircularProgressIndicator()))
        else if (data == null)
          const Text('Không tải được checklist.')
        else ...[
          Card(
            child: Padding(
              padding: const EdgeInsets.all(AppSpace.lg),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Text('Tiến độ: ${data.completed}/${data.total}', style: Theme.of(context).textTheme.titleMedium),
                      Text('${data.percent}%', style: Theme.of(context).textTheme.titleMedium?.copyWith(color: colors.accent)),
                    ],
                  ),
                  const SizedBox(height: AppSpace.md),
                  LinearProgressIndicator(value: data.percent / 100),
                ],
              ),
            ),
          ),
          const SizedBox(height: AppSpace.lg),
          Card(
            child: Column(
              children: [
                for (final step in data.steps)
                  ListTile(
                    leading: Icon(
                      step.done ? Icons.check_circle : Icons.radio_button_unchecked,
                      color: step.done ? colors.accent : null,
                    ),
                    title: Text(step.title, style: TextStyle(
                      decoration: step.done ? TextDecoration.lineThrough : null,
                    )),
                    subtitle: Text([
                      step.description,
                      if (step.targetLabel != null && step.targetLabel!.isNotEmpty)
                        'Bấm: ${step.targetLabel}',
                      if (step.screenCode != null) step.screenCode!,
                    ].where((e) => e != null && e.isNotEmpty).join(' · ')),
                    trailing: step.done
                        ? const Icon(Icons.done, size: 18)
                        : Wrap(
                            spacing: AppSpace.xs,
                            children: [
                              if (step.targetPath != null && step.targetPath!.isNotEmpty)
                                TextButton.icon(
                                  onPressed: () => context.go(step.targetPath!),
                                  icon: const Icon(Icons.open_in_new, size: 16),
                                  label: const Text('Mở màn hình'),
                                ),
                              // SCRUM-593: bước bắt buộc không có nút Bỏ qua vì backend chặn.
                              if (_canEdit && !step.required)
                                TextButton(onPressed: () => _mark(step, skipped: true), child: const Text('Bỏ qua')),
                              if (_canEdit) FilledButton(onPressed: () => _mark(step), child: const Text('Xong')),
                            ],
                          ),
                  ),
              ],
            ),
          ),
        ],
      ],
    );
  }
}
