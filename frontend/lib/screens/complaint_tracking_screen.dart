import 'package:flutter/material.dart';

import '../core/api/api_client.dart';
import '../core/theme/app_theme.dart';

class ComplaintTrackingScreen extends StatefulWidget {
  const ComplaintTrackingScreen({
    super.key,
    required this.token,
    this.apiClient,
  });
  final String token;
  final ApiClient? apiClient;
  @override
  State<ComplaintTrackingScreen> createState() =>
      _ComplaintTrackingScreenState();
}

class _ComplaintTrackingScreenState extends State<ComplaintTrackingScreen> {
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
        _error = 'Liên kết theo dõi không hợp lệ.';
        _loading = false;
      });
      return;
    }
    try {
      final data = await _api.get(
        '/public/complaint-tracking?token=${Uri.encodeQueryComponent(widget.token)}',
      );
      if (mounted) setState(() => _data = data as Map<String, dynamic>);
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Theo dõi khiếu nại')),
    body: Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 720),
        child: _loading
            ? const Center(child: CircularProgressIndicator())
            : _error != null
            ? _errorView()
            : _content(context),
      ),
    ),
  );

  Widget _errorView() => Padding(
    padding: const EdgeInsets.all(24),
    child: Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        const Icon(Icons.link_off_outlined, size: 48),
        const SizedBox(height: 12),
        Text(_error!, textAlign: TextAlign.center),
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
    final steps = (_data?['steps'] as List<dynamic>? ?? const [])
        .cast<Map<String, dynamic>>();
    final messages = (_data?['messages'] as List<dynamic>? ?? const [])
        .cast<Map<String, dynamic>>();
    return ListView(
      padding: const EdgeInsets.all(20),
      children: [
        Text(
          _data?['business_name'] as String? ?? 'Khiếu nại của bạn',
          style: Theme.of(context).textTheme.headlineSmall,
        ),
        const SizedBox(height: 6),
        Text(
          'Trạng thái hiện tại: ${_data?['status_label'] ?? 'Đang xác minh'}',
          style: Theme.of(context).textTheme.titleMedium,
        ),
        if ((_data?['summary'] as String?)?.isNotEmpty == true) ...[
          const SizedBox(height: 8),
          Text(_data!['summary'] as String),
        ],
        const SizedBox(height: 20),
        ...steps.map(
          (step) => ListTile(
            leading: Icon(
              step['complete'] == true
                  ? Icons.check_circle
                  : Icons.radio_button_unchecked,
              color: step['complete'] == true ? Colors.green : null,
            ),
            title: Text(step['label'] as String? ?? ''),
          ),
        ),
        const SizedBox(height: 16),
        Text(
          'Cập nhật từ cơ sở',
          style: Theme.of(context).textTheme.titleLarge,
        ),
        if (messages.isEmpty)
          const Card(
            child: Padding(
              padding: EdgeInsets.all(16),
              child: Text(
                'Cơ sở sẽ gửi thông tin tại đây khi tiến độ thay đổi.',
              ),
            ),
          ),
        ...messages.map(
          (message) => Card(
            child: ListTile(
              leading: const Icon(Icons.notifications_outlined),
              title: Text(message['body'] as String? ?? ''),
              subtitle: Text(_date(message['created_at'] as String?)),
            ),
          ),
        ),
      ],
    );
  }
}

class ComplaintTrackingStandaloneApp extends StatelessWidget {
  const ComplaintTrackingStandaloneApp({super.key, required this.token});
  final String token;
  @override
  Widget build(BuildContext context) => MaterialApp(
    title: 'Theo dõi khiếu nại',
    theme: AppTheme.light(),
    home: ComplaintTrackingScreen(
      token: token,
      apiClient: ApiClient(accessToken: () => null),
    ),
  );
}

String _date(String? value) {
  final date = value == null ? null : DateTime.tryParse(value)?.toLocal();
  if (date == null) return '—';
  return '${date.day.toString().padLeft(2, '0')}/${date.month.toString().padLeft(2, '0')}/${date.year} ${date.hour.toString().padLeft(2, '0')}:${date.minute.toString().padLeft(2, '0')}';
}
