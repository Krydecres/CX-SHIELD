import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/form_label.dart';
import '../../core/widgets/notice_banner.dart';
import '../d3_02_onboarding/onboarding_validators.dart';
import 'help_center_api.dart';

/// SCRUM-469 / E33.1 — D6-04 Trung tâm Trợ giúp & Kho Tri thức theo ngành.
class HelpCenterPage extends StatefulWidget {
  const HelpCenterPage({super.key, required this.session});

  final SessionController session;

  @override
  State<HelpCenterPage> createState() => _HelpCenterPageState();
}

class _HelpCenterPageState extends State<HelpCenterPage> {
  late final HelpCenterApi _api;
  final _search = TextEditingController();
  List<HelpArticle> _articles = const [];
  List<String> _categories = const [];
  List<String> _industries = const [];
  List<String> _screens = const [];
  String? _category;
  String? _industry;
  String? _screen;
  HelpArticle? _selected;
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _api = HelpCenterApi(ApiClient());
    _load();
  }

  @override
  void dispose() {
    _search.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final results = await Future.wait([
        _api.search(query: _search.text, category: _category, industry: _industry, screenCode: _screen),
        _api.categories(),
        _api.search(),
      ]);
      final all = results[2] as List<HelpArticle>;
      if (!mounted) return;
      setState(() {
        _articles = results[0] as List<HelpArticle>;
        _categories = results[1] as List<String>;
        _industries = all.map((a) => a.industry).whereType<String>().toSet().toList()..sort();
        _screens = all.map((a) => a.screenCode).whereType<String>().toSet().toList()..sort();
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.toString();
        _loading = false;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    return AdminPage(
      title: 'Trung tâm Trợ giúp',
      subtitle: 'D6-04 · Tra cứu hướng dẫn theo ngành, màn hình và danh mục.',
      actions: OutlinedButton.icon(
        onPressed: _load,
        icon: const Icon(Icons.refresh_outlined, size: 18),
        label: const Text('Tải lại'),
      ),
      children: [
        if (_error != null) ...[
          NoticeBanner(message: _error!, type: NoticeType.error),
          const SizedBox(height: AppSpace.lg),
        ],
        TextField(
          controller: _search,
          decoration: const InputDecoration(
            prefixIcon: Icon(Icons.search),
            hintText: 'Tìm kiếm bài viết, ví dụ: QR, Google, hóa đơn',
            border: OutlineInputBorder(),
          ),
          onSubmitted: (_) => _load(),
        ),
        const SizedBox(height: AppSpace.md),
        _filterRow('Danh mục', _categories, _category, (v) => _category = v),
        const SizedBox(height: AppSpace.sm),
        _industryDropdown(),
        const SizedBox(height: AppSpace.sm),
        _filterRow('Màn hình', _screens, _screen, (v) => _screen = v),
        const SizedBox(height: AppSpace.xl),
        if (_loading)
          const Center(child: Padding(padding: EdgeInsets.all(AppSpace.xxl), child: CircularProgressIndicator()))
        else if (_selected != null)
          _articleDetail(colors)
        else if (_articles.isEmpty)
          const Card(
            child: Padding(
              padding: EdgeInsets.all(AppSpace.xl),
              child: Text('Không tìm thấy bài viết phù hợp.'),
            ),
          )
        else
          Card(
            child: Column(
              children: [
                for (final article in _articles)
                  ListTile(
                    leading: Icon(Icons.article_outlined, color: colors.accent),
                    title: Text(article.title),
                    subtitle: Text([
                      article.category,
                      if (article.industry != null) article.industry!,
                      if (article.screenCode != null) article.screenCode!,
                    ].join(' · ')),
                    trailing: const Icon(Icons.chevron_right),
                    onTap: () => setState(() => _selected = article),
                  ),
              ],
            ),
          ),
      ],
    );
  }

  Widget _industryDropdown() {
    final available = _industries.isEmpty
        ? const <String>[]
        : industries.where(_industries.contains).toList();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text('Ngành', style: Theme.of(context).textTheme.bodySmall),
        const SizedBox(height: AppSpace.xs),
        SizedBox(
          width: 260,
          child: DropdownButtonFormField<String?>(
            initialValue: _industry,
            isExpanded: true,
            decoration: const InputDecoration(
              prefixIcon: Icon(Icons.business_outlined, size: 18),
              border: OutlineInputBorder(),
              contentPadding: EdgeInsets.symmetric(horizontal: AppSpace.md, vertical: AppSpace.sm),
            ),
            hint: const Text('Tất cả ngành'),
            onChanged: (value) {
              setState(() => _industry = value);
              _load();
            },
            items: [
              const DropdownMenuItem<String?>(value: null, child: Text('Tất cả ngành')),
              for (final industry in available)
                DropdownMenuItem<String?>(value: industry, child: Text(industry)),
            ],
          ),
        ),
      ],
    );
  }

  Widget _filterRow(String label, List<String> options, String? selected, void Function(String?) onSelect) {
    if (options.isEmpty) return const SizedBox.shrink();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(label, style: Theme.of(context).textTheme.bodySmall),
        const SizedBox(height: AppSpace.xs),
        Wrap(
          spacing: AppSpace.sm,
          children: [
            ChoiceChip(
              label: const Text('Tất cả'),
              selected: selected == null,
              onSelected: (_) {
                setState(() => onSelect(null));
                _load();
              },
            ),
            for (final option in options)
              ChoiceChip(
                label: Text(option),
                selected: selected == option,
                onSelected: (_) {
                  setState(() => onSelect(option));
                  _load();
                },
              ),
          ],
        ),
      ],
    );
  }

  Widget _articleDetail(AppColors colors) {
    final article = _selected!;
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.xl),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            TextButton.icon(
              onPressed: () => setState(() => _selected = null),
              icon: const Icon(Icons.arrow_back, size: 18),
              label: const Text('Danh sách'),
            ),
            Text(article.title, style: Theme.of(context).textTheme.headlineSmall),
            const SizedBox(height: AppSpace.sm),
            Text(
              [article.category, if (article.industry != null) article.industry!, if (article.screenCode != null) article.screenCode!]
                  .join(' · '),
              style: Theme.of(context).textTheme.bodySmall?.copyWith(color: colors.textSecondary),
            ),
            const Divider(height: AppSpace.xl),
            Text(article.content ?? article.bodyMarkdown ?? 'Bài viết này chưa có nội dung.'),
            if (article.videoUrl != null && article.videoUrl!.isNotEmpty) ...[
              const SizedBox(height: AppSpace.lg),
              const FormLabel('Video hướng dẫn'),
              const SizedBox(height: AppSpace.xs),
              OutlinedButton.icon(
                onPressed: () => _launchVideo(article.videoUrl!),
                icon: const Icon(Icons.play_circle_outline, size: 18),
                label: Text(
                  article.videoTitle != null && article.videoTitle!.isNotEmpty
                      ? article.videoTitle!
                      : 'Xem video hướng dẫn',
                ),
              ),
            ],
            const SizedBox(height: AppSpace.md),
            const FormLabel('Đường dẫn'),
            SelectableText('help/${article.slug}'),
          ],
        ),
      ),
    );
  }

  Future<void> _launchVideo(String url) async {
    final uri = Uri.tryParse(url);
    var opened = false;
    if (uri != null) {
      opened = await launchUrl(uri, mode: LaunchMode.externalApplication);
    }
    if (opened || !mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(content: Text('Không mở được video hướng dẫn.')),
    );
  }
}
