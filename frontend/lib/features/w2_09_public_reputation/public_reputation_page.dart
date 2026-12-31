import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../core/api/api_client.dart';
import '../../core/theme/app_colors.dart';
import 'public_reputation_api.dart';

class PublicReputationPage extends StatefulWidget {
  const PublicReputationPage({super.key, required this.slug, this.api});
  final String slug;
  final PublicReputationApi? api;
  @override
  State<PublicReputationPage> createState() => _PublicReputationPageState();
}

class _PublicReputationPageState extends State<PublicReputationPage> {
  late final _api = widget.api ?? PublicReputationApi(ApiClient());
  PublicReputationProfile? _profile;
  String? _error;
  bool _loading = true;
  @override
  void initState() { super.initState(); _load(); }
  Future<void> _load() async {
    try {
      final profile = await _api.load(widget.slug);
      if (mounted) setState(() { _profile = profile; _loading = false; });
    } on ApiException catch (e) {
      if (mounted) setState(() { _error = e.message; _loading = false; });
    } catch (_) {
      if (mounted) setState(() { _error = 'Không tải được hồ sơ uy tín. Vui lòng thử lại sau.'; _loading = false; });
    }
  }
  Color _brandColor(String value) {
    final hex = value.replaceFirst('#', '');
    final n = int.tryParse(hex, radix: 16);
    return n == null ? const Color(0xFF1E40AF) : Color(0xFF000000 | n);
  }
  Future<void> _openGoogle(String? raw) async {
    if (raw == null) return;
    final uri = Uri.tryParse(raw);
    final host = uri?.host.toLowerCase() ?? '';
    final googleHost = host == 'google.com' || host.endsWith('.google.com') ||
        host == 'goo.gl' || host.endsWith('.goo.gl') || host == 'g.page' || host.endsWith('.g.page');
    if (uri == null || uri.scheme != 'https' || !googleHost) return;
    await launchUrl(uri, mode: LaunchMode.externalApplication);
  }
  Future<void> _copyLink() async {
    final url = Uri.base.resolve('/#/reputation/${Uri.encodeComponent(widget.slug)}').toString();
    await Clipboard.setData(ClipboardData(text: url));
    if (mounted) ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text('Đã sao chép liên kết hồ sơ.')));
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) return const Scaffold(body: Center(child: CircularProgressIndicator()));
    final profile = _profile;
    if (profile == null) return Scaffold(body: Center(child: Padding(padding: const EdgeInsets.all(24), child: Column(mainAxisSize: MainAxisSize.min, children: [const Icon(Icons.store_mall_directory_outlined, size: 48), const SizedBox(height: 12), Text(_error ?? 'Không tìm thấy hồ sơ', textAlign: TextAlign.center), const SizedBox(height: 12), OutlinedButton(onPressed: () { setState(() { _loading = true; _error = null; }); _load(); }, child: const Text('Thử lại'))]))));
    final accent = _brandColor(profile.primaryColor);
    return Scaffold(
      backgroundColor: const Color(0xFFF7F8FA),
      appBar: AppBar(title: const Text('Hồ sơ uy tín'), actions: [IconButton(tooltip: 'Sao chép liên kết', onPressed: _copyLink, icon: const Icon(Icons.link))]),
      body: ListView(children: [
        Container(color: Colors.white, padding: const EdgeInsets.fromLTRB(24, 32, 24, 28), child: Center(child: ConstrainedBox(constraints: const BoxConstraints(maxWidth: 900), child: Row(crossAxisAlignment: CrossAxisAlignment.center, children: [
          if (profile.logoUrl != null && profile.logoUrl!.isNotEmpty) ClipRRect(borderRadius: BorderRadius.circular(16), child: Image.network(profile.logoUrl!, width: 84, height: 84, fit: BoxFit.cover, errorBuilder: (_, __, ___) => _logoFallback(accent))) else _logoFallback(accent),
          const SizedBox(width: 20), Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [Text(profile.name, style: Theme.of(context).textTheme.headlineSmall?.copyWith(fontWeight: FontWeight.bold)), if (profile.industry?.isNotEmpty == true) Padding(padding: const EdgeInsets.only(top: 4), child: Text(profile.industry!, style: Theme.of(context).textTheme.bodyMedium?.copyWith(color: context.colors.textSecondary))), const SizedBox(height: 8), Row(children: [Icon(Icons.verified, color: accent, size: 18), const SizedBox(width: 6), Text('Hồ sơ đánh giá đã xác thực', style: TextStyle(color: accent, fontWeight: FontWeight.w600))])]))
        ])))),
        Center(child: ConstrainedBox(constraints: const BoxConstraints(maxWidth: 900), child: Padding(padding: const EdgeInsets.all(20), child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          Card(
            child: Padding(
              padding: const EdgeInsets.all(24),
              child: Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Column(children: [
                    Text(profile.averageRating.toStringAsFixed(1), style: Theme.of(context).textTheme.displaySmall?.copyWith(fontWeight: FontWeight.bold, color: accent)),
                    const SizedBox(height: 4),
                    _stars(profile.averageRating.round(), accent),
                    const SizedBox(height: 6),
                    Text('điểm đánh giá trung bình', style: Theme.of(context).textTheme.bodyMedium),
                  ]),
                  const SizedBox(width: 48),
                  Container(width: 1, height: 82, color: Theme.of(context).dividerColor),
                  const SizedBox(width: 48),
                  Column(children: [
                    Text('${profile.reviewCount}', style: Theme.of(context).textTheme.displaySmall?.copyWith(fontWeight: FontWeight.bold)),
                    const SizedBox(height: 8),
                    const Text('đánh giá từ khách hàng'),
                  ]),
                ],
              ),
            ),
          ),
          const SizedBox(height: 20),
          if (profile.googleReviewUrl != null) FilledButton.icon(style: FilledButton.styleFrom(backgroundColor: accent, padding: const EdgeInsets.symmetric(vertical: 16)), onPressed: () => _openGoogle(profile.googleReviewUrl), icon: const Icon(Icons.open_in_new), label: const Text('Xem và xác thực trên Google Maps')),
          if (profile.testimonials.isNotEmpty) ...[
            const SizedBox(height: 28), Text('Phản hồi tiêu biểu', style: Theme.of(context).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.bold)), const SizedBox(height: 12),
            ...profile.testimonials.map((review) => Card(margin: const EdgeInsets.only(bottom: 10), child: Padding(padding: const EdgeInsets.all(18), child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [Row(children: [_stars(review.rating, accent), const Spacer(), Text('Google Maps', style: Theme.of(context).textTheme.labelMedium)]), const SizedBox(height: 12), Text('“${review.quote}”', style: Theme.of(context).textTheme.bodyLarge), const SizedBox(height: 10), Text(review.author, style: const TextStyle(fontWeight: FontWeight.w600))])))),
          ],
          if (profile.socialPosts.isNotEmpty) ...[
            const SizedBox(height: 24), Text('Trích dẫn được chia sẻ', style: Theme.of(context).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.bold)), const SizedBox(height: 12),
            ...profile.socialPosts.map((post) => Card(color: _templateBackground(post.format), child: Padding(padding: const EdgeInsets.all(20), child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [Icon(Icons.format_quote, color: accent, size: 30), Text('“${post.quote}”', style: Theme.of(context).textTheme.titleMedium), const SizedBox(height: 10), Text('— ${post.author} · ${profile.brandName}', style: Theme.of(context).textTheme.bodySmall)])))),
          ],
          if (profile.testimonials.isEmpty && profile.socialPosts.isEmpty) const Padding(padding: EdgeInsets.symmetric(vertical: 24), child: Center(child: Text('Hồ sơ này chưa có đánh giá công khai để hiển thị.'))),
          const SizedBox(height: 24), Center(child: TextButton.icon(onPressed: _copyLink, icon: const Icon(Icons.share_outlined), label: const Text('Chia sẻ hồ sơ này'))),
          const SizedBox(height: 12), Center(child: Text('Dữ liệu đánh giá được tổng hợp từ Google Maps.', style: Theme.of(context).textTheme.bodySmall?.copyWith(color: context.colors.textSecondary))),
        ]))))
      ]),
    );
  }

  Widget _logoFallback(Color color) => Container(width: 84, height: 84, decoration: BoxDecoration(color: color.withValues(alpha: .1), borderRadius: BorderRadius.circular(16)), child: Icon(Icons.storefront_outlined, color: color, size: 42));
  Widget _stars(int count, Color color) => Row(mainAxisSize: MainAxisSize.min, children: List.generate(5, (i) => Icon(i < count ? Icons.star_rounded : Icons.star_outline_rounded, size: 20, color: color)));
  Color _templateBackground(String template) => switch (template) { 'DARK' => const Color(0xFFE8EAF0), 'MINIMAL' => Colors.white, _ => const Color(0xFFF1F4FA) };
}
