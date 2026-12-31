import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'm6_01_multi_survey_page.dart';
import 'survey_builder_api.dart';

/// D6-07 · Trình tạo khảo sát nhiều câu hỏi & thư viện mẫu theo ngành (SCRUM-488 / E34.1).
class SurveyBuilderPage extends StatefulWidget {
  const SurveyBuilderPage({
    super.key,
    required this.session,
    this.api,
  });

  final SessionController session;
  final SurveyBuilderApi? api;

  @override
  State<SurveyBuilderPage> createState() => _SurveyBuilderPageState();
}

class _SurveyBuilderPageState extends State<SurveyBuilderPage> {
  late final SurveyBuilderApi _api =
      widget.api ?? SurveyBuilderApi(widget.session.api);

  bool _loading = true;
  String? _error;
  String? _notice;
  SurveyTemplateListModel? _data;

  String? get _businessId =>
      widget.session.me?.memberships.isNotEmpty == true
          ? widget.session.me!.memberships.first.business.id
          : null;

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _load();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    super.dispose();
  }

  void _onSessionChanged() {
    if (mounted) _load();
  }

  Future<void> _load() async {
    final bizId = _businessId;
    if (bizId == null || bizId.isEmpty) {
      setState(() {
        _loading = false;
        _error = 'Chưa chọn doanh nghiệp để tải danh sách khảo sát.';
      });
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final result = await _api.listTemplates(bizId);
      if (!mounted) return;
      setState(() {
        _data = result;
        _loading = false;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.message;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _error = 'Không thể tải danh sách khảo sát: $e';
        _loading = false;
      });
    }
  }

  Future<void> _usePreset(IndustryPresetModel preset) async {
    final bizId = _businessId;
    if (bizId == null) return;
    setState(() {
      _error = null;
      _notice = null;
    });
    try {
      final created = await _api.createFromPreset(
        bizId,
        preset.industry,
        branchId: widget.session.selectedBranch?.id,
      );
      await _load();
      if (!mounted) return;
      setState(() {
        _notice =
            'Đã khởi tạo khảo sát mẫu ngành ${preset.label}: "${created.title}".';
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    }
  }

  Future<void> _deleteTemplate(SurveyTemplateModel item) async {
    final bizId = _businessId;
    if (bizId == null) return;
    try {
      await _api.deleteTemplate(bizId, item.id);
      await _load();
      if (!mounted) return;
      setState(() => _notice = 'Đã xóa bảng khảo sát "${item.title}".');
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    }
  }

  Future<void> _openPreviewM601(SurveyTemplateModel item) async {
    await showDialog<void>(
      context: context,
      builder: (ctx) => Dialog(
        insetPadding: const EdgeInsets.all(24),
        child: SizedBox(
          width: 640,
          height: 680,
          child: M601MultiSurveyPage(
            templateId: item.id,
            api: _api,
            preloadedTemplate: item,
          ),
        ),
      ),
    );
    await _load();
  }

  Future<void> _openEditor([SurveyTemplateModel? existing]) async {
    final bizId = _businessId;
    if (bizId == null) return;
    final payload = await showDialog<Map<String, dynamic>>(
      context: context,
      builder: (ctx) => _TemplateEditorDialog(
        existing: existing,
        branchId: widget.session.selectedBranch?.id,
      ),
    );
    if (payload == null) return;
    setState(() {
      _error = null;
      _notice = null;
    });
    try {
      if (existing == null) {
        await _api.createTemplate(bizId, payload);
        await _load();
        if (!mounted) return;
        setState(() => _notice = 'Đã tạo bảng khảo sát nhiều câu hỏi mới.');
      } else {
        await _api.updateTemplate(bizId, existing.id, payload);
        await _load();
        if (!mounted) return;
        setState(() => _notice = 'Đã cập nhật bảng khảo sát "${payload['title']}".');
      }
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final canManage = _data?.canManage ?? false;
    final presets = _data?.presets ?? const <IndustryPresetModel>[];
    final items = _data?.items ?? const <SurveyTemplateModel>[];

    return AdminPage(
      title: 'Trình tạo khảo sát nhiều câu hỏi',
      subtitle:
          'D6-07 · Tự thiết kế khảo sát đa dạng câu hỏi có điều kiện hiển thị hoặc chọn mẫu dựng sẵn theo ngành.',
      actions: canManage
          ? FilledButton.icon(
              key: const Key('survey_builder_create_btn'),
              onPressed: _loading ? null : () => _openEditor(),
              icon: const Icon(Icons.add, size: 18),
              label: const Text('Tạo khảo sát mới'),
            )
          : null,
      children: [
        if (_error != null) ...[
          NoticeBanner(message: _error!, type: NoticeType.error),
          const SizedBox(height: 12),
        ],
        if (_notice != null) ...[
          NoticeBanner(message: _notice!, type: NoticeType.success),
          const SizedBox(height: 12),
        ],
        if (_loading)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 48),
            child: Center(child: CircularProgressIndicator()),
          )
        else ...[
          Text(
            'Thư viện mẫu dựng sẵn theo ngành',
            style: TextStyle(
              color: c.textPrimary,
              fontSize: 16,
              fontWeight: FontWeight.w700,
            ),
          ),
          const SizedBox(height: 10),
          Wrap(
            spacing: 12,
            runSpacing: 12,
            children: presets
                .map(
                  (p) => SizedBox(
                    width: 265,
                    child: Container(
                      padding: const EdgeInsets.all(14),
                      decoration: BoxDecoration(
                        color: c.surface,
                        borderRadius: BorderRadius.circular(12),
                        border: Border.all(color: c.border),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            p.label,
                            style: TextStyle(
                              color: c.accent,
                              fontWeight: FontWeight.w700,
                              fontSize: 13,
                            ),
                          ),
                          const SizedBox(height: 4),
                          Text(
                            p.title,
                            style: TextStyle(
                              color: c.textPrimary,
                              fontWeight: FontWeight.w600,
                              fontSize: 14,
                            ),
                          ),
                          const SizedBox(height: 6),
                          Text(
                            '${p.questions.length} câu hỏi · Có điều kiện hiển thị & NPS 0–10',
                            style: TextStyle(color: c.textMuted, fontSize: 12),
                          ),
                          const SizedBox(height: 10),
                          OutlinedButton.icon(
                            key: Key('preset_use_${p.industry}'),
                            onPressed: canManage ? () => _usePreset(p) : null,
                            icon: const Icon(Icons.bolt_outlined, size: 16),
                            label: const Text('Dùng mẫu này'),
                          ),
                        ],
                      ),
                    ),
                  ),
                )
                .toList(),
          ),
          const SizedBox(height: 24),
          Text(
            'Bảng khảo sát của cơ sở (${items.length})',
            style: TextStyle(
              color: c.textPrimary,
              fontSize: 16,
              fontWeight: FontWeight.w700,
            ),
          ),
          const SizedBox(height: 10),
          if (items.isEmpty)
            Container(
              padding: const EdgeInsets.all(24),
              decoration: BoxDecoration(
                color: c.surface,
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: c.border),
              ),
              child: const Text(
                'Chưa có bảng khảo sát nào. Hãy chọn một mẫu theo ngành ở trên hoặc nhấn "Tạo khảo sát mới".',
              ),
            )
          else
            ...items.map(
              (t) => Padding(
                padding: const EdgeInsets.only(bottom: 12),
                child: Container(
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    color: c.surface,
                    borderRadius: BorderRadius.circular(12),
                    border: Border.all(color: c.border),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Row(
                        children: [
                          Expanded(
                            child: Text(
                              t.title,
                              style: TextStyle(
                                color: c.textPrimary,
                                fontSize: 16,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                          Text(
                            '${t.responseCount} phản hồi',
                            style: TextStyle(color: c.textMuted, fontSize: 13),
                          ),
                        ],
                      ),
                      const SizedBox(height: 6),
                      Text(
                        'Ngành: ${t.industry} · ${t.questions.length} câu hỏi · NPS 0–10: ${t.npsEnabled ? "Đang bật" : "Tắt"}',
                        style: TextStyle(color: c.textSecondary, fontSize: 13),
                      ),
                      const SizedBox(height: 10),
                      ...t.questions.map(
                        (q) => Padding(
                          padding: const EdgeInsets.only(bottom: 4),
                          child: Text(
                            'Câu ${q.sortOrder} (${_typeLabel(q.questionType)}${q.conditionQuestionOrder != null ? " · Hiện khi Câu ${q.conditionQuestionOrder} ${q.conditionOperator} ${q.conditionValue}" : ""}): ${q.questionText}',
                            style: TextStyle(color: c.textMuted, fontSize: 12),
                          ),
                        ),
                      ),
                      const SizedBox(height: 10),
                      Wrap(
                        spacing: 8,
                        runSpacing: 8,
                        children: [
                          OutlinedButton.icon(
                            key: Key('survey_preview_m601_${t.id}'),
                            onPressed: () => _openPreviewM601(t),
                            icon: const Icon(Icons.open_in_new, size: 16),
                            label: const Text('Mở thử M6-01'),
                          ),
                          if (canManage) ...[
                            OutlinedButton.icon(
                              onPressed: () => _openEditor(t),
                              icon: const Icon(Icons.edit_outlined, size: 16),
                              label: const Text('Chỉnh sửa'),
                            ),
                            TextButton.icon(
                              onPressed: () => _deleteTemplate(t),
                              icon: const Icon(Icons.delete_outline, size: 16),
                              label: const Text('Xóa'),
                            ),
                          ],
                        ],
                      ),
                    ],
                  ),
                ),
              ),
            ),
        ],
      ],
    );
  }
}

class _EditableQuestion {
  _EditableQuestion({
    required this.textCtrl,
    required this.optionsCtrl,
    required this.condOrderCtrl,
    required this.condValCtrl,
    this.type = 'SINGLE_CHOICE',
    this.required = true,
    this.condOperator = 'LTE',
  });

  final TextEditingController textCtrl;
  final TextEditingController optionsCtrl;
  final TextEditingController condOrderCtrl;
  final TextEditingController condValCtrl;
  String type;
  bool required;
  String condOperator;

  void dispose() {
    textCtrl.dispose();
    optionsCtrl.dispose();
    condOrderCtrl.dispose();
    condValCtrl.dispose();
  }
}

class _TemplateEditorDialog extends StatefulWidget {
  const _TemplateEditorDialog({this.existing, this.branchId});

  final SurveyTemplateModel? existing;
  final String? branchId;

  @override
  State<_TemplateEditorDialog> createState() => _TemplateEditorDialogState();
}

class _TemplateEditorDialogState extends State<_TemplateEditorDialog> {
  late final TextEditingController _titleCtrl = TextEditingController(
    text: widget.existing?.title ?? '',
  );
  late final TextEditingController _descCtrl = TextEditingController(
    text: widget.existing?.description ?? '',
  );
  late String _industry = widget.existing?.industry ?? 'CUSTOM';
  late bool _npsEnabled = widget.existing?.npsEnabled ?? true;
  late final List<_EditableQuestion> _questions;
  String? _validationError;

  @override
  void initState() {
    super.initState();
    if (widget.existing != null && widget.existing!.questions.isNotEmpty) {
      _questions = widget.existing!.questions
          .map(
            (q) => _EditableQuestion(
              textCtrl: TextEditingController(text: q.questionText),
              optionsCtrl: TextEditingController(text: q.options.join(', ')),
              condOrderCtrl: TextEditingController(
                text: q.conditionQuestionOrder?.toString() ?? '',
              ),
              condValCtrl: TextEditingController(text: q.conditionValue ?? ''),
              type: q.questionType,
              required: q.required,
              condOperator: q.conditionOperator ?? 'LTE',
            ),
          )
          .toList();
    } else {
      _questions = [
        _EditableQuestion(
          textCtrl: TextEditingController(
            text: 'Bạn đánh giá chất lượng phục vụ hôm nay mấy điểm?',
          ),
          optionsCtrl: TextEditingController(),
          condOrderCtrl: TextEditingController(),
          condValCtrl: TextEditingController(),
          type: 'RATING_SCALE',
        ),
      ];
    }
  }

  @override
  void dispose() {
    _titleCtrl.dispose();
    _descCtrl.dispose();
    for (final q in _questions) {
      q.dispose();
    }
    super.dispose();
  }

  void _addQuestion() {
    setState(() {
      _questions.add(
        _EditableQuestion(
          textCtrl: TextEditingController(),
          optionsCtrl: TextEditingController(text: 'Tốt, Bình thường, Chưa tốt'),
          condOrderCtrl: TextEditingController(),
          condValCtrl: TextEditingController(),
        ),
      );
    });
  }

  void _submit() {
    final title = _titleCtrl.text.trim();
    if (title.isEmpty) {
      setState(() => _validationError = 'Vui lòng nhập tiêu đề khảo sát.');
      return;
    }
    final qJson = <Map<String, dynamic>>[];
    for (var i = 0; i < _questions.length; i++) {
      final q = _questions[i];
      final text = q.textCtrl.text.trim();
      if (text.isEmpty) {
        setState(
          () => _validationError = 'Câu hỏi số ${i + 1} chưa có nội dung.',
        );
        return;
      }
      final opts = q.optionsCtrl.text
          .split(',')
          .map((s) => s.trim())
          .where((s) => s.isNotEmpty)
          .toList();
      if ((q.type == 'SINGLE_CHOICE' || q.type == 'MULTI_CHOICE') &&
          opts.length < 2) {
        setState(
          () => _validationError =
              'Câu hỏi số ${i + 1} cần ít nhất 2 lựa chọn (phân tách bằng dấu phẩy).',
        );
        return;
      }
      final condOrder = int.tryParse(q.condOrderCtrl.text.trim());
      final condVal = q.condValCtrl.text.trim();
      qJson.add({
        'sortOrder': i + 1,
        'questionText': text,
        'questionType': q.type,
        'options': opts,
        'scaleMin': 1,
        'scaleMax': 5,
        'required': q.required,
        if (condOrder != null && condVal.isNotEmpty) ...{
          'conditionQuestionOrder': condOrder,
          'conditionOperator': q.condOperator,
          'conditionValue': condVal,
        },
      });
    }

    Navigator.of(context).pop({
      'branchId': widget.existing?.branchId ?? widget.branchId,
      'title': title,
      'description': _descCtrl.text.trim(),
      'industry': _industry,
      'npsEnabled': _npsEnabled,
      'active': true,
      'questions': qJson,
    });
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text(
        widget.existing == null
            ? 'Tạo bảng khảo sát nhiều câu hỏi'
            : 'Chỉnh sửa bảng khảo sát',
      ),
      content: SizedBox(
        width: 580,
        child: SingleChildScrollView(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (_validationError != null) ...[
                NoticeBanner(
                  message: _validationError!,
                  type: NoticeType.error,
                ),
                const SizedBox(height: 10),
              ],
              TextField(
                key: const Key('survey_title_field'),
                controller: _titleCtrl,
                decoration:
                    const InputDecoration(labelText: 'Tiêu đề khảo sát *'),
              ),
              const SizedBox(height: 10),
              DropdownButtonFormField<String>(
                initialValue: _industry,
                decoration: const InputDecoration(labelText: 'Ngành áp dụng'),
                items: const [
                  DropdownMenuItem(value: 'CUSTOM', child: Text('Tùy chỉnh')),
                  DropdownMenuItem(value: 'DENTAL', child: Text('Nha khoa')),
                  DropdownMenuItem(value: 'SPA', child: Text('Spa & Làm đẹp')),
                  DropdownMenuItem(value: 'FNB', child: Text('F&B')),
                  DropdownMenuItem(value: 'HOTEL', child: Text('Khách sạn')),
                ],
                onChanged: (v) {
                  if (v != null) setState(() => _industry = v);
                },
              ),
              SwitchListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Bật câu hỏi NPS 0–10 ở cuối khảo sát'),
                value: _npsEnabled,
                onChanged: (v) => setState(() => _npsEnabled = v),
              ),
              const Divider(),
              ...List.generate(_questions.length, (idx) {
                final q = _questions[idx];
                return Padding(
                  padding: const EdgeInsets.only(bottom: 12),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Text(
                        'Câu ${idx + 1}',
                        style: const TextStyle(fontWeight: FontWeight.w700),
                      ),
                      const SizedBox(height: 6),
                      TextField(
                        key: Key('question_text_$idx'),
                        controller: q.textCtrl,
                        decoration: const InputDecoration(
                          labelText: 'Nội dung câu hỏi *',
                        ),
                      ),
                      const SizedBox(height: 8),
                      DropdownButtonFormField<String>(
                        initialValue: q.type,
                        decoration:
                            const InputDecoration(labelText: 'Loại câu hỏi'),
                        items: const [
                          DropdownMenuItem(
                            value: 'SINGLE_CHOICE',
                            child: Text('Chọn một đáp án'),
                          ),
                          DropdownMenuItem(
                            value: 'MULTI_CHOICE',
                            child: Text('Chọn nhiều đáp án'),
                          ),
                          DropdownMenuItem(
                            value: 'RATING_SCALE',
                            child: Text('Thang điểm (1–5)'),
                          ),
                          DropdownMenuItem(
                            value: 'TEXT',
                            child: Text('Nhập chữ tự do'),
                          ),
                        ],
                        onChanged: (v) {
                          if (v != null) setState(() => q.type = v);
                        },
                      ),
                      if (q.type == 'SINGLE_CHOICE' ||
                          q.type == 'MULTI_CHOICE') ...[
                        const SizedBox(height: 8),
                        TextField(
                          controller: q.optionsCtrl,
                          decoration: const InputDecoration(
                            labelText: 'Các lựa chọn (phân tách dấu phẩy)',
                          ),
                        ),
                      ],
                      if (idx > 0) ...[
                        const SizedBox(height: 8),
                        Row(
                          children: [
                            Expanded(
                              child: TextField(
                                controller: q.condOrderCtrl,
                                keyboardType: TextInputType.number,
                                decoration: const InputDecoration(
                                  labelText: 'Hiện khi Câu số',
                                ),
                              ),
                            ),
                            const SizedBox(width: 8),
                            Expanded(
                              child: DropdownButtonFormField<String>(
                                initialValue: q.condOperator,
                                decoration:
                                    const InputDecoration(labelText: 'Toán tử'),
                                items: const [
                                  DropdownMenuItem(
                                    value: 'LTE',
                                    child: Text('<= (Nhỏ hơn/bằng)'),
                                  ),
                                  DropdownMenuItem(
                                    value: 'GTE',
                                    child: Text('>= (Lớn hơn/bằng)'),
                                  ),
                                  DropdownMenuItem(
                                    value: 'EQUALS',
                                    child: Text('= (Bằng)'),
                                  ),
                                  DropdownMenuItem(
                                    value: 'CONTAINS',
                                    child: Text('Chứa'),
                                  ),
                                ],
                                onChanged: (v) {
                                  if (v != null) {
                                    setState(() => q.condOperator = v);
                                  }
                                },
                              ),
                            ),
                            const SizedBox(width: 8),
                            Expanded(
                              child: TextField(
                                controller: q.condValCtrl,
                                decoration: const InputDecoration(
                                  labelText: 'Giá trị khớp',
                                ),
                              ),
                            ),
                          ],
                        ),
                      ],
                    ],
                  ),
                );
              }),
              OutlinedButton.icon(
                key: const Key('add_question_btn'),
                onPressed: _addQuestion,
                icon: const Icon(Icons.add, size: 16),
                label: const Text('Thêm câu hỏi'),
              ),
            ],
          ),
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('Hủy'),
        ),
        FilledButton(
          key: const Key('survey_dialog_save_btn'),
          onPressed: _submit,
          child: const Text('Lưu khảo sát'),
        ),
      ],
    );
  }
}

String _typeLabel(String type) {
  switch (type) {
    case 'SINGLE_CHOICE':
      return 'Chọn 1';
    case 'MULTI_CHOICE':
      return 'Chọn nhiều';
    case 'RATING_SCALE':
      return 'Thang điểm';
    default:
      return 'Nhập chữ';
  }
}
