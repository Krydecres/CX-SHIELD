import 'package:flutter/material.dart';
import 'package:qr_flutter/qr_flutter.dart';

import '../core/api/api_client.dart';
import '../core/theme/app_theme.dart';

class CustomerPortalScreen extends StatefulWidget {
  const CustomerPortalScreen({super.key, required this.token, this.apiClient});
  final String token;
  final ApiClient? apiClient;

  @override
  State<CustomerPortalScreen> createState() => _CustomerPortalScreenState();
}

class CustomerPortalStandaloneApp extends StatelessWidget {
  const CustomerPortalStandaloneApp({super.key, required this.token});
  final String token;

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'Ví voucher cá nhân',
    theme: AppTheme.light(),
    home: CustomerPortalScreen(
      token: token,
      apiClient: ApiClient(accessToken: () => null),
    ),
  );
}

class _CustomerPortalScreenState extends State<CustomerPortalScreen> {
  late final ApiClient _api =
      widget.apiClient ?? ApiClient(accessToken: () => null);
  Map<String, dynamic>? _data;
  String? _error;
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    if (widget.token.isEmpty) {
      setState(() {
        _error = 'Liên kết cá nhân không hợp lệ.';
        _loading = false;
      });
      return;
    }
    try {
      final value = await _api.get(
        '/public/customer-portal?token=${Uri.encodeQueryComponent(widget.token)}',
      );
      if (mounted) setState(() => _data = value as Map<String, dynamic>);
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Ví voucher của bạn')),
    body: Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 720),
        child: _loading
            ? const Center(child: CircularProgressIndicator())
            : _error != null
            ? _PortalError(message: _error!, onRetry: _load)
            : _content(context),
      ),
    ),
  );

  Widget _content(BuildContext context) {
    final active = (_data?['activeVouchers'] as List<dynamic>? ?? const [])
        .cast<Map<String, dynamic>>();
    final history = (_data?['voucherHistory'] as List<dynamic>? ?? const [])
        .cast<Map<String, dynamic>>();
    final surveys = (_data?['surveyHistory'] as List<dynamic>? ?? const [])
        .cast<Map<String, dynamic>>();
    return ListView(
      padding: const EdgeInsets.all(20),
      children: [
        Text(
          'Voucher còn hạn',
          style: Theme.of(context).textTheme.headlineSmall,
        ),
        const SizedBox(height: 12),
        if (active.isEmpty)
          const Card(
            child: Padding(
              padding: EdgeInsets.all(20),
              child: Text('Bạn chưa có voucher nào còn hạn.'),
            ),
          ),
        ...active.map(
          (voucher) => _VoucherCard(voucher: voucher, active: true),
        ),
        const SizedBox(height: 24),
        Text('Lịch sử voucher', style: Theme.of(context).textTheme.titleLarge),
        if (history.isEmpty)
          const Padding(
            padding: EdgeInsets.all(12),
            child: Text('Chưa có voucher.'),
          ),
        ...history
            .where((v) => v['status'] != 'ACTIVE' || v['expired'] == true)
            .map((voucher) => _VoucherCard(voucher: voucher, active: false)),
        const SizedBox(height: 24),
        Text('Lịch sử khảo sát', style: Theme.of(context).textTheme.titleLarge),
        if (surveys.isEmpty)
          const Padding(
            padding: EdgeInsets.all(12),
            child: Text('Chưa có khảo sát nào.'),
          ),
        ...surveys.map(
          (survey) => Card(
            child: ListTile(
              leading: const Icon(Icons.rate_review_outlined),
              title: Text('${survey['rating']} / 5 sao'),
              subtitle: Text(
                '${survey['brand_name'] ?? 'Khảo sát'} · ${_date(survey['submitted_at'] as String?)}',
              ),
            ),
          ),
        ),
        const SizedBox(height: 28),
        const Text(
          'Đường dẫn cá nhân này cho phép xem thông tin voucher của bạn. Hãy giữ kín tin nhắn chứa liên kết.',
        ),
      ],
    );
  }
}

class _VoucherCard extends StatelessWidget {
  const _VoucherCard({required this.voucher, required this.active});
  final Map<String, dynamic> voucher;
  final bool active;

  @override
  Widget build(BuildContext context) {
    final code = voucher['code'] as String? ?? '';
    final expired = voucher['expired'] == true;
    final status = expired
        ? 'Hết hạn'
        : switch (voucher['status']) {
            'USED' => 'Đã sử dụng',
            'CANCELLED' => 'Đã hủy',
            'EXPIRED' => 'Hết hạn',
            _ => 'Đang hiệu lực',
          };
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(
              voucher['reward_name'] as String? ?? 'Voucher',
              style: Theme.of(context).textTheme.titleMedium,
            ),
            Text(
              '$status · Hạn dùng: ${_date(voucher['expires_at'] as String?)}',
            ),
            if (active) ...[
              const SizedBox(height: 12),
              Center(
                child: QrImageView(
                  data: code,
                  size: 180,
                  semanticsLabel: 'Mã vạch voucher $code',
                ),
              ),
              Center(
                child: SelectableText(
                  code,
                  style: Theme.of(context).textTheme.headlineSmall,
                ),
              ),
              const SizedBox(height: 4),
              const Center(
                child: Text('Đưa mã này cho nhân viên để thanh toán.'),
              ),
            ] else if (code.isNotEmpty)
              Text('Mã: $code'),
          ],
        ),
      ),
    );
  }
}

class _PortalError extends StatelessWidget {
  const _PortalError({required this.message, required this.onRetry});
  final String message;
  final VoidCallback onRetry;
  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.all(24),
    child: Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        const Icon(Icons.link_off_outlined, size: 48),
        const SizedBox(height: 12),
        Text(message, textAlign: TextAlign.center),
        const SizedBox(height: 12),
        OutlinedButton.icon(
          onPressed: onRetry,
          icon: const Icon(Icons.refresh),
          label: const Text('Thử lại'),
        ),
      ],
    ),
  );
}

String _date(String? value) {
  if (value == null) return 'Không giới hạn';
  final date = DateTime.tryParse(value)?.toLocal();
  if (date == null) return '—';
  return '${date.day.toString().padLeft(2, '0')}/${date.month.toString().padLeft(2, '0')}/${date.year}';
}
