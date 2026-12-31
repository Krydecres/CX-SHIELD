import 'package:flutter/material.dart';

import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';

class LoyaltyPage extends StatefulWidget {
  const LoyaltyPage({super.key, required this.session});
  final SessionController session;
  @override
  State<LoyaltyPage> createState() => _LoyaltyPageState();
}

class _LoyaltyPageState extends State<LoyaltyPage> {
  final _surveyPoints = TextEditingController(text: '10');
  final _paymentPoints = TextEditingController(text: '1');
  final _amountPerPoint = TextEditingController(text: '10000');
  bool _surveyEnabled = true, _paymentEnabled = true, _busy = false;
  String? _error, _saved;
  String get _businessId => widget.session.membership?.business.id ?? '';
  bool get _canManage => widget.session.membership?.isOwner ?? false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _surveyPoints.dispose();
    _paymentPoints.dispose();
    _amountPerPoint.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    if (_businessId.isEmpty) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final rows = await widget.session.api.get(
        '/businesses/$_businessId/loyalty/rules',
      ) as List<dynamic>;
      for (final raw in rows) {
        final row = raw as Map<String, dynamic>;
        if (row['trigger_type'] == 'SURVEY_COMPLETED') {
          _surveyPoints.text = '${row['points'] ?? 10}';
          _surveyEnabled = row['enabled'] == true;
        }
        if (row['trigger_type'] == 'PAYMENT_SUCCESS') {
          _paymentPoints.text = '${row['points'] ?? 1}';
          _amountPerPoint.text = '${row['amount_per_point'] ?? 10000}';
          _paymentEnabled = row['enabled'] == true;
        }
      }
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _save() async {
    final survey = int.tryParse(_surveyPoints.text),
        payment = int.tryParse(_paymentPoints.text),
        unit = int.tryParse(_amountPerPoint.text);
    if (survey == null ||
        survey < 0 ||
        payment == null ||
        payment < 0 ||
        unit == null ||
        unit < 0) {
      setState(
        () => _error = 'Điểm và mức chi tiêu phải là số nguyên không âm.',
      );
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
      _saved = null;
    });
    try {
      await widget.session.api.put(
        '/businesses/$_businessId/loyalty/rules/SURVEY_COMPLETED',
        {'points': survey, 'enabled': _surveyEnabled},
      );
      await widget.session.api.put(
        '/businesses/$_businessId/loyalty/rules/PAYMENT_SUCCESS',
        {'points': payment, 'amountPerPoint': unit, 'enabled': _paymentEnabled},
      );
      if (mounted) setState(() => _saved = 'Đã lưu quy tắc tích điểm.');
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => AdminPage(
    title: 'Tích điểm thành viên',
    subtitle: 'Cấu hình điểm tự động theo khảo sát hoàn thành và giao dịch thanh toán.',
    actions: FilledButton.icon(
      onPressed: _busy || !_canManage ? null : _save,
      icon: const Icon(Icons.save_outlined),
      label: const Text('Lưu cấu hình'),
    ),
    children: [
      if (!_canManage)
        const Card(
          child: Padding(
            padding: EdgeInsets.all(16),
            child: Text('Chỉ Chủ cơ sở được thay đổi quy tắc tích điểm.'),
          ),
        ),
      if (_error != null)
        Card(
          color: Theme.of(context).colorScheme.errorContainer,
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Text(_error!),
          ),
        ),
      if (_saved != null)
        Card(
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Text(_saved!),
          ),
        ),
      Card(
        child: Padding(
          padding: const EdgeInsets.all(20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Hoàn thành khảo sát',
                style: Theme.of(context).textTheme.titleMedium,
              ),
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Tự động cộng điểm'),
                value: _surveyEnabled,
                onChanged: _canManage
                    ? (v) => setState(() => _surveyEnabled = v)
                    : null,
              ),
              TextField(
                controller: _surveyPoints,
                enabled: _canManage,
                keyboardType: TextInputType.number,
                decoration: const InputDecoration(
                  labelText: 'Điểm mỗi khảo sát hoàn thành',
                ),
              ),
              const SizedBox(height: 20),
              Text(
                'Thanh toán thành công',
                style: Theme.of(context).textTheme.titleMedium,
              ),
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Tự động cộng điểm'),
                value: _paymentEnabled,
                onChanged: _canManage
                    ? (v) => setState(() => _paymentEnabled = v)
                    : null,
              ),
              TextField(
                controller: _paymentPoints,
                enabled: _canManage,
                keyboardType: TextInputType.number,
                decoration: const InputDecoration(
                  labelText: 'Điểm cho mỗi mức chi tiêu',
                ),
              ),
              TextField(
                controller: _amountPerPoint,
                enabled: _canManage,
                keyboardType: TextInputType.number,
                decoration: const InputDecoration(
                  labelText: 'Mức chi tiêu (VND)',
                ),
              ),
              const SizedBox(height: 8),
              const Text(
                'Ví dụ: 1 điểm cho mỗi 10.000đ thanh toán. Điểm không phụ thuộc số sao.',
              ),
            ],
          ),
        ),
      ),
    ],
  );
}
