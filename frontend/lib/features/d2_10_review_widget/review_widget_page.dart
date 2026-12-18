import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../core/config/app_config.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import 'review_widget_api.dart';
import 'review_widget_model.dart';

class ReviewWidgetPage extends StatefulWidget {
  const ReviewWidgetPage({super.key, required this.session, this.api});

  final SessionController session;
  final ReviewWidgetApi? api;

  @override
  State<ReviewWidgetPage> createState() => _ReviewWidgetPageState();
}

class _ReviewWidgetPageState extends State<ReviewWidgetPage> {
  static const _layouts = <String, String>{
    'BADGE': 'Huy hiệu điểm sao',
    'CAROUSEL': 'Carousel đánh giá',
    'GRID': 'Lưới đánh giá',
    'LIST': 'Danh sách đánh giá',
  };

  late final ReviewWidgetApi _api = widget.api ?? ReviewWidgetApi(widget.session.api);
  List<ReviewWidgetModel> _widgets = const [];
  String? _businessId;
  String? _branchId;
  String _layout = 'CAROUSEL';
  int _minRating = 4;
  String? _editingId;
  bool _loading = true;
  bool _saving = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _businessId = widget.session.business?.id;
    _branchId = widget.session.selectedBranch?.id;
    widget.session.addListener(_onSessionChanged);
    WidgetsBinding.instance.addPostFrameCallback((_) => _load());
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    super.dispose();
  }

  void _onSessionChanged() {
    final nextBusiness = widget.session.business?.id;
    if (nextBusiness != _businessId) {
      _businessId = nextBusiness;
      _branchId = widget.session.selectedBranch?.id;
      _load();
    }
  }

  Future<void> _load() async {
    final businessId = _businessId;
    if (businessId == null) {
      if (mounted) setState(() { _loading = false; _error = 'Chưa có cơ sở để cấu hình widget.'; });
      return;
    }
    setState(() { _loading = true; _error = null; });
    try {
      final items = await _api.load(businessId);
      if (!mounted || businessId != _businessId) return;
      setState(() { _widgets = items; _loading = false; });
    } catch (e) {
      if (!mounted) return;
      setState(() { _loading = false; _error = 'Không tải được widget: $e'; });
    }
  }

  Future<void> _save() async {
    final businessId = _businessId;
    if (businessId == null || _saving) return;
    setState(() { _saving = true; _error = null; });
    try {
      if (_editingId == null) {
        await _api.create(businessId, branchId: _branchId, layout: _layout, minRating: _minRating);
      } else {
        await _api.update(businessId, _editingId!, branchId: _branchId, layout: _layout, minRating: _minRating);
      }
      if (!mounted) return;
      setState(() { _saving = false; _editingId = null; });
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã lưu cấu hình widget.')));
      await _load();
    } catch (e) {
      if (mounted) setState(() { _saving = false; _error = 'Lưu widget thất bại: $e'; });
    }
  }

  void _edit(ReviewWidgetModel item) {
    setState(() {
      _editingId = item.id;
      _branchId = item.branchId;
      _layout = _layouts.containsKey(item.layout) ? item.layout : 'CAROUSEL';
      _minRating = item.minRating.clamp(1, 5);
    });
  }

  void _resetForm() {
    setState(() {
      _editingId = null;
      _branchId = widget.session.selectedBranch?.id;
      _layout = 'CAROUSEL';
      _minRating = 4;
    });
  }

  String _embedUrl(ReviewWidgetModel item) {
    final base = AppConfig.apiBaseUrl.replaceFirst(RegExp(r'/$'), '');
    return '$base/api/v1/public/review-widgets/${item.embedToken}/embed';
  }

  String _iframeCode(ReviewWidgetModel item) =>
      '<iframe src="${_embedUrl(item)}" title="Đánh giá khách hàng" width="100%" height="420" loading="lazy" style="border:0;border-radius:12px" referrerpolicy="strict-origin-when-cross-origin"></iframe>';

  Future<void> _copy(String value) async {
    await Clipboard.setData(ClipboardData(text: value));
    if (mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã sao chép mã nhúng.')));
  }

  Future<void> _delete(ReviewWidgetModel item) async {
    final businessId = _businessId;
    if (businessId == null) return;
    final confirm = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Xóa widget?'),
        content: const Text('Các website đang dùng mã nhúng này sẽ không còn hiển thị widget.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(context, false), child: const Text('Hủy')),
          FilledButton(onPressed: () => Navigator.pop(context, true), child: const Text('Xóa')),
        ],
      ),
    );
    if (confirm != true) return;
    try {
      await _api.delete(businessId, item.id);
      if (_editingId == item.id) _resetForm();
      await _load();
    } catch (e) {
      if (mounted) setState(() => _error = 'Xóa widget thất bại: $e');
    }
  }

  @override
  Widget build(BuildContext context) => AdminPage(
        title: 'Widget đánh giá website',
        subtitle: 'D2-10 · Tùy biến huy hiệu, carousel hoặc lưới đánh giá và tạo mã nhúng cho website.',
        actions: IconButton(onPressed: _loading ? null : _load, tooltip: 'Tải lại', icon: const Icon(Icons.refresh)),
        children: [
          if (_error != null) ...[
            _MessageBox(message: _error!, isError: true),
            const SizedBox(height: 12),
          ],
          SectionCard(
            title: _editingId == null ? 'Tạo widget mới' : 'Chỉnh sửa widget',
            subtitle: 'Chọn phạm vi đánh giá, kiểu hiển thị và ngưỡng số sao tối thiểu.',
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              DropdownButtonFormField<String?>(
                key: ValueKey('branch-$_branchId-${widget.session.branches.length}'),
                initialValue: widget.session.branches.any((b) => b.id == _branchId) ? _branchId : null,
                decoration: const InputDecoration(labelText: 'Phạm vi chi nhánh'),
                items: [
                  const DropdownMenuItem<String?>(value: null, child: Text('Toàn bộ cơ sở')),
                  ...widget.session.branches.map((b) => DropdownMenuItem<String?>(value: b.id, child: Text(b.name))),
                ],
                onChanged: _saving ? null : (value) => setState(() => _branchId = value),
              ),
              const SizedBox(height: 14),
              DropdownButtonFormField<String>(
                initialValue: _layout,
                decoration: const InputDecoration(labelText: 'Kiểu hiển thị'),
                items: _layouts.entries.map((e) => DropdownMenuItem(value: e.key, child: Text(e.value))).toList(),
                onChanged: _saving ? null : (value) { if (value != null) setState(() => _layout = value); },
              ),
              const SizedBox(height: 14),
              Text('Chỉ hiển thị từ $_minRating sao trở lên', style: Theme.of(context).textTheme.titleSmall),
              Slider(
                value: _minRating.toDouble(), min: 1, max: 5, divisions: 4,
                label: '$_minRating sao',
                onChanged: _saving ? null : (value) => setState(() => _minRating = value.round()),
              ),
              const SizedBox(height: 8),
              Wrap(spacing: 8, runSpacing: 8, children: [
                FilledButton.icon(
                  onPressed: _saving || _loading ? null : _save,
                  icon: _saving ? const SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2)) : const Icon(Icons.save_outlined),
                  label: Text(_editingId == null ? 'Tạo widget' : 'Lưu thay đổi'),
                ),
                if (_editingId != null) OutlinedButton(onPressed: _saving ? null : _resetForm, child: const Text('Hủy chỉnh sửa')),
              ]),
            ]),
          ),
          const SizedBox(height: 16),
          SectionCard(
            title: 'Widget đã tạo (${_widgets.length})',
            subtitle: 'Sao chép iframe/HTML snippet để nhúng vào website hoặc landing page.',
            child: _loading
                ? const Center(child: Padding(padding: EdgeInsets.all(24), child: CircularProgressIndicator()))
                : _widgets.isEmpty
                    ? const _MessageBox(message: 'Chưa có widget. Tạo widget đầu tiên ở phía trên để lấy mã nhúng.')
                    : Column(children: [for (final item in _widgets) _widgetCard(item)]),
          ),
        ],
      );

  Widget _widgetCard(ReviewWidgetModel item) {
    final branchName = item.branchId == null
        ? 'Toàn bộ cơ sở'
        : widget.session.branches.where((b) => b.id == item.branchId).map((b) => b.name).firstOrNull ?? 'Chi nhánh';
    final code = _iframeCode(item);
    final html = '<div style="max-width:960px;margin:0 auto">$code</div>';
    return Card(
      margin: const EdgeInsets.only(bottom: 12),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Row(children: [
            const Icon(Icons.widgets_outlined),
            const SizedBox(width: 10),
            Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(_layouts[item.layout] ?? item.layout, style: Theme.of(context).textTheme.titleSmall),
              Text('$branchName · từ ${item.minRating} sao', style: Theme.of(context).textTheme.bodySmall),
            ])),
            IconButton(onPressed: () => _edit(item), tooltip: 'Chỉnh sửa', icon: const Icon(Icons.edit_outlined)),
            IconButton(onPressed: () => _delete(item), tooltip: 'Xóa widget', icon: const Icon(Icons.delete_outline)),
          ]),
          const SizedBox(height: 8),
          SelectableText(code, maxLines: 3),
          const SizedBox(height: 8),
          Wrap(spacing: 8, runSpacing: 8, children: [
            OutlinedButton.icon(onPressed: () => _copy(code), icon: const Icon(Icons.code), label: const Text('Sao chép iframe')),
            OutlinedButton.icon(onPressed: () => _copy(html), icon: const Icon(Icons.html), label: const Text('Sao chép HTML snippet')),
            TextButton.icon(
              onPressed: () => launchUrl(Uri.parse(_embedUrl(item)), webOnlyWindowName: '_blank'),
              icon: const Icon(Icons.open_in_new), label: const Text('Xem thử'),
            ),
          ]),
        ]),
      ),
    );
  }
}

class _MessageBox extends StatelessWidget {
  const _MessageBox({required this.message, this.isError = false});
  final String message;
  final bool isError;

  @override
  Widget build(BuildContext context) => Container(
        width: double.infinity,
        padding: const EdgeInsets.all(14),
        decoration: BoxDecoration(
          color: isError ? Colors.red.shade50 : Colors.blueGrey.shade50,
          borderRadius: BorderRadius.circular(12),
        ),
        child: Text(message, style: TextStyle(color: isError ? Colors.red.shade900 : null)),
      );
}
