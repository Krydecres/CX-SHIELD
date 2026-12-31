import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'auto_reply_api.dart';

/// D4-08 (SCRUM-292 / E12.3): Quy tắc tự động trả lời đánh giá 5 sao không lời nhắn (Rating-only).
class AutoReplyRulesPage extends StatefulWidget {
  const AutoReplyRulesPage({super.key, required this.session, this.api});

  final SessionController session;
  final AutoReplyApi? api;

  @override
  State<AutoReplyRulesPage> createState() => _AutoReplyRulesPageState();
}

class _AutoReplyRulesPageState extends State<AutoReplyRulesPage> {
  late final _api = widget.api ?? AutoReplyApi(widget.session.api);
  final _minDelayCtrl = TextEditingController(text: '15');
  final _maxDelayCtrl = TextEditingController(text: '30');

  bool _loading = true;
  bool _saving = false;
  bool _running = false;
  bool _enabled = false;
  String? _error;
  String? _notice;
  bool _noticeIsSuccess = false;
  String? _branchId;

  List<AutoReplyTemplate> _templates = const [];
  final Set<String> _selectedTemplates = {};
  AutoReplyRunSummary? _lastRun;

  String? get _businessId =>
      widget.session.business?.id ?? widget.session.selectedBranch?.businessId;

  bool get _isManager {
    final role = widget.session.membership?.role;
    return role == 'OWNER' || role == 'BRANCH_MANAGER';
  }

  @override
  void initState() {
    super.initState();
    _branchId = widget.session.selectedBranch?.id;
    widget.session.addListener(_onSessionChanged);
    _load();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    _minDelayCtrl.dispose();
    _maxDelayCtrl.dispose();
    super.dispose();
  }

  void _onSessionChanged() {
    final next = widget.session.selectedBranch?.id;
    if (next != _branchId) {
      _branchId = next;
      _load();
    }
  }

  Future<void> _load() async {
    final businessId = _businessId;
    if (businessId == null) {
      setState(() {
        _loading = false;
        _error = 'Chưa xác định cơ sở kinh doanh.';
      });
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
      _notice = null;
    });
    try {
      final rule = await _api.getRule(businessId, branchId: _branchId);
      final templates = await _api.listTemplates(businessId);
      if (!mounted) return;
      setState(() {
        _enabled = rule.enabled;
        _minDelayCtrl.text = rule.minDelayMinutes.toString();
        _maxDelayCtrl.text = rule.maxDelayMinutes.toString();
        _templates = templates;
        _selectedTemplates
          ..clear()
          ..addAll(rule.templateIds);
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
        _error = 'Không thể tải cấu hình tự động phản hồi: $e';
        _loading = false;
      });
    }
  }

  Future<void> _save() async {
    final businessId = _businessId;
    if (businessId == null || _saving || !_isManager) return;
    final minDelay = int.tryParse(_minDelayCtrl.text.trim()) ?? -1;
    final maxDelay = int.tryParse(_maxDelayCtrl.text.trim()) ?? -1;
    if (minDelay < 5 || maxDelay > 120 || minDelay > maxDelay) {
      setState(() {
        _notice = 'Độ trễ tự nhiên phải nằm trong khoảng 5–120 phút và tối thiểu <= tối đa.';
        _noticeIsSuccess = false;
      });
      return;
    }
    if (_enabled && _selectedTemplates.isEmpty) {
      setState(() {
        _notice = 'Vui lòng chọn ít nhất 1 kịch bản mẫu cảm ơn khi bật quy tắc.';
        _noticeIsSuccess = false;
      });
      return;
    }
    setState(() {
      _saving = true;
      _notice = null;
    });
    try {
      await _api.saveRule(
        businessId,
        branchId: _branchId,
        enabled: _enabled,
        minDelayMinutes: minDelay,
        maxDelayMinutes: maxDelay,
        templateIds: _selectedTemplates.toList(),
      );
      if (!mounted) return;
      setState(() {
        _saving = false;
        _notice = 'Đã lưu quy tắc tự động phản hồi đánh giá 5 sao.';
        _noticeIsSuccess = true;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _saving = false;
        _notice = e.message;
        _noticeIsSuccess = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _saving = false;
        _notice = 'Lưu quy tắc thất bại: $e';
        _noticeIsSuccess = false;
      });
    }
  }

  Future<void> _dryRun() async {
    final businessId = _businessId;
    if (businessId == null || _running || !_isManager) return;
    setState(() {
      _running = true;
      _notice = null;
    });
    try {
      final result = await _api.run(businessId, branchId: _branchId, dryRun: true);
      if (!mounted) return;
      setState(() {
        _lastRun = result;
        _running = false;
        _notice = 'Đã quét ${result.scanned} đánh giá chờ: ${result.eligible} đánh giá 5★ không lời đủ điều kiện.';
        _noticeIsSuccess = true;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _running = false;
        _notice = e.message;
        _noticeIsSuccess = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    return AdminPage(
      title: 'Tự động trả lời đánh giá 5 sao',
      subtitle: 'D4-08 · Tự động chọn ngẫu nhiên lời cảm ơn mẫu cho đánh giá 5 sao không lời nhắn sau độ trễ tự nhiên.',
      actions: Wrap(
        spacing: 8,
        children: [
          if (_isManager)
            OutlinedButton.icon(
              key: const Key('auto-reply-dryrun-button'),
              onPressed: _loading || _running ? null : _dryRun,
              icon: _running
                  ? const SizedBox.square(dimension: 16, child: CircularProgressIndicator(strokeWidth: 2))
                  : const Icon(Icons.play_arrow_outlined, size: 18),
              label: const Text('Kiểm tra thử'),
            ),
          FilledButton.icon(
            key: const Key('auto-reply-save-button'),
            onPressed: !_isManager || _loading || _saving ? null : _save,
            icon: _saving
                ? const SizedBox.square(dimension: 16, child: CircularProgressIndicator(strokeWidth: 2))
                : const Icon(Icons.save_outlined, size: 18),
            label: const Text('Lưu quy tắc'),
          ),
        ],
      ),
      children: [
        if (!_isManager)
          const NoticeBanner(
            type: NoticeType.warning,
            message: 'Bạn chỉ có quyền xem. Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được cấu hình quy tắc này.',
          ),
        if (_notice != null) ...[
          NoticeBanner(
            type: _noticeIsSuccess ? NoticeType.success : NoticeType.error,
            message: _notice!,
          ),
          const SizedBox(height: 12),
        ],
        if (_loading)
          const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()))
        else if (_error != null)
          NoticeBanner(
            type: NoticeType.error,
            message: _error!,
            action: TextButton(onPressed: _load, child: const Text('Thử lại')),
          )
        else ...[
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  SwitchListTile(
                    key: const Key('auto-reply-enabled-switch'),
                    contentPadding: EdgeInsets.zero,
                    title: const Text('Bật tự động phản hồi đánh giá 5★ không lời nhắn (Rating-only)'),
                    subtitle: const Text(
                      'Chỉ áp dụng cho đánh giá 5 sao không có nội dung chữ để đảm bảo phản hồi tự nhiên.',
                    ),
                    value: _enabled,
                    onChanged: _isManager ? (v) => setState(() => _enabled = v) : null,
                  ),
                  const Divider(),
                  const SizedBox(height: 8),
                  Text('Độ trễ tự nhiên trước khi gửi (phút)', style: Theme.of(context).textTheme.titleSmall),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 12,
                    runSpacing: 12,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    children: [
                      SizedBox(
                        width: 170,
                        child: TextField(
                          key: const Key('auto-reply-min-delay'),
                          controller: _minDelayCtrl,
                          enabled: _isManager,
                          keyboardType: TextInputType.number,
                          inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                          decoration: const InputDecoration(
                            labelText: 'Tối thiểu (phút)',
                            border: OutlineInputBorder(),
                            isDense: true,
                          ),
                        ),
                      ),
                      SizedBox(
                        width: 170,
                        child: TextField(
                          key: const Key('auto-reply-max-delay'),
                          controller: _maxDelayCtrl,
                          enabled: _isManager,
                          keyboardType: TextInputType.number,
                          inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                          decoration: const InputDecoration(
                            labelText: 'Tối đa (phút)',
                            border: OutlineInputBorder(),
                            isDense: true,
                          ),
                        ),
                      ),
                      OutlinedButton(
                        key: const Key('auto-reply-preset-15-30'),
                        onPressed: _isManager
                            ? () => setState(() {
                                  _minDelayCtrl.text = '15';
                                  _maxDelayCtrl.text = '30';
                                })
                            : null,
                        child: const Text('Mặc định 15–30 phút'),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 16),
          Card(
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    'Danh sách kịch bản mẫu cảm ơn (${_selectedTemplates.length} đã chọn)',
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                  const SizedBox(height: 4),
                  Text(
                    'Hệ thống sẽ chọn ngẫu nhiên 1 mẫu trong các mẫu bên dưới cho mỗi đánh giá 5 sao không lời nhắn.',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                  const SizedBox(height: 8),
                  if (_templates.isEmpty)
                    const NoticeBanner(message: 'Chưa có mẫu phản hồi nào trong thư viện reply_templates.')
                  else
                    for (final tpl in _templates)
                      CheckboxListTile(
                        key: Key('auto-reply-tpl-${tpl.id}'),
                        contentPadding: EdgeInsets.zero,
                        value: _selectedTemplates.contains(tpl.id),
                        title: Text(tpl.content),
                        subtitle: Text('Nhóm: ${switch (tpl.usage) {
                          'THANK_YOU' => 'Cảm ơn',
                          'APOLOGY' => 'Xin lỗi',
                          'IMPROVEMENT' => 'Tiếp thu góp ý',
                          _ => tpl.usage,
                        }}'),
                        onChanged: _isManager
                            ? (checked) => setState(() {
                                  if (checked == true) {
                                    _selectedTemplates.add(tpl.id);
                                  } else {
                                    _selectedTemplates.remove(tpl.id);
                                  }
                                })
                            : null,
                      ),
                ],
              ),
            ),
          ),
          if (_lastRun != null) ...[
            const SizedBox(height: 16),
            Card(
              key: const Key('auto-reply-run-preview'),
              child: Padding(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Kết quả kiểm tra thử (${_lastRun!.eligible} đánh giá đủ điều kiện)',
                      style: Theme.of(context).textTheme.titleSmall,
                    ),
                    const SizedBox(height: 8),
                    for (final item in _lastRun!.items)
                      ListTile(
                        contentPadding: EdgeInsets.zero,
                        title: Text('${item.reviewerName} · Trễ ${item.delayMinutes} phút'),
                        subtitle: Text(item.chosenReply),
                        trailing: Chip(label: Text(item.status)),
                      ),
                  ],
                ),
              ),
            ),
          ],
        ],
      ],
    );
  }
}
