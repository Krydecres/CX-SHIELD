import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/notice_banner.dart';
import 'nps_api.dart';

/// M6-01 · Màn hình khách hàng chấm điểm NPS (0–10) song song Điểm sao CSAT (1–5) (SCRUM-489 / E34.2).
class M601NpsSurveyPage extends StatefulWidget {
  const M601NpsSurveyPage({
    super.key,
    required this.businessId,
    this.branchId,
    this.branchName,
    this.api,
  });

  final String businessId;
  final String? branchId;
  final String? branchName;
  final NpsApi? api;

  @override
  State<M601NpsSurveyPage> createState() => _M601NpsSurveyPageState();
}

class _M601NpsSurveyPageState extends State<M601NpsSurveyPage> {
  late final NpsApi _api = widget.api ?? NpsApi(ApiClient());

  bool _loading = true;
  bool _submitting = false;
  String? _error;
  NpsConfigModel? _config;
  SubmitNpsResultModel? _submitted;

  int _csatRating = 5;
  int? _npsScore;
  final TextEditingController _commentCtrl = TextEditingController();

  @override
  void initState() {
    super.initState();
    _loadConfig();
  }

  @override
  void dispose() {
    _commentCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadConfig() async {
    try {
      final cfg = await _api.getPublicConfig(widget.businessId);
      if (!mounted) return;
      setState(() {
        _config = cfg;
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
        _error = 'Không thể tải cấu hình khảo sát NPS: $e';
        _loading = false;
      });
    }
  }

  Future<void> _submit() async {
    if (_npsScore == null) {
      setState(() => _error = 'Vui lòng chọn điểm NPS từ 0 đến 10.');
      return;
    }
    setState(() {
      _submitting = true;
      _error = null;
    });
    try {
      final res = await _api.submitPublicNps(widget.businessId, {
        'branchId': widget.branchId,
        'branchName': widget.branchName,
        'npsScore': _npsScore,
        'csatRating': _csatRating,
        'commentText': _commentCtrl.text.trim(),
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
    if (_submitted != null) {
      return Scaffold(
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Icon(Icons.check_circle, color: c.success, size: 54),
                const SizedBox(height: 10),
                Text(
                  'Cảm ơn bạn đã đánh giá!',
                  key: const Key('nps_thank_you_title'),
                  style: TextStyle(
                    color: c.textPrimary,
                    fontSize: 20,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(height: 6),
                Text(
                  'NPS: ${_submitted!.npsScore}/10 (${_submitted!.segment}) · CSAT: ${_submitted!.csatRating ?? _csatRating} ★',
                  style: TextStyle(color: c.textMuted),
                ),
              ],
            ),
          ),
        ),
      );
    }

    final prompt = _config?.questionPrompt ??
        'Bạn sẵn sàng giới thiệu chúng tôi cho bạn bè ở mức độ nào (0–10)?';

    return Scaffold(
      backgroundColor: c.background,
      appBar: AppBar(title: const Text('Khảo sát CSAT & NPS (0–10)')),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(20),
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 560),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (_error != null) ...[
                  NoticeBanner(message: _error!, type: NoticeType.error),
                  const SizedBox(height: 12),
                ],
                Container(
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
                        '1. Mức độ hài lòng chung hôm nay (CSAT 1–5 sao)',
                        style: TextStyle(
                          color: c.textPrimary,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                      const SizedBox(height: 10),
                      Wrap(
                        spacing: 8,
                        children: List.generate(5, (i) {
                          final star = i + 1;
                          return ChoiceChip(
                            key: Key('csat_star_$star'),
                            label: Text('$star ★'),
                            selected: _csatRating == star,
                            onSelected: (_) =>
                                setState(() => _csatRating = star),
                          );
                        }),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 14),
                Container(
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
                        '2. $prompt *',
                        style: TextStyle(
                          color: c.textPrimary,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                      const SizedBox(height: 10),
                      Wrap(
                        spacing: 6,
                        runSpacing: 6,
                        children: List.generate(11, (score) {
                          return ChoiceChip(
                            key: Key('nps_score_$score'),
                            label: Text('$score'),
                            selected: _npsScore == score,
                            onSelected: (_) =>
                                setState(() => _npsScore = score),
                          );
                        }),
                      ),
                      const SizedBox(height: 8),
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          Text(
                            '0–6: Detractor',
                            style: TextStyle(color: c.textMuted, fontSize: 12),
                          ),
                          Text(
                            '7–8: Passive',
                            style: TextStyle(color: c.textMuted, fontSize: 12),
                          ),
                          Text(
                            '9–10: Promoter',
                            style: TextStyle(color: c.textMuted, fontSize: 12),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 14),
                TextField(
                  key: const Key('nps_comment_field'),
                  controller: _commentCtrl,
                  minLines: 2,
                  maxLines: 4,
                  decoration: const InputDecoration(
                    labelText: 'Góp ý thêm (tùy chọn)',
                  ),
                ),
                const SizedBox(height: 16),
                FilledButton(
                  key: const Key('nps_submit_btn'),
                  onPressed: _submitting ? null : _submit,
                  child: Text(_submitting ? 'Đang gửi...' : 'Gửi đánh giá'),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
