import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/form_label.dart';
import '../../core/widgets/notice_banner.dart';
import 'advanced_survey_api.dart';
import 'advanced_survey_models.dart';

/// EPIC 33 — D1-01 trình tạo khảo sát, D1-02 NPS, D1-03 A/B test.
class AdvancedSurveyPage extends StatefulWidget {
  const AdvancedSurveyPage({super.key, required this.session, this.initialTab = 0});

  final SessionController session;
  final int initialTab;

  @override
  State<AdvancedSurveyPage> createState() => _AdvancedSurveyPageState();
}

class _AdvancedSurveyPageState extends State<AdvancedSurveyPage> with SingleTickerProviderStateMixin {
  late final TabController _tabs;
  late final AdvancedSurveyApi _api;

  bool _loading = true;
  bool _busy = false;
  String? _error;
  String? _info;

  List<SurveyTemplate> _templates = const [];
  SurveyTemplateDetail? _detail;
  NpsAnalytics? _nps;
  String _npsGroupBy = 'BRANCH';
  List<AbTest> _abTests = const [];
  AbTest? _selectedAbTest;
  List<AbVariant> _variants = const [];
  List<VariantMetrics> _metrics = const [];

  final _templateName = TextEditingController();
  final _templateDisplay = TextEditingController();
  final _templateIndustry = TextEditingController();
  final _questionName = TextEditingController();
  final _questionLabel = TextEditingController();
  final _questionOptions = TextEditingController();
  String _questionType = 'SINGLE';
  final _abName = TextEditingController();
  final _variantLabel = TextEditingController();
  final _variantName = TextEditingController();
  final _variantTitle = TextEditingController();

  String? get _businessId => widget.session.business?.id;
  bool get _isOwner => (widget.session.membership?.role ?? '').toUpperCase() == 'OWNER';

  @override
  void initState() {
    super.initState();
    _tabs = TabController(length: 3, vsync: this, initialIndex: widget.initialTab.clamp(0, 2));
    _api = AdvancedSurveyApi(ApiClient());
    _loadAll();
  }

  @override
  void dispose() {
    _tabs.dispose();
    for (final c in [
      _templateName,
      _templateDisplay,
      _templateIndustry,
      _questionName,
      _questionLabel,
      _questionOptions,
      _abName,
      _variantLabel,
      _variantName,
      _variantTitle,
    ]) {
      c.dispose();
    }
    super.dispose();
  }

  Future<void> _loadAll() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    final bizId = _businessId;
    if (bizId == null) {
      setState(() {
        _loading = false;
        _error = 'Chưa chọn cơ sở. Vui lòng chọn chi nhánh trước.';
      });
      return;
    }
    try {
      final results = await Future.wait([
        _api.listTemplates(bizId),
        _api.getNpsAnalytics(bizId, groupBy: _npsGroupBy),
        _api.listAbTests(bizId),
      ]);
      if (!mounted) return;
      setState(() {
        _templates = results[0] as List<SurveyTemplate>;
        _nps = results[1] as NpsAnalytics;
        _abTests = results[2] as List<AbTest>;
        _detail = _templates.isEmpty ? null : _detail;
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

  Future<void> _runFuture(Future<void> Function() action, {String? successMessage}) async {
    setState(() {
      _busy = true;
      _error = null;
      _info = null;
    });
    try {
      await action();
      if (successMessage != null && mounted) setState(() => _info = successMessage);
    } catch (e) {
      if (mounted) setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _openTemplate(String id) async {
    await _runFuture(() async {
      final detail = await _api.getTemplateDetail(id);
      if (mounted) setState(() => _detail = detail);
    });
  }

  Future<void> _createTemplate() async {
    final bizId = _businessId;
    if (bizId == null || _templateName.text.trim().isEmpty) return;
    await _runFuture(() async {
      await _api.createTemplate(bizId, _templateName.text.trim(), _templateDisplay.text.trim(),
          _templateIndustry.text.trim().isEmpty ? null : _templateIndustry.text.trim());
      _templateName.clear();
      _templateDisplay.clear();
      _templateIndustry.clear();
      await _loadAll();
    }, successMessage: 'Đã tạo mẫu khảo sát.');
  }

  Future<void> _addQuestion() async {
    final bizId = _businessId;
    final templateId = _detail?.template.id;
    if (bizId == null || templateId == null || _questionName.text.trim().isEmpty) return;
    await _runFuture(() async {
      final options = _questionOptions.text
          .split(',')
          .map((e) => e.trim())
          .where((e) => e.isNotEmpty)
          .toList();
      await _api.addQuestion(bizId, templateId, _questionType, _questionName.text.trim(),
          _questionLabel.text.trim(), options, false, null, null);
      _questionName.clear();
      _questionLabel.clear();
      _questionOptions.clear();
      final detail = await _api.getTemplateDetail(templateId);
      if (mounted) setState(() => _detail = detail);
    }, successMessage: 'Đã thêm câu hỏi.');
  }

  Future<void> _reloadNps(String groupBy) async {
    final bizId = _businessId;
    if (bizId == null) return;
    setState(() => _npsGroupBy = groupBy);
    await _runFuture(() async {
      final analytics = await _api.getNpsAnalytics(bizId, groupBy: groupBy);
      if (mounted) setState(() => _nps = analytics);
    });
  }

  Future<void> _createAbTest() async {
    final bizId = _businessId;
    if (bizId == null || _abName.text.trim().isEmpty) return;
    await _runFuture(() async {
      final created = await _api.createAbTest(bizId, _abName.text.trim());
      _abName.clear();
      await _loadAll();
      if (mounted) setState(() => _selectedAbTest = created);
    }, successMessage: 'Đã tạo bài A/B test.');
  }

  Future<void> _selectAbTest(AbTest test) async {
    await _runFuture(() async {
      final variants = await _api.listVariants(test.id);
      final metrics = await _api.getAbTestMetrics(_businessId!, test.id);
      if (mounted) {
        setState(() {
          _selectedAbTest = test;
          _variants = variants;
          _metrics = metrics;
        });
      }
    });
  }

  Future<void> _createVariant() async {
    final bizId = _businessId;
    final testId = _selectedAbTest?.id;
    if (bizId == null || testId == null || _variantLabel.text.trim().isEmpty) return;
    await _runFuture(() async {
      await _api.addVariant(bizId, testId, _variantLabel.text.trim(), _variantName.text.trim(),
          _variantTitle.text.trim(), 50);
      _variantLabel.clear();
      _variantName.clear();
      _variantTitle.clear();
      await _selectAbTest(_selectedAbTest!);
    }, successMessage: 'Đã thêm phiên bản.');
  }

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    return AdminPage(
      title: 'Khảo sát nâng cao & NPS',
      subtitle: 'D1-01 trình tạo khảo sát · D1-02 đo lường NPS · D1-03 thử nghiệm A/B nội dung phễu.',
      actions: OutlinedButton.icon(
        onPressed: _busy ? null : _loadAll,
        icon: const Icon(Icons.refresh_outlined, size: 18),
        label: const Text('Tải lại'),
      ),
      children: [
        if (_error != null) ...[
          NoticeBanner(message: _error!, type: NoticeType.error),
          const SizedBox(height: AppSpace.lg),
        ],
        if (_info != null) ...[
          NoticeBanner(message: _info!),
          const SizedBox(height: AppSpace.lg),
        ],
        TabBar(
          controller: _tabs,
          isScrollable: true,
          tabAlignment: TabAlignment.start,
          tabs: const [
            Tab(text: 'Trình tạo khảo sát (D1-01)'),
            Tab(text: 'Đo lường NPS (D1-02)'),
            Tab(text: 'A/B test (D1-03)'),
          ],
        ),
        const SizedBox(height: AppSpace.xl),
        if (_loading)
          const Center(child: Padding(padding: EdgeInsets.all(AppSpace.xxl), child: CircularProgressIndicator()))
        else
          AnimatedBuilder(
            animation: _tabs,
            builder: (context, _) => switch (_tabs.index) {
              0 => _builderTab(colors),
              1 => _npsTab(colors),
              _ => _abTab(colors),
            },
          ),
      ],
    );
  }

  Widget _builderTab(AppColors colors) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _card(
          title: 'Mẫu khảo sát',
          child: _templates.isEmpty
              ? const Text('Chưa có mẫu nào. Tạo mẫu đầu tiên bên dưới.')
              : Wrap(
                  spacing: AppSpace.sm,
                  runSpacing: AppSpace.sm,
                  children: [
                    for (final t in _templates)
                      ChoiceChip(
                        label: Text(t.displayName),
                        selected: _detail?.template.id == t.id,
                        onSelected: (_) => _openTemplate(t.id),
                      ),
                  ],
                ),
        ),
        const SizedBox(height: AppSpace.lg),
        if (_detail != null) ...[
          _card(
            title: 'Câu hỏi · ${_detail!.template.displayName}',
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                if (_detail!.questions.isEmpty) const Text('Mẫu này chưa có câu hỏi.'),
                for (final q in _detail!.questions)
                  ListTile(
                    dense: true,
                    leading: CircleAvatar(radius: 14, child: Text('${q.position}')),
                    title: Text(q.label ?? q.name),
                    subtitle: Text('${q.type}${q.options.isEmpty ? '' : ' · ${q.options.join(', ')}'}'),
                  ),
              ],
            ),
          ),
          const SizedBox(height: AppSpace.lg),
        ],
        if (_isOwner)
          _card(
            title: _detail == null ? 'Tạo mẫu mới' : 'Thêm câu hỏi vào mẫu đang chọn',
            child: _detail == null
                ? Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      _field('Mã mẫu (không dấu)', _templateName),
                      const SizedBox(height: AppSpace.md),
                      _field('Tên hiển thị', _templateDisplay),
                      const SizedBox(height: AppSpace.md),
                      _field('Ngành (Nha khoa, Spa, F&B, Khách sạn)', _templateIndustry),
                      const SizedBox(height: AppSpace.md),
                      FilledButton.icon(
                        onPressed: _busy ? null : _createTemplate,
                        icon: const Icon(Icons.add, size: 18),
                        label: const Text('Tạo mẫu'),
                      ),
                    ],
                  )
                : Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      DropdownButton<String>(
                        value: _questionType,
                        onChanged: (v) => setState(() => _questionType = v ?? 'SINGLE'),
                        items: const ['SINGLE', 'MULTIPLE', 'SCALE', 'TEXT', 'NPS']
                            .map((e) => DropdownMenuItem(value: e, child: Text(e)))
                            .toList(),
                      ),
                      const SizedBox(height: AppSpace.sm),
                      _field('Mã câu hỏi', _questionName),
                      const SizedBox(height: AppSpace.md),
                      _field('Nội dung câu hỏi', _questionLabel),
                      const SizedBox(height: AppSpace.md),
                      _field('Các lựa chọn (cách nhau bằng dấu phẩy)', _questionOptions),
                      const SizedBox(height: AppSpace.md),
                      FilledButton.icon(
                        onPressed: _busy ? null : _addQuestion,
                        icon: const Icon(Icons.add, size: 18),
                        label: const Text('Thêm câu hỏi'),
                      ),
                    ],
                  ),
          ),
      ],
    );
  }

  Widget _npsTab(AppColors colors) {
    final overall = _nps?.overall ?? const NpsSummary();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Wrap(
          spacing: AppSpace.md,
          runSpacing: AppSpace.md,
          children: [
            _metric('NPS', overall.score.toStringAsFixed(1), colors),
            _metric('Phản hồi', '${overall.total}', colors),
            _metric('Promoter', '${overall.promoters}', colors),
            _metric('Passive', '${overall.passives}', colors),
            _metric('Detractor', '${overall.detractors}', colors),
          ],
        ),
        const SizedBox(height: AppSpace.lg),
        Row(
          children: [
            const Text('Nhóm theo: '),
            DropdownButton<String>(
              value: _npsGroupBy,
              onChanged: (v) => v == null ? null : _reloadNps(v),
              items: const [
                DropdownMenuItem(value: 'BRANCH', child: Text('Chi nhánh')),
                DropdownMenuItem(value: 'PERIOD', child: Text('Tháng')),
                DropdownMenuItem(value: 'WEEK', child: Text('Tuần')),
              ],
            ),
          ],
        ),
        const SizedBox(height: AppSpace.md),
        _card(
          title: 'Chi tiết theo nhóm',
          child: (_nps?.breakdowns ?? const []).isEmpty
              ? const Text('Chưa có phản hồi NPS trong kỳ này.')
              : Column(
                  children: [
                    for (final b in _nps!.breakdowns)
                      ListTile(
                        dense: true,
                        title: Text(b.key),
                        trailing: Text('NPS ${b.score.toStringAsFixed(1)} · ${b.total} phản hồi'),
                      ),
                  ],
                ),
        ),
      ],
    );
  }

  Widget _abTab(AppColors colors) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _card(
          title: 'Bài thử nghiệm',
          child: _abTests.isEmpty
              ? const Text('Chưa có bài A/B test.')
              : Column(
                  children: [
                    for (final t in _abTests)
                      ListTile(
                        dense: true,
                        selected: _selectedAbTest?.id == t.id,
                        leading: Icon(Icons.science_outlined, color: colors.accent),
                        title: Text(t.name),
                        subtitle: Text(t.status),
                        trailing: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            if (t.status != 'RUNNING')
                              TextButton(
                                onPressed: _busy || !_isOwner
                                    ? null
                                    : () => _runFuture(() async {
                                        await _api.setAbTestStatus(_businessId!, t.id, 'RUNNING');
                                        await _loadAll();
                                      }),
                                child: const Text('Chạy'),
                              ),
                            if (t.status == 'RUNNING')
                              TextButton(
                                onPressed: _busy || !_isOwner
                                    ? null
                                    : () => _runFuture(() async {
                                        await _api.setAbTestStatus(_businessId!, t.id, 'ENDED');
                                        await _loadAll();
                                      }),
                                child: const Text('Kết thúc'),
                              ),
                            TextButton(onPressed: () => _selectAbTest(t), child: const Text('Chi tiết')),
                          ],
                        ),
                      ),
                  ],
                ),
        ),
        const SizedBox(height: AppSpace.lg),
        if (_selectedAbTest != null) ...[
          _card(
            title: 'Phiên bản & tỷ lệ hoàn thành',
            child: Column(
              children: [
                for (final v in _variants)
                  ListTile(
                    dense: true,
                    title: Text('${v.label} · ${v.name}'),
                    subtitle: Text(v.title ?? ''),
                    trailing: Text(_metrics.isEmpty
                        ? '${v.trafficPercent}% lưu lượng'
                        : '${_metrics.where((m) => m.variantId == v.id).fold(0, (s, m) => s + m.sessions)} phiên'),
                  ),
                if (_variants.isEmpty) const Text('Chưa có phiên bản nào.'),
              ],
            ),
          ),
          const SizedBox(height: AppSpace.lg),
        ],
        if (_isOwner)
          _card(
            title: _selectedAbTest == null ? 'Tạo bài thử nghiệm' : 'Thêm phiên bản',
            child: _selectedAbTest == null
                ? Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      _field('Tên bài thử nghiệm', _abName),
                      const SizedBox(height: AppSpace.md),
                      FilledButton.icon(
                        onPressed: _busy ? null : _createAbTest,
                        icon: const Icon(Icons.add, size: 18),
                        label: const Text('Tạo bài test'),
                      ),
                    ],
                  )
                : Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      _field('Nhãn (A, B)', _variantLabel),
                      const SizedBox(height: AppSpace.md),
                      _field('Tên phiên bản', _variantName),
                      const SizedBox(height: AppSpace.md),
                      _field('Tiêu đề lời mời', _variantTitle),
                      const SizedBox(height: AppSpace.md),
                      FilledButton.icon(
                        onPressed: _busy ? null : _createVariant,
                        icon: const Icon(Icons.add, size: 18),
                        label: const Text('Thêm phiên bản'),
                      ),
                    ],
                  ),
          ),
      ],
    );
  }

  Widget _field(String label, TextEditingController controller) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        FormLabel(label),
        TextField(controller: controller, decoration: const InputDecoration(border: OutlineInputBorder())),
      ],
    );
  }

  Widget _card({required String title, required Widget child}) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(AppSpace.lg),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(title, style: Theme.of(context).textTheme.titleMedium),
            const SizedBox(height: AppSpace.md),
            child,
          ],
        ),
      ),
    );
  }

  Widget _metric(String label, String value, AppColors colors) {
    return SizedBox(
      width: 150,
      child: Card(
        child: Padding(
          padding: const EdgeInsets.all(AppSpace.lg),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(label, style: Theme.of(context).textTheme.bodySmall),
              const SizedBox(height: AppSpace.xs),
              Text(value, style: Theme.of(context).textTheme.headlineSmall?.copyWith(color: colors.accent)),
            ],
          ),
        ),
      ),
    );
  }
}
