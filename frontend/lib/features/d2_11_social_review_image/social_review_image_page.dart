import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import 'social_review_api.dart';
import 'svg_downloader.dart';

class SocialReviewImagePage extends StatefulWidget {
  const SocialReviewImagePage({super.key, required this.session});
  final SessionController session;
  @override
  State<SocialReviewImagePage> createState() => _SocialReviewImagePageState();
}

class _SocialReviewImagePageState extends State<SocialReviewImagePage> {
  late final _api = SocialReviewApi(widget.session.api);
  final _quote = TextEditingController();
  List<FiveStarReview> _reviews = [];
  List<SocialReviewPost> _posts = [];
  FiveStarReview? _selected;
  bool _loading = true, _saving = false;
  String? _error;
  String _format = 'SQUARE', _template = 'CLASSIC';
  String? _loadedBranch;
  String get _brand => widget.session.business?.displayName?.trim().isNotEmpty == true
      ? widget.session.business!.displayName! : widget.session.business?.brandName ?? 'CX-SHIELD';
  String get _logo => widget.session.business?.logoUrl ?? '';
  String get _color => widget.session.business?.primaryColor ?? '#1E40AF';

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_branchChanged);
    WidgetsBinding.instance.addPostFrameCallback((_) => _branchChanged());
  }
  @override
  void dispose() {
    widget.session.removeListener(_branchChanged);
    _quote.dispose();
    super.dispose();
  }
  void _branchChanged() {
    final id = widget.session.selectedBranch?.id ?? widget.session.branches.firstOrNull?.id;
    if (id == null) { if (mounted) setState(() { _loading = false; _error = 'Cơ sở chưa có chi nhánh.'; }); return; }
    if (_loadedBranch != id) { _loadedBranch = id; _load(id); }
  }
  Future<void> _load(String id) async {
    setState(() { _loading = true; _error = null; });
    try {
      final values = await Future.wait([_api.reviews(id), _api.posts(id)]);
      if (!mounted || id != _loadedBranch) return;
      setState(() {
        _reviews = values[0] as List<FiveStarReview>;
        _posts = values[1] as List<SocialReviewPost>;
        _selected = _reviews.isEmpty ? null : _reviews.first;
        _quote.text = _selected?.content ?? '';
        _loading = false;
      });
    } catch (e) {
      if (mounted) setState(() { _loading = false; _error = e is ApiException ? e.message : 'Không tải được đánh giá 5 sao.'; });
    }
  }
  String _svg({String? quote}) => buildReviewSvg(
    quote: quote ?? _quote.text, author: _selected?.author ?? 'Khách hàng', brand: _brand,
    format: _format, template: _template, color: _color, logoUrl: _logo,
  );
  Future<void> _create() async {
    final id = _loadedBranch, review = _selected;
    if (id == null || review == null) return;
    setState(() => _saving = true);
    try {
      final post = await _api.create(branchId: id, reviewId: review.id, format: _format,
        template: _template, quote: _quote.text, logoUrl: _logo.isEmpty ? null : _logo, imageSvg: _svg());
      if (!mounted) return;
      setState(() { _posts.insert(0, post); _saving = false; });
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã tạo và lưu ảnh trích dẫn.')));
    } catch (e) {
      if (mounted) setState(() { _saving = false; _error = e is ApiException ? e.message : 'Không lưu được ảnh.'; });
    }
  }
  Future<void> _delete(SocialReviewPost post) async {
    final id = _loadedBranch;
    if (id == null) return;
    try { await _api.delete(id, post.id); if (mounted) setState(() => _posts.removeWhere((p) => p.id == post.id)); }
    catch (e) { if (mounted) ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e is ApiException ? e.message : 'Không xóa được ảnh.'))); }
  }

  @override
  Widget build(BuildContext context) {
    final story = _format == 'STORY';
    return AdminPage(title: 'Trình tạo ảnh đánh giá', subtitle: 'D2-11 · Tạo ảnh trích dẫn đánh giá 5 sao để đăng lên mạng xã hội', children: [
      if (_error != null) ...[Container(padding: const EdgeInsets.all(12), color: Theme.of(context).colorScheme.errorContainer, child: Text(_error!)), const SizedBox(height: 12)],
      if (_loading) const Center(child: Padding(padding: EdgeInsets.all(48), child: CircularProgressIndicator()))
      else if (_reviews.isEmpty) Card(child: Padding(padding: const EdgeInsets.all(24), child: Column(children: [const Icon(Icons.star_border, size: 40), const SizedBox(height: 8), const Text('Chưa có đánh giá 5 sao'), const SizedBox(height: 8), const Text('Đồng bộ đánh giá Google trong màn Đánh giá Google rồi quay lại đây.'), TextButton.icon(onPressed: () => _load(_loadedBranch!), icon: const Icon(Icons.refresh), label: const Text('Tải lại'))])))
      else LayoutBuilder(builder: (context, c) {
        final compact = c.maxWidth < 850;
        final editor = _buildEditor();
        final preview = _buildPreview(story);
        return compact ? Column(children: [editor, const SizedBox(height: 20), preview]) : Row(crossAxisAlignment: CrossAxisAlignment.start, children: [Expanded(flex: 5, child: editor), const SizedBox(width: 24), Expanded(flex: 4, child: preview)]);
      }),
      const SizedBox(height: 28),
      Text('Ảnh đã lưu (${_posts.length})', style: Theme.of(context).textTheme.titleLarge),
      const SizedBox(height: 12),
      if (_posts.isEmpty) const Text('Ảnh bạn tạo sẽ xuất hiện tại đây.') else _savedPosts(),
    ]);
  }

  Widget _savedPosts() => Wrap(
        spacing: 12,
        runSpacing: 12,
        children: _posts.map((post) => SizedBox(
          width: 280,
          child: Card(child: Padding(
            padding: const EdgeInsets.all(14),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(post.format == 'STORY' ? 'Story · 9:16' : 'Bài đăng · 1:1', style: Theme.of(context).textTheme.labelLarge),
              const SizedBox(height: 8),
              Text(post.quote, maxLines: 3, overflow: TextOverflow.ellipsis),
              const SizedBox(height: 12),
              Row(children: [
                TextButton.icon(onPressed: () => downloadSvg(post.imageSvg, 'cx-shield-review-${post.id}.svg'), icon: const Icon(Icons.download), label: const Text('Tải SVG')),
                const Spacer(),
                IconButton(tooltip: 'Xóa', onPressed: () => _delete(post), icon: const Icon(Icons.delete_outline)),
              ]),
            ]),
          )),
        )).toList(),
      );

  Widget _buildEditor() => Card(child: Padding(padding: const EdgeInsets.all(20), child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
    Text('1. Chọn đánh giá 5 sao', style: Theme.of(context).textTheme.titleMedium), const SizedBox(height: 8),
    DropdownButtonFormField<FiveStarReview>(value: _selected, isExpanded: true, decoration: const InputDecoration(border: OutlineInputBorder(), labelText: 'Đánh giá'), items: _reviews.map((r) => DropdownMenuItem(value: r, child: Text('${r.author} · ${r.content.isEmpty ? 'Không có nội dung' : r.content}', maxLines: 1, overflow: TextOverflow.ellipsis))).toList(), onChanged: (value) => setState(() { _selected = value; _quote.text = value?.content ?? ''; })),
    const SizedBox(height: 20), Text('2. Tùy chỉnh ảnh', style: Theme.of(context).textTheme.titleMedium), const SizedBox(height: 8),
    DropdownButtonFormField<String>(value: _format, decoration: const InputDecoration(labelText: 'Tỷ lệ xuất ảnh', border: OutlineInputBorder()), items: const [DropdownMenuItem(value: 'SQUARE', child: Text('Bài đăng Facebook · 1:1')), DropdownMenuItem(value: 'STORY', child: Text('Story · 9:16'))], onChanged: (v) => setState(() => _format = v ?? 'SQUARE')),
    const SizedBox(height: 12), DropdownButtonFormField<String>(value: _template, decoration: const InputDecoration(labelText: 'Khung mẫu', border: OutlineInputBorder()), items: const [DropdownMenuItem(value: 'CLASSIC', child: Text('Sáng thương hiệu')), DropdownMenuItem(value: 'DARK', child: Text('Tối tương phản')), DropdownMenuItem(value: 'MINIMAL', child: Text('Tối giản'))], onChanged: (v) => setState(() => _template = v ?? 'CLASSIC')),
    const SizedBox(height: 12), TextField(controller: _quote, maxLines: 5, maxLength: 1200, decoration: const InputDecoration(labelText: 'Trích dẫn', border: OutlineInputBorder()), onChanged: (_) => setState(() {})),
    const SizedBox(height: 6), Text(_logo.isEmpty ? 'Ảnh dùng tên cơ sở; thêm logo ở Cài đặt thương hiệu để cá nhân hóa.' : 'Đã dùng logo và màu sắc trong Cài đặt thương hiệu.', style: Theme.of(context).textTheme.bodySmall),
    const SizedBox(height: 14), FilledButton.icon(onPressed: _saving ? null : _create, icon: _saving ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2)) : const Icon(Icons.auto_awesome), label: Text(_saving ? 'Đang lưu…' : 'Tạo và lưu ảnh')),
  ])));

  Widget _buildPreview(bool story) => Card(child: Padding(padding: const EdgeInsets.all(20), child: Column(children: [Text('Xem trước', style: Theme.of(context).textTheme.titleMedium), const SizedBox(height: 12), AspectRatio(aspectRatio: story ? 9 / 16 : 1, child: Stack(alignment: Alignment.topCenter, children: [CustomPaint(painter: _ReviewPosterPainter(quote: _quote.text, author: _selected?.author ?? 'Khách hàng', brand: _brand, color: _color, dark: _template == 'DARK', logo: _logo)), if (_logo.isNotEmpty) Positioned(top: story ? 120 : 70, width: 56, height: 56, child: Image.network(_logo, fit: BoxFit.contain, errorBuilder: (_, __, ___) => const SizedBox.shrink()))])), const SizedBox(height: 12), OutlinedButton.icon(onPressed: _quote.text.trim().isEmpty ? null : () => downloadSvg(_svg(), 'cx-shield-review-${_format.toLowerCase()}.svg'), icon: const Icon(Icons.download_outlined), label: const Text('Tải ảnh SVG'))])));
}

class _ReviewPosterPainter extends CustomPainter {
  _ReviewPosterPainter({required this.quote, required this.author, required this.brand, required this.color, required this.dark, required this.logo});
  final String quote, author, brand, color, logo;
  final bool dark;
  @override
  void paint(Canvas canvas, Size size) {
    final ratio = size.width / 1080;
    final bg = dark ? const Color(0xFF111827) : const Color(0xFFF4F7FB);
    final fg = dark ? Colors.white : const Color(0xFF172033);
    final muted = dark ? const Color(0xFFD1D5DB) : const Color(0xFF596579);
    final accent = _color(color);
    canvas.drawRRect(RRect.fromRectAndRadius(Offset.zero & size, const Radius.circular(20)), Paint()..color = bg);
    canvas.drawRRect(RRect.fromRectAndRadius(Rect.fromLTWH(4, 4, size.width - 8, size.height - 8), const Radius.circular(20)), Paint()..color = Colors.transparent..style = PaintingStyle.stroke..strokeWidth = 2..color = accent);
    final center = size.width / 2;
    canvas.drawCircle(Offset(center, size.height * .265), size.width * .063, Paint()..color = accent);
    _text(canvas, '★', Offset(center, size.height * .28), size.width * .07, Colors.white, bold: true, center: true);
    _text(canvas, 'ĐÁNH GIÁ 5 SAO', Offset(center, size.height * .38), size.width * .028, muted, bold: true, center: true);
    final words = quote.trim().split(RegExp(r'\s+'));
    final rows = <String>[]; var row = '';
    for (final word in words) { final candidate = row.isEmpty ? word : '$row $word'; if (candidate.length > (size.height > size.width ? 22 : 34) && row.isNotEmpty) { rows.add(row); row = word; } else { row = candidate; } }
    if (row.isNotEmpty) rows.add(row);
    final shown = rows.take(size.height > size.width ? 9 : 6).toList();
    for (var i = 0; i < shown.length; i++) _text(canvas, shown[i], Offset(center, size.height * .46 + i * size.height * .052), size.width * .038, fg, center: true);
    _text(canvas, '— $author —', Offset(center, size.height * .81), size.width * .03, fg, bold: true, center: true);
    _text(canvas, brand, Offset(center, size.height * .89), size.width * .03, accent, center: true);
  }
  void _text(Canvas canvas, String value, Offset baseline, double size, Color color, {bool bold = false, bool center = false}) {
    final p = TextPainter(text: TextSpan(text: value, style: TextStyle(fontSize: size, color: color, fontWeight: bold ? FontWeight.bold : FontWeight.normal)), textDirection: TextDirection.ltr, maxLines: 1, ellipsis: '…')..layout(maxWidth: 10000);
    p.paint(canvas, Offset(center ? baseline.dx - p.width / 2 : baseline.dx, baseline.dy - p.height / 2));
  }
  Color _color(String hex) { final value = int.tryParse(hex.replaceFirst('#', ''), radix: 16); return value == null ? const Color(0xFF1E40AF) : Color(0xFF000000 | value); }
  @override
  bool shouldRepaint(covariant _ReviewPosterPainter old) => quote != old.quote || author != old.author || brand != old.brand || color != old.color || dark != old.dark || logo != old.logo;
}
