import 'package:flutter/material.dart';

import '../core/api/api_client.dart';
import '../core/theme/app_theme.dart';

class MemberCardScreen extends StatefulWidget {
  const MemberCardScreen({super.key, required this.token, this.apiClient});
  final String token;
  final ApiClient? apiClient;
  @override
  State<MemberCardScreen> createState() => _MemberCardScreenState();
}

class _MemberCardScreenState extends State<MemberCardScreen> {
  late final _api = widget.apiClient ?? ApiClient(accessToken: () => null);
  Map<String, dynamic>? _data;
  bool _loading = true;
  bool _busy = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    if (widget.token.isEmpty) {
      setState(() {
        _error = 'Liên kết thẻ thành viên không hợp lệ.';
        _loading = false;
      });
      return;
    }
    try {
      final value = await _api.get(
        '/public/loyalty-card?token=${Uri.encodeQueryComponent(widget.token)}',
      );
      if (mounted) setState(() => _data = value as Map<String, dynamic>);
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _redeem(Map<String, dynamic> gift) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Đổi quà bằng điểm?'),
        content: Text(
          'Dùng ${gift['points_cost']} điểm để đổi ${gift['name']}?',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Để sau'),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Đổi quà'),
          ),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final result = await _api.post(
        '/public/loyalty-card/redeem?token=${Uri.encodeQueryComponent(widget.token)}',
        {'rewardId': gift['id']},
      ) as Map<String, dynamic>;
      if (!mounted) return;
      await showDialog<void>(
        context: context,
        builder: (context) => AlertDialog(
          title: const Text('Đổi quà thành công'),
          content: SelectableText(
            'Mã voucher: ${result['voucherCode']}\nĐã dùng ${result['pointsSpent']} điểm. Xuất trình mã tại quầy.',
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context),
              child: const Text('Đóng'),
            ),
          ],
        ),
      );
      await _load();
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Thẻ thành viên')),
    body: Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 720),
        child: _loading
            ? const Center(child: CircularProgressIndicator())
            : _error != null && _data == null
            ? _failure()
            : _content(context),
      ),
    ),
  );

  Widget _failure() => Padding(
    padding: const EdgeInsets.all(24),
    child: Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        const Icon(Icons.card_membership_outlined, size: 48),
        const SizedBox(height: 12),
        Text(
          _error ?? 'Không tải được thẻ thành viên.',
          textAlign: TextAlign.center,
        ),
        const SizedBox(height: 12),
        OutlinedButton.icon(
          onPressed: _load,
          icon: const Icon(Icons.refresh),
          label: const Text('Thử lại'),
        ),
      ],
    ),
  );

  Widget _content(BuildContext context) {
    final gifts = (_data?['gifts'] as List<dynamic>? ?? const [])
        .cast<Map<String, dynamic>>();
    final ledger = (_data?['transactions'] as List<dynamic>? ?? const [])
        .cast<Map<String, dynamic>>();
    final tier = _data?['tier'] as Map<String, dynamic>?;
    return ListView(
      padding: const EdgeInsets.all(20),
      children: [
        Card(
          child: Padding(
            padding: const EdgeInsets.all(20),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Xin chào${_data?['customerName'] == null ? '' : ', ${_data!['customerName']}'}',
                  style: Theme.of(context).textTheme.titleLarge,
                ),
                const SizedBox(height: 12),
                Text(
                  '${_data?['points'] ?? 0} điểm',
                  style: Theme.of(context).textTheme.headlineMedium,
                ),
                Text(
                  tier?['name'] as String? ?? 'Hạng thành viên cơ bản',
                  style: Theme.of(context).textTheme.titleMedium,
                ),
                if ((tier?['privileges'] as String?)?.isNotEmpty == true)
                  Text(tier!['privileges'] as String),
              ],
            ),
          ),
        ),
        if (_error != null)
          Card(
            color: Theme.of(context).colorScheme.errorContainer,
            child: Padding(
              padding: const EdgeInsets.all(12),
              child: Text(_error!),
            ),
          ),
        const SizedBox(height: 16),
        Text('Quà đổi điểm', style: Theme.of(context).textTheme.titleLarge),
        if (gifts.isEmpty)
          const Card(
            child: Padding(
              padding: EdgeInsets.all(16),
              child: Text('Hiện chưa có quà tặng đổi điểm.'),
            ),
          ),
        ...gifts.map(
          (gift) => Card(
            child: ListTile(
              leading: const Icon(Icons.card_giftcard),
              title: Text(gift['name'] as String? ?? 'Quà tặng'),
              subtitle: Text(
                '${gift['points_cost'] ?? 0} điểm${gift['conditions'] == null ? '' : ' · ${gift['conditions']}'}',
              ),
              trailing: FilledButton(
                onPressed:
                    _busy ||
                        ((_data?['points'] as num? ?? 0) <
                            (gift['points_cost'] as num? ?? 0))
                    ? null
                    : () => _redeem(gift),
                child: const Text('Đổi'),
              ),
            ),
          ),
        ),
        const SizedBox(height: 20),
        Text('Lịch sử điểm', style: Theme.of(context).textTheme.titleLarge),
        if (ledger.isEmpty)
          const Card(
            child: Padding(
              padding: EdgeInsets.all(16),
              child: Text('Chưa có giao dịch điểm.'),
            ),
          ),
        ...ledger.map(
          (row) => Card(
            child: ListTile(
              leading: Icon(
                (row['points'] as num? ?? 0) < 0
                    ? Icons.redeem
                    : Icons.add_circle_outline,
              ),
              title: Text(
                row['description'] as String? ??
                    row['sourceType'] as String? ??
                    'Giao dịch điểm',
              ),
              trailing: Text(
                '${(row['points'] as num? ?? 0) > 0 ? '+' : ''}${row['points'] ?? 0}',
              ),
              subtitle: Text(_date(row['createdAt'] as String?)),
            ),
          ),
        ),
      ],
    );
  }
}

class MemberCardStandaloneApp extends StatelessWidget {
  const MemberCardStandaloneApp({super.key, required this.token});
  final String token;
  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'Thẻ thành viên',
    theme: AppTheme.light(),
    home: MemberCardScreen(
      token: token,
      apiClient: ApiClient(accessToken: () => null),
    ),
  );
}

String _date(String? value) {
  final date = value == null ? null : DateTime.tryParse(value)?.toLocal();
  if (date == null) return '—';
  return '${date.day.toString().padLeft(2, '0')}/${date.month.toString().padLeft(2, '0')}/${date.year}';
}
