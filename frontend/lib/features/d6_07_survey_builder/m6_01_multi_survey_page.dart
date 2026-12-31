import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/notice_banner.dart';
import 'survey_builder_api.dart';

/// M6-01 · Màn hình khách hàng trả lời khảo sát nhiều câu hỏi (có điều kiện hiển thị) & NPS 0–10 (E34.1).
class M601MultiSurveyPage extends StatefulWidget {
  const M601MultiSurveyPage({
    super.key,
    required this.templateId,
    this.api,
    this.preloadedTemplate,
  });

  final String templateId;
  final SurveyBuilderApi? api;
  final SurveyTemplateModel? preloadedTemplate;

  @override
  State<M601MultiSurveyPage> createState() => _M601MultiSurveyPageState();
}

class _M601MultiSurveyPageState extends State<M601MultiSurveyPage> {
  late final SurveyBuilderApi _api = widget.api ?? SurveyBuilderApi(ApiClient());

  SurveyTemplateModel? _template;
  bool _loading = true;
  bool _submitting = false;
  String? _error;
  SubmitSurveyResultModel? _submitted;

  final Map<int, String> _singleAnswers = {};
  final Map<int, Set<String>> _multiAnswers = {};
  final Map<int, int> _scaleAnswers = {};
  final Map<int, TextEditingController> _textControllers = {};
  int? _npsScore;
  final TextEditingController _nameCtrl = TextEditingController();
  final TextEditingController _phoneCtrl = TextEditingController();

  @override
  void initState() {
    super.initState();
    if (widget.preloadedTemplate != null) {
      _template = widget.preloadedTemplate;
      _loading = false;
    } else {
      _loadForm();
    }
  }

  @override
  void dispose() {
    for (final ctrl in _textControllers.values) {
      ctrl.dispose();
    }
    _nameCtrl.dispose();
    _phoneCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadForm() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final form = await _api.getPublicForm(widget.templateId);
      if (!mounted) return;
      setState(() {
        _template = form;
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
        _error = 'Không thể tải khảo sát: $e';
        _loading = false;
      });
    }
  }

  bool _isVisible(SurveyQuestionModel q) {
    final parentOrder = q.conditionQuestionOrder;
    final op = q.conditionOperator;
    final expected = q.conditionValue?.trim();
    if (parentOrder == null || op == null || expected == null) {
      return true;
    }
    final scale = _scaleAnswers[parentOrder];
    final single = _singleAnswers[parentOrder];
    final multi = _multiAnswers[parentOrder];
    final text = _textControllers[parentOrder]?.text.trim();

    switch (op) {
      case 'EQUALS':
        if (scale != null) return '$scale' == expected;
        if (single != null) return single.toLowerCase() == expected.toLowerCase();
        if (multi != null) {
          return multi.any((m) => m.toLowerCase() == expected.toLowerCase());
        }
        return (text ?? '').toLowerCase() == expected.toLowerCase();
      case 'CONTAINS':
        if (multi != null) {
          return multi.any(
            (m) => m.toLowerCase().contains(expected.toLowerCase()),
          );
        }
        return (single ?? text ?? '')
            .toLowerCase()
            .contains(expected.toLowerCase());
      case 'LTE':
        final target = int.tryParse(expected);
        return scale != null && target != null && scale <= target;
      case 'GTE':
        final target = int.tryParse(expected);
        return scale != null && target != null && scale >= target;
      default:
        return true;
    }
  }

  Future<void> _submit() async {
    final template = _template;
    if (template == null || _submitting) return;

    final answersPayload = <Map<String, dynamic>>[];
    for (final q in template.questions) {
      if (!_isVisible(q)) continue;
      final order = q.sortOrder;
      if (q.questionType == 'SINGLE_CHOICE') {
        final v = _singleAnswers[order];
        if (v != null && v.isNotEmpty) {
          answersPayload.add({
            'questionOrder': order,
            'selectedOptions': [v],
          });
        } else if (q.required) {
          setState(() => _error = 'Vui lòng chọn đáp án cho: ${q.questionText}');
          return;
        }
      } else if (q.questionType == 'MULTI_CHOICE') {
        final set = _multiAnswers[order];
        if (set != null && set.isNotEmpty) {
          answersPayload.add({
            'questionOrder': order,
            'selectedOptions': set.toList(),
          });
        } else if (q.required) {
          setState(() => _error = 'Vui lòng chọn ít nhất 1 mục: ${q.questionText}');
          return;
        }
      } else if (q.questionType == 'RATING_SCALE') {
        final v = _scaleAnswers[order];
        if (v != null) {
          answersPayload.add({'questionOrder': order, 'scaleValue': v});
        } else if (q.required) {
          setState(() => _error = 'Vui lòng chấm điểm cho: ${q.questionText}');
          return;
        }
      } else {
        final txt = _textControllers[order]?.text.trim() ?? '';
        if (txt.isNotEmpty) {
          answersPayload.add({'questionOrder': order, 'textValue': txt});
        } else if (q.required) {
          setState(() => _error = 'Vui lòng nhập ý kiến cho: ${q.questionText}');
          return;
        }
      }
    }

    if (template.npsEnabled && _npsScore == null) {
      setState(() => _error = 'Vui lòng chọn mức độ sẵn sàng giới thiệu (0–10).');
      return;
    }

    setState(() {
      _submitting = true;
      _error = null;
    });
    try {
      final res = await _api.submitPublicForm(template.id, {
        'respondentName': _nameCtrl.text.trim(),
        'respondentPhone': _phoneCtrl.text.trim(),
        'npsScore': _npsScore,
        'answers': answersPayload,
      });
      if (!mounted) return;
      setState(() {
        _submitting = false;
        _submitted = res;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _submitting = false;
        _error = e.message;
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    if (_loading) {
      return const Scaffold(body: Center(child: CircularProgressIndicator()));
    }
    final template = _template;
    if (template == null) {
      return Scaffold(
        body: Center(child: Text(_error ?? 'Không tìm thấy khảo sát.')),
      );
    }
    if (_submitted != null) {
      return Scaffold(
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(Icons.check_circle, color: c.success, size: 56),
                const SizedBox(height: 12),
                Text(
                  'Cảm ơn bạn đã hoàn thành khảo sát!',
                  key: const Key('m601_thank_you_title'),
                  style: TextStyle(
                    color: c.textPrimary,
                    fontSize: 20,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(height: 6),
                Text(
                  'Đã ghi nhận ${_submitted!.answeredCount} câu trả lời${_submitted!.npsGroup != null ? " · Nhóm NPS: ${_submitted!.npsGroup}" : ""}.',
                  style: TextStyle(color: c.textMuted),
                ),
              ],
            ),
          ),
        ),
      );
    }

    return Scaffold(
      backgroundColor: c.background,
      appBar: AppBar(title: Text(template.title)),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(20),
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 620),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (template.description != null &&
                    template.description!.isNotEmpty) ...[
                  Text(
                    template.description!,
                    style: TextStyle(color: c.textSecondary, fontSize: 14),
                  ),
                  const SizedBox(height: 16),
                ],
                if (_error != null) ...[
                  NoticeBanner(message: _error!, type: NoticeType.error),
                  const SizedBox(height: 12),
                ],
                ...template.questions.where(_isVisible).map((q) {
                  return Padding(
                    padding: const EdgeInsets.only(bottom: 16),
                    child: Container(
                      key: Key('m601_question_${q.sortOrder}'),
                      padding: const EdgeInsets.all(16),
                      decoration: BoxDecoration(
                        color: c.surface,
                        borderRadius: BorderRadius.circular(12),
                        border: Border.all(color: c.border),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            '${q.questionText}${q.required ? " *" : ""}',
                            style: TextStyle(
                              color: c.textPrimary,
                              fontWeight: FontWeight.w600,
                              fontSize: 15,
                            ),
                          ),
                          const SizedBox(height: 10),
                          _buildQuestionInput(q),
                        ],
                      ),
                    ),
                  );
                }),
                if (template.npsEnabled) ...[
                  Container(
                    key: const Key('m601_nps_card'),
                    padding: const EdgeInsets.all(16),
                    decoration: BoxDecoration(
                      color: c.surface,
                      borderRadius: BorderRadius.circular(12),
                      border: Border.all(color: c.border),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          '${template.npsPrompt} *',
                          style: TextStyle(
                            color: c.textPrimary,
                            fontWeight: FontWeight.w600,
                            fontSize: 15,
                          ),
                        ),
                        const SizedBox(height: 10),
                        Wrap(
                          spacing: 6,
                          runSpacing: 6,
                          children: List.generate(11, (score) {
                            final selected = _npsScore == score;
                            return ChoiceChip(
                              key: Key('m601_nps_$score'),
                              label: Text('$score'),
                              selected: selected,
                              onSelected: (_) =>
                                  setState(() => _npsScore = score),
                            );
                          }),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 16),
                ],
                FilledButton(
                  key: const Key('m601_submit_btn'),
                  onPressed: _submitting ? null : _submit,
                  child: Text(_submitting ? 'Đang gửi...' : 'Gửi khảo sát'),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildQuestionInput(SurveyQuestionModel q) {
    final order = q.sortOrder;
    switch (q.questionType) {
      case 'SINGLE_CHOICE':
        return Wrap(
          spacing: 8,
          runSpacing: 8,
          children: q.options.map((opt) {
            final selected = _singleAnswers[order] == opt;
            return ChoiceChip(
              label: Text(opt),
              selected: selected,
              onSelected: (_) => setState(() => _singleAnswers[order] = opt),
            );
          }).toList(),
        );
      case 'MULTI_CHOICE':
        final selectedSet = _multiAnswers.putIfAbsent(order, () => <String>{});
        return Wrap(
          spacing: 8,
          runSpacing: 8,
          children: q.options.map((opt) {
            final selected = selectedSet.contains(opt);
            return FilterChip(
              label: Text(opt),
              selected: selected,
              onSelected: (v) {
                setState(() {
                  if (v) {
                    selectedSet.add(opt);
                  } else {
                    selectedSet.remove(opt);
                  }
                });
              },
            );
          }).toList(),
        );
      case 'RATING_SCALE':
        final min = q.scaleMin;
        final max = q.scaleMax;
        return Wrap(
          spacing: 8,
          children: [
            for (var v = min; v <= max; v++)
              ChoiceChip(
                key: Key('m601_q${order}_scale_$v'),
                label: Text('$v ★'),
                selected: _scaleAnswers[order] == v,
                onSelected: (_) => setState(() => _scaleAnswers[order] = v),
              ),
          ],
        );
      default:
        final ctrl = _textControllers.putIfAbsent(
          order,
          () => TextEditingController(),
        );
        return TextField(
          key: Key('m601_q${order}_text'),
          controller: ctrl,
          minLines: 2,
          maxLines: 4,
          decoration: const InputDecoration(
            hintText: 'Nhập chia sẻ của bạn...',
          ),
        );
    }
  }
}
