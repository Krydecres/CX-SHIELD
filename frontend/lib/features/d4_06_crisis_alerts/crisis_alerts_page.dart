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
  // SCRUM-609 (retest): lỗi riêng từng ô — sửa đúng ô nào thì chỉ lỗi của ô đó
  // tự biến mất, lỗi các ô còn lại giữ nguyên (thay vì một banner chung chung).
  String? _oneStarError;
  String? _timeWindowError;
  String? _percentError;

  bool get _canEdit => widget.session.membership?.canManageFunnel ?? false;

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    // SCRUM-609: bắt đầu sửa input là xóa thông báo cũ ngay, không để banner
    // lỗi/thành công của lần thao tác trước bám trên màn hình. Mỗi ô có listener
    // riêng để tự xóa errorText của chính ô đó khi sửa thành giá trị hợp lệ.
    _oneStarCount.addListener(_onOneStarEdited);
    _timeWindow.addListener(_onTimeWindowEdited);
    _satisfactionThreshold.addListener(_onThresholdEdited);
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

  // SCRUM-609 (retest): tính lại lỗi của đúng ô đang sửa — hợp lệ thì xóa
  // errorText của ô đó ngay; ô khác không bị đụng vào. Chưa từng có lỗi ở ô
  // này (chưa bấm Lưu) thì không tự hiện lỗi mới khi gõ, chỉ xóa banner chung.
  void _onOneStarEdited() {
    _clearNoticeOnEdit();
    if (_oneStarError == null || !mounted) return;
    final nextError = _validateInteger(_oneStarCount.text, min: 1, max: 100);
    if (nextError == _oneStarError) return;
    setState(() => _oneStarError = nextError);
  }

  void _onTimeWindowEdited() {
    _clearNoticeOnEdit();
    if (_timeWindowError == null || !mounted) return;
    final nextError = _validateInteger(_timeWindow.text, min: 1, max: 1440);
    if (nextError == _timeWindowError) return;
    setState(() => _timeWindowError = nextError);
  }

  void _onThresholdEdited() {
    _clearNoticeOnEdit();
    if (_percentError == null || !mounted) return;
    final nextError = _validatePercent(_satisfactionThreshold.text);
    if (nextError == _percentError) return;
    setState(() => _percentError = nextError);
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    _oneStarCount.removeListener(_onOneStarEdited);
    _timeWindow.removeListener(_onTimeWindowEdited);
    _satisfactionThreshold.removeListener(_onThresholdEdited);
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
      _oneStarError = null;
      _timeWindowError = null;
      _percentError = null;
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
    // SCRUM-609 (retest): ghi lỗi vào state từng ô trước khi chặn lưu để
    // errorText hiện đúng ô sai; sửa ô nào thì lỗi ô đó tự mất (listener ở trên).
    final oneStarError = _validateInteger(_oneStarCount.text, min: 1, max: 100);
    final timeWindowError = _validateInteger(_timeWindow.text, min: 1, max: 1440);
    final percentError = _validatePercent(_satisfactionThreshold.text);
    setState(() {
      _oneStarError = oneStarError;
      _timeWindowError = timeWindowError;
      _percentError = percentError;
    });
    if (oneStarError != null || timeWindowError != null || percentError != null) {
      return;
    }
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
                    autovalidateMode: AutovalidateMode.onUserInteraction,
                    decoration: InputDecoration(
                      labelText: 'Số phản hồi 1 sao liên tiếp',
                      helperText:
                          'Ví dụ: 3 phản hồi trong khoảng thời gian đã chọn.',
                      errorText: _oneStarError,
                    ),
                    validator: (value) =>
                        _validateInteger(value, min: 1, max: 100),
                  ),
                  const SizedBox(height: 12),
                  TextFormField(
                    controller: _timeWindow,
                    enabled: _canEdit,
                    keyboardType: TextInputType.number,
                    autovalidateMode: AutovalidateMode.onUserInteraction,
                    decoration: InputDecoration(
                      labelText: 'Khoảng thời gian (phút)',
                      errorText: _timeWindowError,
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
                    autovalidateMode: AutovalidateMode.onUserInteraction,
                    decoration: InputDecoration(
                      labelText: 'Ngưỡng hài lòng (%)',
                      helperText: 'Tỷ lệ đánh giá 4-5 sao thấp hơn mức này sẽ cảnh báo.',
                      errorText: _percentError,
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
