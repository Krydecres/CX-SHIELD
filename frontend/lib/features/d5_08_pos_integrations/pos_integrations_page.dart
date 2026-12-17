import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'pos_api.dart';
import 'pos_models.dart';
import 'pos_survey_dialog.dart';

/// D5-08: Kết nối POS (E10.1 · SCRUM-284). Mỗi chi nhánh có thể có nhiều kết nối; hoá đơn về qua webhook
/// hoặc được kéo từ KiotViet bằng API.
class PosIntegrationsPage extends StatefulWidget {
  const PosIntegrationsPage({super.key, required this.session, this.api});

  final SessionController session;
  final PosApi? api;

  @override
  State<PosIntegrationsPage> createState() => _PosIntegrationsPageState();
}

class _PosIntegrationsPageState extends State<PosIntegrationsPage> {
  late final PosApi _api = widget.api ?? PosApi(widget.session.api);

  List<PosProviderInfo> _providers = const [];
  List<PosIntegration> _integrations = const [];
  final Map<String, List<PosTransaction>> _transactions = {};
  final Set<String> _busy = {};
  String? _loadedKey;
  bool _loading = false;
  String? _loadError;
  ({String text, NoticeType type})? _notice;

  bool get _canEdit {
    final role = widget.session.membership?.role;
    return role == 'OWNER' || role == 'BRANCH_MANAGER';
  }

  String? get _businessId => widget.session.business?.id;
  String? get _branchId => widget.session.selectedBranch?.id;

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _onSessionChanged();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    super.dispose();
  }

  void _onSessionChanged() {
    final key = '${_businessId ?? ''}/${_branchId ?? ''}';
    if (key == _loadedKey) return;
    _loadedKey = key;
    if (_businessId != null && _branchId != null && _canEdit) {
      _load();
    }
  }

  Future<void> _load() async {
    final businessId = _businessId;
    final branchId = _branchId;
    if (businessId == null || branchId == null) return;
    setState(() {
      _loading = true;
      _loadError = null;
    });
    try {
      final providers = _providers.isEmpty ? await _api.providers() : _providers;
      final integrations = await _api.list(businessId, branchId);
      if (!mounted) return;
      setState(() {
        _providers = providers;
        _integrations = integrations;
        _transactions.removeWhere((id, _) => integrations.every((i) => i.id != id));
      });
    } catch (e) {
      if (!mounted) return;
      setState(() => _loadError = 'Không tải được danh sách kết nối POS: $e');
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  Future<void> _run(String id, Future<void> Function() action) async {
    if (_busy.contains(id)) return;
    setState(() {
      _busy.add(id);
      _notice = null;
    });
    try {
      await action();
    } catch (e) {
      if (mounted) setState(() => _notice = (text: '$e', type: NoticeType.error));
    } finally {
      if (mounted) setState(() => _busy.remove(id));
    }
  }

  Future<void> _openForm([PosIntegration? existing]) async {
    final input = await showDialog<PosIntegrationInput>(
      context: context,
      builder: (context) => _PosIntegrationDialog(providers: _providers, existing: existing),
    );
    if (input == null) return;
    final businessId = _businessId!;
    final branchId = _branchId!;
    await _run(existing?.id ?? '__new__', () async {
      if (existing == null) {
        final created = await _api.create(businessId, branchId, input);
        await _load();
        if (mounted) await _showTokenDialog(created, title: 'Đã tạo kết nối ${created.integration.connectionName}');
      } else {
        await _api.update(businessId, branchId, existing.id, input);
        await _load();
        if (mounted) setState(() => _notice = (text: 'Đã lưu kết nối ${input.connectionName}.', type: NoticeType.success));
      }
    });
  }

  Future<void> _delete(PosIntegration integration) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Xoá kết nối POS?'),
        content: Text(
          'Kết nối "${integration.connectionName}" và ${integration.transactionCount} hoá đơn đã đồng bộ sẽ bị xoá. '
          'POS sẽ không gửi được hoá đơn tới URL cũ nữa.',
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Huỷ')),
          FilledButton(
            key: const Key('pos-delete-confirm'),
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Xoá'),
          ),
        ],
      ),
    );
    if (confirmed != true) return;
    await _run(integration.id, () async {
      await _api.delete(_businessId!, _branchId!, integration.id);
      await _load();
      if (mounted) setState(() => _notice = (text: 'Đã xoá kết nối.', type: NoticeType.success));
    });
  }

  Future<void> _testConnection(PosIntegration integration) => _run(integration.id, () async {
        final result = await _api.testConnection(_businessId!, _branchId!, integration.id);
        await _load();
        if (!mounted) return;
        final branches = result.branches.map((b) => '${b.name} (ID ${b.id})').join(', ');
        setState(() => _notice = (
              text: branches.isEmpty ? result.message : '${result.message} Chi nhánh: $branches.',
              type: result.ok ? NoticeType.success : NoticeType.error,
            ));
      });

  Future<void> _sync(PosIntegration integration) => _run(integration.id, () async {
        final result = await _api.sync(_businessId!, _branchId!, integration.id);
        await _load();
        await _loadTransactions(integration.id);
        if (!mounted) return;
        final extra = result.messages.isEmpty ? '' : ' ${result.messages.join(' ')}';
        setState(() => _notice = (
              text: 'Đã đồng bộ: nhận ${result.received}, lưu ${result.saved}, bỏ qua ${result.skipped}.$extra',
              type: NoticeType.success,
            ));
      });

  Future<void> _registerWebhook(PosIntegration integration) => _run(integration.id, () async {
        final result = await _api.registerWebhook(_businessId!, _branchId!, integration.id);
        await _load();
        if (mounted) await _showTokenDialog(result, title: 'Đã đăng ký webhook trên KiotViet');
      });

  Future<void> _regenerateToken(PosIntegration integration) => _run(integration.id, () async {
        final result = await _api.regenerateToken(_businessId!, _branchId!, integration.id);
        await _load();
        if (mounted) await _showTokenDialog(result, title: 'Đã cấp mã webhook mới');
      });

  Future<void> _testInvoice(PosIntegration integration) => _run(integration.id, () async {
        final created = await _api.createTestInvoice(_businessId!, _branchId!, integration.id);
        await _load();
        await _loadTransactions(integration.id);
        if (mounted) {
          setState(() => _notice = (text: 'Đã tạo hoá đơn thử ${created.invoiceCode}.', type: NoticeType.success));
        }
      });

  Future<void> _openSurvey(PosIntegration integration) async {
    final businessId = widget.session.business?.id;
    final branchId = widget.session.selectedBranch?.id;
    if (businessId == null || branchId == null) return;
    await showDialog<void>(
      context: context,
      builder: (context) => PosSurveyDialog(
        api: _api,
        businessId: businessId,
        branchId: branchId,
        integration: integration,
      ),
    );
  }

  Future<void> _loadTransactions(String integrationId) async {
    final rows = await _api.transactions(_businessId!, _branchId!, integrationId);
    if (mounted) setState(() => _transactions[integrationId] = rows);
  }

  Future<void> _showTokenDialog(PosIntegrationWithToken result, {required String title}) {
    return showDialog<void>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(title),
        content: SizedBox(
          width: 560,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const NoticeBanner(
                message: 'URL webhook chứa mã bí mật và chỉ hiển thị một lần. Sao chép ngay; nếu làm mất, bấm '
                    '"Cấp lại mã webhook".',
                type: NoticeType.warning,
              ),
              const SizedBox(height: AppSpace.md),
              _CopyField(fieldKey: const Key('pos-webhook-url'), label: 'URL webhook', value: result.webhookUrl),
              const SizedBox(height: AppSpace.sm),
              Text(
                result.integration.supportsApi
                    ? 'KiotViet: bấm "Đăng ký webhook KiotViet" để hệ thống tự gửi URL này cho KiotViet '
                        '(cần địa chỉ HTTPS công khai), hoặc dùng "Đồng bộ ngay" để kéo hoá đơn.'
                    : 'Dán URL này vào mục Webhook / Tích hợp của phần mềm POS, chọn sự kiện thanh toán hoá đơn, '
                        'phương thức POST, nội dung JSON.',
                style: Theme.of(context).textTheme.bodySmall,
              ),
            ],
          ),
        ),
        actions: [FilledButton(onPressed: () => Navigator.pop(context), child: const Text('Đã sao chép'))],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final branch = widget.session.selectedBranch;
    return AdminPage(
      title: 'Kết nối POS',
      subtitle: 'E10.1 · Đồng bộ hoá đơn, mã bàn và giờ thanh toán từ phần mềm POS'
          '${branch == null ? '' : ' của ${branch.name}'}.',
      actions: FilledButton.icon(
        key: const Key('pos-add-button'),
        onPressed: !_canEdit || _loading || _providers.isEmpty || _busy.contains('__new__') ? null : () => _openForm(),
        icon: const Icon(Icons.add_link, size: 18),
        label: const Text('Thêm kết nối'),
      ),
      children: [
        if (widget.session.business == null || branch == null)
          const NoticeBanner(message: 'Chọn cơ sở và chi nhánh để cấu hình kết nối POS.', type: NoticeType.warning)
        else if (!_canEdit)
          const NoticeBanner(
            message: 'Chỉ Chủ cơ sở hoặc Quản lý chi nhánh được cấu hình kết nối POS.',
            type: NoticeType.warning,
          )
        else if (_loading && _integrations.isEmpty)
          const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()))
        else if (_loadError != null)
          NoticeBanner(
            message: _loadError!,
            type: NoticeType.error,
            action: TextButton(onPressed: _load, child: const Text('Tải lại')),
          )
        else ...[
          if (_notice != null) ...[
            NoticeBanner(message: _notice!.text, type: _notice!.type),
            const SizedBox(height: AppSpace.lg),
          ],
          if (_integrations.isEmpty)
            const SectionCard(
              title: 'Chưa có kết nối POS',
              subtitle: 'Bấm "Thêm kết nối" để nối KiotViet bằng API, hoặc Sapo / CukCuk / iPOS / POS khác bằng webhook.',
              child: SizedBox.shrink(),
            )
          else
            for (final integration in _integrations) ...[
              _IntegrationCard(
                integration: integration,
                busy: _busy.contains(integration.id),
                transactions: _transactions[integration.id],
                onEdit: () => _openForm(integration),
                onDelete: () => _delete(integration),
                onTest: () => _testConnection(integration),
                onSync: () => _sync(integration),
                onRegisterWebhook: () => _registerWebhook(integration),
                onRegenerateToken: () => _regenerateToken(integration),
                onTestInvoice: () => _testInvoice(integration),
                onShowTransactions: () => _run(integration.id, () => _loadTransactions(integration.id)),
                onSurvey: () => _openSurvey(integration),
              ),
              const SizedBox(height: AppSpace.lg),
            ],
        ],
      ],
    );
  }
}

class _IntegrationCard extends StatelessWidget {
  const _IntegrationCard({
    required this.integration,
    required this.busy,
    required this.transactions,
    required this.onEdit,
    required this.onDelete,
    required this.onTest,
    required this.onSync,
    required this.onRegisterWebhook,
    required this.onRegenerateToken,
    required this.onTestInvoice,
    required this.onShowTransactions,
    required this.onSurvey,
  });

  final PosIntegration integration;
  final bool busy;
  final List<PosTransaction>? transactions;
  final VoidCallback onEdit;
  final VoidCallback onDelete;
  final VoidCallback onTest;
  final VoidCallback onSync;
  final VoidCallback onRegisterWebhook;
  final VoidCallback onRegenerateToken;
  final VoidCallback onTestInvoice;
  final VoidCallback onShowTransactions;
  final VoidCallback onSurvey;

  static const _statusLabels = {
    'PENDING': 'Chờ dữ liệu đầu tiên',
    'CONNECTED': 'Đang kết nối',
    'ERROR': 'Lỗi kết nối',
    'DISABLED': 'Đã tắt',
  };

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final i = integration;
    final enabled = !busy && !i.disabled;
    return SectionCard(
      key: Key('pos-card-${i.id}'),
      title: '${i.connectionName} · ${i.providerLabel}',
      subtitle: '${_statusLabels[i.status] ?? i.status} · ${i.transactionCount} hoá đơn'
          '${i.lastSyncedAt == null ? '' : ' · đồng bộ lúc ${_fmt(i.lastSyncedAt!)}'}'
          '${i.lastConnectedAt == null ? '' : ' · nhận dữ liệu lúc ${_fmt(i.lastConnectedAt!)}'}',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (i.lastError != null) ...[
            NoticeBanner(message: i.lastError!, type: NoticeType.error),
            const SizedBox(height: AppSpace.md),
          ],
          if (i.supportsApi) ...[
            Text('Gian hàng: ${i.externalAccount ?? '—'} · Client ID: ${i.clientId ?? '—'}'
                '${i.externalBranchId == null ? '' : ' · Chi nhánh KiotViet: ${i.externalBranchId}'}'
                ' · Webhook KiotViet: ${i.webhookRegistered ? 'đã đăng ký' : 'chưa đăng ký'}'),
            const SizedBox(height: AppSpace.sm),
          ],
          Text(
            'URL webhook: ${i.webhookUrl ?? '—'}  (mã bắt đầu bằng ${i.inboundTokenPrefix ?? '—'}…)',
            style: theme.textTheme.bodySmall,
          ),
          const SizedBox(height: AppSpace.md),
          Wrap(
            spacing: AppSpace.sm,
            runSpacing: AppSpace.sm,
            children: [
              if (i.supportsApi) ...[
                OutlinedButton.icon(
                  key: Key('pos-test-${i.id}'),
                  onPressed: enabled ? onTest : null,
                  icon: const Icon(Icons.wifi_tethering, size: 18),
                  label: const Text('Kiểm tra kết nối'),
                ),
                FilledButton.tonalIcon(
                  key: Key('pos-sync-${i.id}'),
                  onPressed: enabled ? onSync : null,
                  icon: const Icon(Icons.sync, size: 18),
                  label: const Text('Đồng bộ ngay'),
                ),
                OutlinedButton.icon(
                  key: Key('pos-register-${i.id}'),
                  onPressed: enabled ? onRegisterWebhook : null,
                  icon: const Icon(Icons.webhook, size: 18),
                  label: const Text('Đăng ký webhook KiotViet'),
                ),
              ],
              OutlinedButton.icon(
                key: Key('pos-test-invoice-${i.id}'),
                onPressed: enabled ? onTestInvoice : null,
                icon: const Icon(Icons.receipt_long, size: 18),
                label: const Text('Tạo hoá đơn thử'),
              ),
              OutlinedButton.icon(
                key: Key('pos-transactions-${i.id}'),
                onPressed: busy ? null : onShowTransactions,
                icon: const Icon(Icons.list_alt, size: 18),
                label: const Text('Xem hoá đơn'),
              ),
              TextButton.icon(
                key: Key('pos-regenerate-${i.id}'),
                onPressed: busy ? null : onRegenerateToken,
                icon: const Icon(Icons.key, size: 18),
                label: const Text('Cấp lại mã webhook'),
              ),
              TextButton.icon(
                key: Key('pos-survey-${i.id}'),
                onPressed: busy ? null : onSurvey,
                icon: const Icon(Icons.qr_code_2, size: 18),
                label: const Text('QR trên bill & ZNS'),
              ),
              TextButton.icon(
                key: Key('pos-edit-${i.id}'),
                onPressed: busy ? null : onEdit,
                icon: const Icon(Icons.edit_outlined, size: 18),
                label: const Text('Sửa'),
              ),
              TextButton.icon(
                key: Key('pos-delete-${i.id}'),
                onPressed: busy ? null : onDelete,
                icon: const Icon(Icons.delete_outline, size: 18),
                label: const Text('Xoá'),
              ),
              if (busy) const SizedBox(width: 20, height: 20, child: CircularProgressIndicator(strokeWidth: 2)),
            ],
          ),
          if (transactions != null) ...[
            const SizedBox(height: AppSpace.lg),
            if (transactions!.isEmpty)
              const Text('Chưa có hoá đơn nào.')
            else
              SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                child: DataTable(
                  key: Key('pos-table-${i.id}'),
                  columns: const [
                    DataColumn(label: Text('Mã hoá đơn')),
                    DataColumn(label: Text('Bàn')),
                    DataColumn(label: Text('Thanh toán lúc')),
                    DataColumn(label: Text('Số tiền'), numeric: true),
                    DataColumn(label: Text('Khách')),
                    DataColumn(label: Text('Nguồn')),
                    DataColumn(label: Text('Khảo sát')),
                  ],
                  rows: [
                    for (final t in transactions!)
                      DataRow(cells: [
                        DataCell(Text(t.invoiceCode)),
                        DataCell(Text(t.tableCode ?? '—')),
                        DataCell(Text(t.paidAt == null ? '—' : _fmt(t.paidAt!))),
                        DataCell(Text(_money(t.amount))),
                        DataCell(Text([t.customerName, t.customerPhone].whereType<String>().join(' · ').ifEmpty('—'))),
                        DataCell(Text(_sourceLabel(t.source))),
                        DataCell(Text(posSurveyStatusLabel(t.surveyStatus, t.surveyChannel))),
                      ]),
                  ],
                ),
              ),
          ],
        ],
      ),
    );
  }

  static String _sourceLabel(String source) => switch (source) {
        'SYNC' => 'Đồng bộ API',
        'TEST' => 'Hoá đơn thử',
        _ => 'Webhook',
      };

  static String _money(int value) {
    final digits = value.toString();
    final buffer = StringBuffer();
    for (var i = 0; i < digits.length; i++) {
      if (i > 0 && (digits.length - i) % 3 == 0) buffer.write('.');
      buffer.write(digits[i]);
    }
    return '$bufferđ';
  }

  static String _fmt(DateTime value) =>
      '${value.day.toString().padLeft(2, '0')}/${value.month.toString().padLeft(2, '0')}/${value.year} '
      '${value.hour.toString().padLeft(2, '0')}:${value.minute.toString().padLeft(2, '0')}';
}

extension on String {
  String ifEmpty(String fallback) => isEmpty ? fallback : this;
}

class _CopyField extends StatelessWidget {
  const _CopyField({required this.fieldKey, required this.label, required this.value});

  final Key fieldKey;
  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Expanded(
          child: SelectableText(key: fieldKey, '$label: $value'),
        ),
        IconButton(
          tooltip: 'Sao chép',
          onPressed: () => Clipboard.setData(ClipboardData(text: value)),
          icon: const Icon(Icons.copy, size: 18),
        ),
      ],
    );
  }
}

/// Form thêm / sửa kết nối. Bảng ánh xạ trường lấy mặc định theo POS từ backend và sửa được.
class _PosIntegrationDialog extends StatefulWidget {
  const _PosIntegrationDialog({required this.providers, this.existing});

  final List<PosProviderInfo> providers;
  final PosIntegration? existing;

  @override
  State<_PosIntegrationDialog> createState() => _PosIntegrationDialogState();
}

class _PosIntegrationDialogState extends State<_PosIntegrationDialog> {
  final _formKey = GlobalKey<FormState>();
  late String _provider;
  late final TextEditingController _name;
  late final TextEditingController _retailer;
  late final TextEditingController _clientId;
  final TextEditingController _clientSecret = TextEditingController();
  late final TextEditingController _externalBranch;
  final Map<String, TextEditingController> _mapping = {};
  late bool _enabled;
  bool _showMapping = false;

  PosProviderInfo get _info => widget.providers.firstWhere((p) => p.code == _provider,
      orElse: () => widget.providers.first);

  @override
  void initState() {
    super.initState();
    final e = widget.existing;
    _provider = e?.provider ?? widget.providers.first.code;
    _name = TextEditingController(text: e?.connectionName ?? '');
    _retailer = TextEditingController(text: e?.externalAccount ?? '');
    _clientId = TextEditingController(text: e?.clientId ?? '');
    _externalBranch = TextEditingController(text: e?.externalBranchId ?? '');
    _enabled = !(e?.disabled ?? false);
    _resetMapping(e?.fieldMapping ?? _info.defaultMapping);
  }

  void _resetMapping(Map<String, String> values) {
    for (final key in posMappingLabels.keys) {
      _mapping.putIfAbsent(key, TextEditingController.new).text = values[key] ?? '';
    }
  }

  @override
  void dispose() {
    for (final c in [_name, _retailer, _clientId, _clientSecret, _externalBranch, ..._mapping.values]) {
      c.dispose();
    }
    super.dispose();
  }

  void _submit() {
    if (!_formKey.currentState!.validate()) return;
    String? clean(TextEditingController c) => c.text.trim().isEmpty ? null : c.text.trim();
    Navigator.pop(
      context,
      PosIntegrationInput(
        provider: _provider,
        connectionName: _name.text.trim().isEmpty ? _info.label : _name.text.trim(),
        clientId: _info.supportsApi ? clean(_clientId) : null,
        clientSecret: _info.supportsApi ? clean(_clientSecret) : null,
        externalAccount: _info.supportsApi ? clean(_retailer) : null,
        externalBranchId: clean(_externalBranch),
        fieldMapping: {for (final entry in _mapping.entries) entry.key: entry.value.text.trim()},
        enabled: _enabled,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final editing = widget.existing != null;
    final api = _info.supportsApi;
    String? required(String? value, String message) => value == null || value.trim().isEmpty ? message : null;
    return AlertDialog(
      title: Text(editing ? 'Sửa kết nối POS' : 'Thêm kết nối POS'),
      content: SizedBox(
        width: 560,
        child: Form(
          key: _formKey,
          child: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                DropdownButtonFormField<String>(
                  key: const Key('pos-provider-field'),
                  initialValue: _provider,
                  decoration: const InputDecoration(labelText: 'Phần mềm POS'),
                  items: [
                    for (final p in widget.providers)
                      DropdownMenuItem(value: p.code, child: Text(p.supportsApi ? '${p.label} (có API)' : p.label)),
                  ],
                  onChanged: (value) => setState(() {
                    _provider = value!;
                    _resetMapping(_info.defaultMapping);
                  }),
                ),
                const SizedBox(height: AppSpace.md),
                TextFormField(
                  key: const Key('pos-name-field'),
                  controller: _name,
                  maxLength: 120,
                  decoration: const InputDecoration(labelText: 'Tên kết nối', hintText: 'Ví dụ: Quầy thu ngân tầng 1'),
                ),
                if (api) ...[
                  TextFormField(
                    key: const Key('pos-retailer-field'),
                    controller: _retailer,
                    decoration: const InputDecoration(
                      labelText: 'Tên gian hàng KiotViet *',
                      helperText: 'Phần trước .kiotviet.vn trong địa chỉ cửa hàng, ví dụ "phodemo".',
                    ),
                    validator: (v) => required(v, 'Nhập tên gian hàng KiotViet.'),
                  ),
                  const SizedBox(height: AppSpace.md),
                  TextFormField(
                    key: const Key('pos-client-id-field'),
                    controller: _clientId,
                    decoration: const InputDecoration(
                      labelText: 'Client ID *',
                      helperText: 'KiotViet > Thiết lập cửa hàng > Thiết lập kết nối API.',
                    ),
                    validator: (v) => required(v, 'Nhập Client ID.'),
                  ),
                  const SizedBox(height: AppSpace.md),
                  TextFormField(
                    key: const Key('pos-client-secret-field'),
                    controller: _clientSecret,
                    obscureText: true,
                    decoration: InputDecoration(
                      labelText: editing && widget.existing!.hasClientSecret
                          ? 'Client Secret (để trống = giữ nguyên)'
                          : 'Client Secret *',
                    ),
                    validator: (v) => editing && widget.existing!.hasClientSecret
                        ? null
                        : required(v, 'Nhập Client Secret.'),
                  ),
                  const SizedBox(height: AppSpace.md),
                ],
                TextFormField(
                  key: const Key('pos-external-branch-field'),
                  controller: _externalBranch,
                  decoration: InputDecoration(
                    labelText: 'ID chi nhánh bên POS (tuỳ chọn)',
                    helperText: api
                        ? 'Chỉ nhận hoá đơn của chi nhánh này; bấm "Kiểm tra kết nối" để xem danh sách ID.'
                        : 'Chỉ nhận hoá đơn có ID chi nhánh trùng giá trị này.',
                  ),
                ),
                const SizedBox(height: AppSpace.md),
                SwitchListTile(
                  key: const Key('pos-enabled-switch'),
                  contentPadding: EdgeInsets.zero,
                  title: const Text('Bật kết nối'),
                  value: _enabled,
                  onChanged: (value) => setState(() => _enabled = value),
                ),
                TextButton.icon(
                  key: const Key('pos-mapping-toggle'),
                  onPressed: () => setState(() => _showMapping = !_showMapping),
                  icon: Icon(_showMapping ? Icons.expand_less : Icons.expand_more),
                  label: const Text('Ánh xạ trường dữ liệu hoá đơn'),
                ),
                if (_showMapping) ...[
                  Text(
                    'Đường dẫn trường trong JSON của POS: dùng dấu chấm cho trường con, [*] cho mọi phần tử mảng. '
                    'Không phân biệt hoa thường.',
                    style: Theme.of(context).textTheme.bodySmall,
                  ),
                  const SizedBox(height: AppSpace.sm),
                  for (final entry in posMappingLabels.entries) ...[
                    TextFormField(
                      key: Key('pos-mapping-${entry.key}'),
                      controller: _mapping[entry.key],
                      decoration: InputDecoration(labelText: entry.value, isDense: true),
                      validator: (v) => (entry.key == 'invoiceCode' || entry.key == 'amount')
                          ? required(v, 'Bắt buộc có đường dẫn này.')
                          : null,
                    ),
                    const SizedBox(height: AppSpace.sm),
                  ],
                  Align(
                    alignment: Alignment.centerLeft,
                    child: TextButton(
                      onPressed: () => setState(() => _resetMapping(_info.defaultMapping)),
                      child: Text('Khôi phục mặc định của ${_info.label}'),
                    ),
                  ),
                ],
              ],
            ),
          ),
        ),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(context), child: const Text('Huỷ')),
        FilledButton(key: const Key('pos-save-button'), onPressed: _submit, child: Text(editing ? 'Lưu' : 'Tạo kết nối')),
      ],
    );
  }
}
