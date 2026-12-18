import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:qr_flutter/qr_flutter.dart';

import '../../core/api/api_client.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'pos_api.dart';
import 'pos_models.dart';

/// SCRUM-285 (E10.2): QR động in trên bill và tin Zalo ZNS khảo sát sau thanh toán cho một kết nối POS.
class PosSurveyDialog extends StatefulWidget {
  const PosSurveyDialog({
    super.key,
    required this.api,
    required this.businessId,
    required this.branchId,
    required this.integration,
  });

  final PosApi api;
  final String businessId;
  final String branchId;
  final PosIntegration integration;

  @override
  State<PosSurveyDialog> createState() => _PosSurveyDialogState();
}

class _PosSurveyDialogState extends State<PosSurveyDialog> {
  PosSurveySettings? _settings;
  String _mode = 'BILL_QR';
  bool _smsFallback = true;
  final _delay = TextEditingController(text: '0');
  final _template = TextEditingController();
  String? _error;
  String? _saved;
  bool _loading = true;
  bool _saving = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _delay.dispose();
    _template.dispose();
    super.dispose();
  }

  void _apply(PosSurveySettings s) {
    _settings = s;
    _mode = s.surveyMode;
    _smsFallback = s.smsFallback;
    _delay.text = '${s.delayMinutes}';
    _template.text = s.messageTemplate;
  }

  Future<void> _load() async {
    try {
      final s = await widget.api.surveySettings(widget.businessId, widget.branchId, widget.integration.id);
      if (mounted) setState(() => _apply(s));
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _save() async {
    final delay = int.tryParse(_delay.text.trim());
    if (delay == null) {
      setState(() => _error = 'Thời gian chờ phải là số phút.');
      return;
    }
    setState(() {
      _saving = true;
      _error = null;
      _saved = null;
    });
    try {
      final s = await widget.api.saveSurveySettings(
        widget.businessId,
        widget.branchId,
        widget.integration.id,
        surveyMode: _mode,
        delayMinutes: delay,
        smsFallback: _smsFallback,
        messageTemplate: _template.text.trim(),
      );
      if (mounted) {
        setState(() {
          _apply(s);
          _saved = 'Đã lưu cấu hình khảo sát.';
        });
      }
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  bool get _usesQr => _mode == 'BILL_QR' || _mode == 'BOTH';
  bool get _usesZns => _mode == 'ZNS' || _mode == 'BOTH';

  @override
  Widget build(BuildContext context) {
    final s = _settings;
    return AlertDialog(
      title: Text('Khảo sát sau thanh toán · ${widget.integration.connectionName.isEmpty ? widget.integration.providerLabel : widget.integration.connectionName}'),
      content: SizedBox(
        width: 620,
        child: _loading
            ? const Padding(padding: EdgeInsets.all(32), child: Center(child: CircularProgressIndicator()))
            : SingleChildScrollView(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    DropdownButtonFormField<String>(
                      key: const Key('pos-survey-mode'),
                      initialValue: _mode,
                      isExpanded: true,
                      decoration: const InputDecoration(labelText: 'Hình thức'),
                      items: [
                        for (final e in posSurveyModes.entries) DropdownMenuItem(value: e.key, child: Text(e.value)),
                      ],
                      onChanged: (v) => setState(() => _mode = v ?? _mode),
                    ),
                    if (s != null && _usesQr) ...[
                      const SizedBox(height: AppSpace.lg),
                      Text('QR trên bill', style: Theme.of(context).textTheme.titleSmall),
                      const SizedBox(height: AppSpace.sm),
                      const Text(
                        'Trong mẫu in hoá đơn của POS, thêm mã QR có nội dung là đường dẫn dưới đây, thay '
                        '{MÃ_HOÁ_ĐƠN} bằng biến mã hoá đơn của POS (KiotViet: {Ma_Don_Hang}). Khách quét sẽ mở khảo sát '
                        'gắn với đúng hoá đơn, ca và thu ngân.',
                      ),
                      const SizedBox(height: AppSpace.sm),
                      _Copy(label: 'Mẫu đường dẫn', value: s.billUrlPattern, fieldKey: const Key('pos-survey-pattern')),
                      const SizedBox(height: AppSpace.md),
                      Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Container(
                            color: Colors.white,
                            padding: const EdgeInsets.all(8),
                            child: QrImageView(data: s.sampleUrl, size: 132, key: const Key('pos-survey-qr')),
                          ),
                          const SizedBox(width: AppSpace.lg),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text('Xem trước QR in trên bill ${s.sampleInvoiceCode}'),
                                const SizedBox(height: AppSpace.sm),
                                _Copy(label: 'Đường dẫn', value: s.sampleUrl),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ],
                    if (s != null && _usesZns) ...[
                      const SizedBox(height: AppSpace.lg),
                      Text('Tin Zalo ZNS', style: Theme.of(context).textTheme.titleSmall),
                      const SizedBox(height: AppSpace.sm),
                      if (!s.znsConfigured)
                        NoticeBanner(
                          type: NoticeType.warning,
                          message: s.smsConfigured
                              ? 'Máy chủ chưa có khoá Zalo ZNS (ZALO_ZNS_TOKEN / ZALO_ZNS_TEMPLATE_ID); tin sẽ chuyển sang SMS nếu bật dự phòng.'
                              : 'Máy chủ chưa có khoá Zalo ZNS và SMS. Tin vẫn được xếp hàng nhưng sẽ báo lỗi "chưa cấu hình" cho tới khi thêm khoá vào backend/.env.',
                        ),
                      const SizedBox(height: AppSpace.sm),
                      TextField(
                        key: const Key('pos-survey-delay'),
                        controller: _delay,
                        keyboardType: TextInputType.number,
                        inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                        decoration: const InputDecoration(labelText: 'Gửi sau khi thanh toán (phút, 0 = ngay)'),
                      ),
                      const SizedBox(height: AppSpace.sm),
                      TextField(
                        key: const Key('pos-survey-template'),
                        controller: _template,
                        maxLines: 3,
                        decoration: const InputDecoration(
                          labelText: 'Nội dung tin',
                          helperText: 'Biến: {brand} {branch} {customer} {invoice} {link} — bắt buộc có {link}',
                        ),
                      ),
                      SwitchListTile(
                        contentPadding: EdgeInsets.zero,
                        value: _smsFallback,
                        onChanged: (v) => setState(() => _smsFallback = v),
                        title: const Text('Gửi SMS khi Zalo ZNS thất bại'),
                      ),
                    ],
                    if (_error != null) ...[
                      const SizedBox(height: AppSpace.md),
                      NoticeBanner(type: NoticeType.error, message: _error!),
                    ],
                    if (_saved != null) ...[
                      const SizedBox(height: AppSpace.md),
                      NoticeBanner(type: NoticeType.success, message: _saved!),
                    ],
                  ],
                ),
              ),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(context), child: const Text('Đóng')),
        FilledButton(
          key: const Key('pos-survey-save'),
          onPressed: _loading || _saving || _settings == null ? null : _save,
          child: const Text('Lưu cấu hình'),
        ),
      ],
    );
  }
}

class _Copy extends StatelessWidget {
  const _Copy({required this.label, required this.value, this.fieldKey});

  final String label;
  final String value;
  final Key? fieldKey;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Expanded(child: SelectableText('$label: $value', key: fieldKey)),
        IconButton(
          tooltip: 'Sao chép $label',
          onPressed: () => Clipboard.setData(ClipboardData(text: value)),
          icon: const Icon(Icons.copy, size: 18),
        ),
      ],
    );
  }
}
