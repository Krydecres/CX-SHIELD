import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'crisis_alert_api.dart';

/// D4-06 · Cấu hình ngưỡng cảnh báo khủng hoảng trên alert_rules.
class CrisisAlertsPage extends StatefulWidget {
  const CrisisAlertsPage({super.key, required this.session, this.api});

  final SessionController session;
  final CrisisAlertApi? api;

  @override
  State<CrisisAlertsPage> createState() => _CrisisAlertsPageState();
}

class _CrisisAlertsPageState extends State<CrisisAlertsPage> {
  late final _api = widget.api ?? CrisisAlertApi(widget.session.api);
  final _formKey = GlobalKey<FormState>();
  final _oneStarCount = TextEditingController();
  final _timeWindow = TextEditingController();
  final _satisfactionThreshold = TextEditingController();
  String? _branchId;
  bool _enabled = true;
  bool _loading = true;
  bool _saving = false;
  String? _error;
  String? _notice;
  // SCRUM-609: phân loại thông báo tường minh thay vì đoán tiền tố "Đã lưu"
  // (thông báo lỗi backend bắt đầu bằng "Đã..." từng bị tô thành công xanh).
  bool _noticeIsSuccess = false;

  bool get _canEdit => widget.session.membership?.canManageFunnel ?? false;

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    // SCRUM-609: bắt đầu sửa input là xóa thông báo cũ ngay, không để banner
    // lỗi/thành công của lần thao tác trước bám trên màn hình.
    for (final controller in [_oneStarCount, _timeWindow, _satisfactionThreshold]) {
      controller.addListener(_clearNoticeOnEdit);
    }
    _branchId = widget.session.selectedBranch?.id;
    _load();
  }

  void _clearNoticeOnEdit() {
    if (_notice == null || !mounted) return;
    setState(() {
      _notice = null;
      _noticeIsSuccess = false;
    });
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    for (final controller in [_oneStarCount, _timeWindow, _satisfactionThreshold]) {
      controller.removeListener(_clearNoticeOnEdit);
    }
    _oneStarCount.dispose();
    _timeWindow.dispose();
    _satisfactionThreshold.dispose();
    super.dispose();
  }

  void _onSessionChanged() {
    final nextBranchId = widget.session.selectedBranch?.id;
    if (nextBranchId != _branchId) {
      _branchId = nextBranchId;
      _load();
    }
  }

  Future<void> _load() async {
    final branchId = _branchId;
    setState(() {
      _loading = true;
      _error = null;
      _notice = null;
      _noticeIsSuccess = false;
    });
    if (branchId == null) {
      setState(() => _loading = false);
      return;
    }
    try {
      final config = await _api.load(branchId);
      if (!mounted || branchId != _branchId) return;
      setState(() {
        _oneStarCount.text = config.oneStarCount.toString();
        _timeWindow.text = config.timeWindowMinutes.toString();
        // Audit: giữ nguyên phần thập phân (vd 85.5) thay vì làm tròn thành 86 rồi lưu đè.
        _satisfactionThreshold.text = _formatThreshold(config.satisfactionThreshold);
        _enabled = config.enabled;
        _loading = false;
      });
    } on ApiException catch (e) {
      if (!mounted || branchId != _branchId) return;
      setState(() {
        _error = e.message;
        _loading = false;
      });
    } catch (e) {
      if (!mounted || branchId != _branchId) return;
      setState(() {
        _error = 'Không thể tải ngưỡng cảnh báo: $e';
        _loading = false;
      });
    }
  }

  Future<void> _save() async {
    if (_saving) return;
    if (!_formKey.currentState!.validate() || _branchId == null) return;
    setState(() {
      _saving = true;
      _notice = null;
      _noticeIsSuccess = false;
    });
    try {
      await _api.save(
        _branchId!,
        oneStarCount: int.parse(_oneStarCount.text),
        timeWindowMinutes: int.parse(_timeWindow.text),
        satisfactionThreshold: double.parse(_satisfactionThreshold.text),
        enabled: _enabled,
      );
      if (mounted) {
        setState(() {
          _notice = 'Đã lưu ngưỡng cảnh báo khủng hoảng.';
          _noticeIsSuccess = true;
        });
      }
    } on ApiException catch (e) {
      if (mounted) {
        setState(() {
          _notice = e.message;
          _noticeIsSuccess = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _notice = 'Không thể lưu ngưỡng cảnh báo: $e';
          _noticeIsSuccess = false;
        });
      }
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  /// Hiển thị ngưỡng %: bỏ ".0" khi nguyên, giữ thập phân thật (85.5 không thành 86).
  static String _formatThreshold(double value) =>
      value == value.truncateToDouble() ? value.toInt().toString() : value.toString();

  @override
  Widget build(BuildContext context) => AdminPage(
    title: 'Ngưỡng cảnh báo khủng hoảng',
    subtitle: 'D4-06 · Cảnh báo khi nhiều phản hồi 1 sao hoặc tỷ lệ hài lòng giảm dưới ngưỡng.',
    actions: OutlinedButton.icon(
      onPressed: _loading ? null : _load,
      icon: const Icon(Icons.refresh, size: 18),
      label: const Text('Tải lại'),
    ),
    children: [
      if (_branchId == null)
        const NoticeBanner(
          message: 'Chọn chi nhánh để cấu hình cảnh báo.',
          type: NoticeType.warning,
        )
      else if (_loading)
        const Padding(
          padding: EdgeInsets.all(40),
          child: Center(child: CircularProgressIndicator()),
        )
      else if (_error != null)
        NoticeBanner(
          message: _error!,
          type: NoticeType.error,
          action: TextButton(onPressed: _load, child: const Text('Thử lại')),
        )
      else ...[
        if (!_canEdit)
          const NoticeBanner(
            message: 'Bạn chỉ có quyền xem. Chủ cơ sở hoặc Quản lý chi nhánh mới được cập nhật ngưỡng.',
            type: NoticeType.warning,
          ),
        Card(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Form(
              key: _formKey,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  SwitchListTile(
                    contentPadding: EdgeInsets.zero,
                    title: const Text('Bật cảnh báo khủng hoảng'),
                    value: _enabled,
                    onChanged: _canEdit
                        ? (value) => setState(() {
                            _enabled = value;
                            // SCRUM-609: đổi input là xóa thông báo cũ.
                            _notice = null;
                            _noticeIsSuccess = false;
                          })
                        : null,
                  ),
                  const SizedBox(height: 12),
                  TextFormField(
                    controller: _oneStarCount,
                    enabled: _canEdit,
                    keyboardType: TextInputType.number,
                    decoration: const InputDecoration(
                      labelText: 'Số phản hồi 1 sao liên tiếp',
                      helperText:
                          'Ví dụ: 3 phản hồi trong khoảng thời gian đã chọn.',
                    ),
                    validator: (value) =>
                        _validateInteger(value, min: 1, max: 100),
                  ),
                  const SizedBox(height: 12),
                  TextFormField(
                    controller: _timeWindow,
                    enabled: _canEdit,
                    keyboardType: TextInputType.number,
                    decoration: const InputDecoration(
                      labelText: 'Khoảng thời gian (phút)',
                    ),
                    validator: (value) =>
                        _validateInteger(value, min: 1, max: 1440),
                  ),
                  const SizedBox(height: 12),
                  TextFormField(
                    controller: _satisfactionThreshold,
                    enabled: _canEdit,
                    keyboardType: const TextInputType.numberWithOptions(
                      decimal: true,
                    ),
                    decoration: const InputDecoration(
                      labelText: 'Ngưỡng hài lòng (%)',
                      helperText: 'Tỷ lệ đánh giá 4-5 sao thấp hơn mức này sẽ cảnh báo.',
                    ),
                    validator: _validatePercent,
                  ),
                  if (_notice != null) ...[
                    const SizedBox(height: 16),
                    NoticeBanner(
                      message: _notice!,
                      type: _noticeIsSuccess
                          ? NoticeType.success
                          : NoticeType.error,
                    ),
                  ],
                  const SizedBox(height: 20),
                  Align(
                    alignment: Alignment.centerRight,
                    child: FilledButton.icon(
                      onPressed: !_canEdit || _saving ? null : _save,
                      icon: _saving
                          ? const SizedBox.square(
                              dimension: 18,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : const Icon(Icons.save_outlined),
                      label: const Text('Lưu ngưỡng'),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ],
    ],
  );
}

String? _validateInteger(String? value, {required int min, required int max}) {
  final parsed = int.tryParse(value?.trim() ?? '');
  if (parsed == null || parsed < min || parsed > max) {
    return 'Nhập số nguyên từ $min đến $max.';
  }
  return null;
}

String? _validatePercent(String? value) {
  final parsed = double.tryParse(value?.trim() ?? '');
  if (parsed == null || parsed < 0 || parsed > 100) {
    return 'Nhập tỷ lệ từ 0 đến 100%.';
  }
  return null;
}
