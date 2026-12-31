import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'ab_test_api.dart';

/// D6-09 · A/B test nội dung phễu & đo tỷ lệ chuyển đổi từng phiên bản (SCRUM-490 / E34.3).
class AbTestsPage extends StatefulWidget {
  const AbTestsPage({
    super.key,
    required this.session,
    this.api,
  });

  final SessionController session;
  final AbTestApi? api;

  @override
  State<AbTestsPage> createState() => _AbTestsPageState();
}

class _AbTestsPageState extends State<AbTestsPage> {
  late final AbTestApi _api = widget.api ?? AbTestApi(widget.session.api);

  bool _loading = true;
  String? _error;
  String? _notice;
  AbTestListModel? _data;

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
        _error = 'Chưa chọn doanh nghiệp để tải danh sách A/B test.';
      });
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final res = await _api.listTests(bizId);
      if (!mounted) return;
      setState(() {
        _data = res;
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
        _error = 'Không thể tải danh sách thử nghiệm A/B: $e';
        _loading = false;
      });
    }
  }

  Future<void> _selectWinner(AbTestModel test, String variantKey) async {
    final bizId = _businessId;
    if (bizId == null) return;
    setState(() {
      _error = null;
      _notice = null;
    });
    try {
      await _api.selectWinner(bizId, test.id, variantKey);
      await _load();
      if (!mounted) return;
      setState(() {
        _notice =
            'Đã giữ lại Phiên bản $variantKey làm phiên bản chính thức cho "${test.name}".';
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    }
  }

  Future<void> _deleteTest(AbTestModel test) async {
    final bizId = _businessId;
    if (bizId == null) return;
    try {
      await _api.deleteTest(bizId, test.id);
      await _load();
      if (!mounted) return;
      setState(() => _notice = 'Đã xóa thử nghiệm "${test.name}".');
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    }
  }

  Future<void> _openCreateDialog() async {
    final bizId = _businessId;
    if (bizId == null) return;
    final payload = await showDialog<Map<String, dynamic>>(
      context: context,
      builder: (ctx) => _AbTestEditorDialog(
        branchId: widget.session.selectedBranch?.id,
      ),
    );
    if (payload == null) return;
    setState(() {
      _error = null;
      _notice = null;
    });
    try {
      await _api.createTest(bizId, payload);
      await _load();
      if (!mounted) return;
      setState(() => _notice = 'Đã khởi chạy thử nghiệm A/B nội dung phễu mới.');
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() => _error = e.message);
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final canManage = _data?.canManage ?? false;
    final items = _data?.items ?? const <AbTestModel>[];

    return AdminPage(
      title: 'A/B test nội dung phễu',
      subtitle:
          'D6-09 · Chạy song song 2 phiên bản lời mời đánh giá, so sánh tỷ lệ hoàn thành khảo sát & bấm sang Google.',
      actions: canManage
          ? FilledButton.icon(
              key: const Key('ab_test_create_btn'),
              onPressed: _loading ? null : _openCreateDialog,
              icon: const Icon(Icons.science_outlined, size: 18),
              label: const Text('Tạo thử nghiệm A/B'),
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
        else if (items.isEmpty)
          Container(
            padding: const EdgeInsets.all(24),
            decoration: BoxDecoration(
              color: c.surface,
              borderRadius: BorderRadius.circular(12),
              border: Border.all(color: c.border),
            ),
            child: const Text(
              'Chưa có thử nghiệm A/B nào. Nhấn "Tạo thử nghiệm A/B" để đối chiếu hai phiên bản lời mời.',
            ),
          )
        else
          ...items.map(
            (test) => Padding(
              padding: const EdgeInsets.only(bottom: 16),
              child: _AbTestCard(
                test: test,
                canManage: canManage,
                onSelectWinner: (key) => _selectWinner(test, key),
                onDelete: () => _deleteTest(test),
              ),
            ),
          ),
      ],
    );
  }
}

class _AbTestCard extends StatelessWidget {
  const _AbTestCard({
    required this.test,
    required this.canManage,
    required this.onSelectWinner,
    required this.onDelete,
  });

  final AbTestModel test;
  final bool canManage;
  final ValueChanged<String> onSelectWinner;
  final VoidCallback onDelete;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    final concluded = test.status == 'CONCLUDED';

    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: c.surface,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: c.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      test.name,
                      style: TextStyle(
                        color: c.textPrimary,
                        fontSize: 16,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      concluded
                          ? 'Đã kết thúc · Giữ lại Bản ${test.winnerVariantKey}'
                          : 'Trạng thái: ${test.status == 'RUNNING' ? 'Đang chạy' : 'Tạm dừng'}${test.recommendedWinner != null ? " · Gợi ý hiệu quả hơn: Bản ${test.recommendedWinner}" : ""}',
                      style: TextStyle(color: c.textSecondary, fontSize: 13),
                    ),
                  ],
                ),
              ),
              if (canManage)
                IconButton(
                  tooltip: 'Xóa thử nghiệm',
                  onPressed: onDelete,
                  icon: const Icon(Icons.delete_outline),
                ),
            ],
          ),
          const SizedBox(height: 14),
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Expanded(
                child: _VariantColumn(
                  variant: test.variantA,
                  isWinner: test.winnerVariantKey == 'A',
                  isRecommended: test.recommendedWinner == 'A',
                  canSelectWinner: canManage && !concluded,
                  onSelect: () => onSelectWinner('A'),
                  testId: test.id,
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: _VariantColumn(
                  variant: test.variantB,
                  isWinner: test.winnerVariantKey == 'B',
                  isRecommended: test.recommendedWinner == 'B',
                  canSelectWinner: canManage && !concluded,
                  onSelect: () => onSelectWinner('B'),
                  testId: test.id,
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _VariantColumn extends StatelessWidget {
  const _VariantColumn({
    required this.variant,
    required this.isWinner,
    required this.isRecommended,
    required this.canSelectWinner,
    required this.onSelect,
    required this.testId,
  });

  final AbTestVariantModel variant;
  final bool isWinner;
  final bool isRecommended;
  final bool canSelectWinner;
  final VoidCallback onSelect;
  final String testId;

  @override
  Widget build(BuildContext context) {
    final c = context.colors;
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: c.background,
        borderRadius: BorderRadius.circular(10),
        border: Border.all(
          color: isWinner || isRecommended ? c.accent : c.border,
          width: isWinner ? 2 : 1,
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: double.infinity,
            child: Wrap(
              alignment: WrapAlignment.spaceBetween,
              crossAxisAlignment: WrapCrossAlignment.center,
              spacing: 8,
              children: [
                Text(
                  'Phiên bản ${variant.variantKey} (${variant.trafficWeight}%)',
                  style: TextStyle(
                    color: c.textPrimary,
                    fontWeight: FontWeight.w700,
                    fontSize: 14,
                  ),
                ),
                if (isWinner)
                  Text(
                    'ĐÃ GIỮ LẠI',
                    style: TextStyle(
                      color: c.success,
                      fontWeight: FontWeight.w700,
                      fontSize: 11,
                    ),
                  )
                else if (isRecommended)
                  Text(
                    'HIỆU QUẢ HƠN',
                    style: TextStyle(
                      color: c.accent,
                      fontWeight: FontWeight.w700,
                      fontSize: 11,
                    ),
                  ),
              ],
            ),
          ),
          const SizedBox(height: 8),
          Text(
            'Lời mời: "${variant.headlineText}"',
            style: TextStyle(color: c.textPrimary, fontSize: 13),
          ),
          const SizedBox(height: 4),
          Text(
            'Nút CTA: "${variant.ctaText}" · Vị trí: ${_posLabel(variant.buttonPosition)}',
            style: TextStyle(color: c.textMuted, fontSize: 12),
          ),
          if (variant.bannerImageUrl != null &&
              variant.bannerImageUrl!.isNotEmpty) ...[
            const SizedBox(height: 4),
            Text(
              'Ảnh minh họa: ${variant.bannerImageUrl}',
              style: TextStyle(color: c.textMuted, fontSize: 12),
              overflow: TextOverflow.ellipsis,
            ),
          ],
          const Divider(height: 20),
          Text(
            'Lượt hiển thị: ${variant.impressions}',
            style: TextStyle(color: c.textSecondary, fontSize: 12),
          ),
          const SizedBox(height: 4),
          Text(
            'Hoàn thành khảo sát: ${variant.completionRatePct.toStringAsFixed(1)}% (${variant.surveyCompletions})',
            style: TextStyle(
              color: c.textPrimary,
              fontWeight: FontWeight.w600,
              fontSize: 13,
            ),
          ),
          const SizedBox(height: 4),
          Text(
            'Tỷ lệ bấm sang Google: ${variant.googleCtrPct.toStringAsFixed(1)}% (${variant.googleClicks})',
            style: TextStyle(
              color: c.accent,
              fontWeight: FontWeight.w700,
              fontSize: 13,
            ),
          ),
          if (canSelectWinner) ...[
            const SizedBox(height: 12),
            OutlinedButton.icon(
              key: Key('ab_select_winner_${testId}_${variant.variantKey}'),
              onPressed: onSelect,
              icon: const Icon(Icons.emoji_events_outlined, size: 16),
              label: Text('Giữ lại Bản ${variant.variantKey}'),
            ),
          ],
        ],
      ),
    );
  }
}

class _AbTestEditorDialog extends StatefulWidget {
  const _AbTestEditorDialog({this.branchId});

  final String? branchId;

  @override
  State<_AbTestEditorDialog> createState() => _AbTestEditorDialogState();
}

class _AbTestEditorDialogState extends State<_AbTestEditorDialog> {
  final TextEditingController _nameCtrl = TextEditingController();
  final TextEditingController _weightACtrl = TextEditingController(text: '50');
  final TextEditingController _headlineACtrl = TextEditingController(
    text: 'Chia sẻ cảm nhận trong 15 giây để giúp chúng tôi phục vụ tốt hơn!',
  );
  final TextEditingController _ctaACtrl = TextEditingController(
    text: 'Đánh giá trên Google',
  );
  final TextEditingController _imgACtrl = TextEditingController();
  String _posA = 'BOTTOM';

  final TextEditingController _headlineBCtrl = TextEditingController(
    text: 'Đánh giá 15 giây — Nhận ngay Voucher ưu đãi cho lần ghé tới!',
  );
  final TextEditingController _ctaBCtrl = TextEditingController(
    text: 'Nhận quà & Đánh giá Google',
  );
  final TextEditingController _imgBCtrl = TextEditingController();
  String _posB = 'STICKY_BOTTOM';

  String? _validationError;

  @override
  void dispose() {
    _nameCtrl.dispose();
    _weightACtrl.dispose();
    _headlineACtrl.dispose();
    _ctaACtrl.dispose();
    _imgACtrl.dispose();
    _headlineBCtrl.dispose();
    _ctaBCtrl.dispose();
    _imgBCtrl.dispose();
    super.dispose();
  }

  void _submit() {
    final name = _nameCtrl.text.trim();
    final weightA = int.tryParse(_weightACtrl.text.trim());
    if (name.isEmpty) {
      setState(() => _validationError = 'Vui lòng nhập tên thử nghiệm A/B.');
      return;
    }
    if (weightA == null || weightA < 10 || weightA > 90) {
      setState(
        () => _validationError = 'Tỷ lệ lưu lượng Bản A phải từ 10% đến 90%.',
      );
      return;
    }
    final weightB = 100 - weightA;
    if (_headlineACtrl.text.trim().length < 5 ||
        _headlineBCtrl.text.trim().length < 5) {
      setState(
        () => _validationError = 'Lời mời đánh giá mỗi bản cần ít nhất 5 ký tự.',
      );
      return;
    }

    Navigator.of(context).pop({
      'branchId': widget.branchId,
      'name': name,
      'status': 'RUNNING',
      'variantA': {
        'trafficWeight': weightA,
        'headlineText': _headlineACtrl.text.trim(),
        'ctaText': _ctaACtrl.text.trim(),
        'bannerImageUrl':
            _imgACtrl.text.trim().isEmpty ? null : _imgACtrl.text.trim(),
        'buttonPosition': _posA,
      },
      'variantB': {
        'trafficWeight': weightB,
        'headlineText': _headlineBCtrl.text.trim(),
        'ctaText': _ctaBCtrl.text.trim(),
        'bannerImageUrl':
            _imgBCtrl.text.trim().isEmpty ? null : _imgBCtrl.text.trim(),
        'buttonPosition': _posB,
      },
    });
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('Tạo thử nghiệm A/B nội dung phễu'),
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
                key: const Key('ab_name_field'),
                controller: _nameCtrl,
                decoration:
                    const InputDecoration(labelText: 'Tên chiến dịch A/B *'),
              ),
              const SizedBox(height: 10),
              TextField(
                key: const Key('ab_weight_a_field'),
                controller: _weightACtrl,
                keyboardType: TextInputType.number,
                decoration: const InputDecoration(
                  labelText: 'Tỷ lệ lưu lượng Bản A (%) · Bản B tự bù đủ 100%',
                ),
              ),
              const Divider(height: 24),
              const Text(
                'Phiên bản A',
                style: TextStyle(fontWeight: FontWeight.w700),
              ),
              const SizedBox(height: 8),
              TextField(
                controller: _headlineACtrl,
                decoration:
                    const InputDecoration(labelText: 'Lời mời đánh giá Bản A'),
              ),
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: _ctaACtrl,
                      decoration:
                          const InputDecoration(labelText: 'Nhãn nút Bản A'),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: DropdownButtonFormField<String>(
                      isExpanded: true,
                      initialValue: _posA,
                      decoration:
                          const InputDecoration(labelText: 'Vị trí nút Bản A'),
                      items: const [
                        DropdownMenuItem(value: 'TOP', child: Text('Đầu trang')),
                        DropdownMenuItem(
                          value: 'BOTTOM',
                          child: Text('Cuối trang'),
                        ),
                        DropdownMenuItem(
                          value: 'STICKY_BOTTOM',
                          child: Text('Ghim nổi cuối màn hình'),
                        ),
                      ],
                      onChanged: (v) {
                        if (v != null) setState(() => _posA = v);
                      },
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              TextField(
                controller: _imgACtrl,
                decoration: const InputDecoration(
                  labelText: 'URL ảnh minh họa Bản A (tùy chọn)',
                ),
              ),
              const Divider(height: 24),
              const Text(
                'Phiên bản B',
                style: TextStyle(fontWeight: FontWeight.w700),
              ),
              const SizedBox(height: 8),
              TextField(
                controller: _headlineBCtrl,
                decoration:
                    const InputDecoration(labelText: 'Lời mời đánh giá Bản B'),
              ),
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: _ctaBCtrl,
                      decoration:
                          const InputDecoration(labelText: 'Nhãn nút Bản B'),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: DropdownButtonFormField<String>(
                      isExpanded: true,
                      initialValue: _posB,
                      decoration:
                          const InputDecoration(labelText: 'Vị trí nút Bản B'),
                      items: const [
                        DropdownMenuItem(value: 'TOP', child: Text('Đầu trang')),
                        DropdownMenuItem(
                          value: 'BOTTOM',
                          child: Text('Cuối trang'),
                        ),
                        DropdownMenuItem(
                          value: 'STICKY_BOTTOM',
                          child: Text('Ghim nổi cuối màn hình'),
                        ),
                      ],
                      onChanged: (v) {
                        if (v != null) setState(() => _posB = v);
                      },
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              TextField(
                controller: _imgBCtrl,
                decoration: const InputDecoration(
                  labelText: 'URL ảnh minh họa Bản B (tùy chọn)',
                ),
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
          key: const Key('ab_dialog_save_btn'),
          onPressed: _submit,
          child: const Text('Bắt đầu A/B test'),
        ),
      ],
    );
  }
}

String _posLabel(String pos) {
  switch (pos) {
    case 'TOP':
      return 'Đầu trang';
    case 'STICKY_BOTTOM':
      return 'Ghim nổi cuối màn';
    default:
      return 'Cuối trang';
  }
}
