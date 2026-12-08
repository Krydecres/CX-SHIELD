import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'review_inbox_api.dart';

/// D4-07 (bản di động) · E35.1 — hộp thư đánh giá Google và trả lời ngay trên điện thoại.
///
/// Dữ liệu do E12.1 đồng bộ; khi E12.1 chưa triển khai, màn hình báo "chưa kết nối"
/// thay vì lỗi và tự hoạt động trở lại khi bảng google_reviews xuất hiện.
class ReviewInboxPage extends StatefulWidget {
  const ReviewInboxPage({super.key, required this.session, this.api});

  final SessionController session;
  final ReviewInboxApi? api;

  @override
  State<ReviewInboxPage> createState() => _ReviewInboxPageState();
}

class _ReviewInboxPageState extends State<ReviewInboxPage> {
  late final _api = widget.api ?? ReviewInboxApi(widget.session.api);

  String _filter = 'ALL';
  ReviewInbox? _inbox;
  List<ReviewTemplate> _templates = const [];
  bool _loading = true;
  String? _error;
  String? _branchId;

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _branchId = widget.session.selectedBranch?.id;
    _load();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    super.dispose();
  }

  void _onSessionChanged() {
    final next = widget.session.selectedBranch?.id;
    if (next != _branchId) {
      _branchId = next;
      _load();
    }
  }

  Future<void> _load() async {
    final branchId = _branchId;
    setState(() {
      _loading = true;
      _error = null;
    });
    if (branchId == null) {
      setState(() {
        _inbox = const ReviewInbox(available: false, total: 0, items: []);
        _loading = false;
      });
      return;
    }
    try {
      final inbox = await _api.list(branchId, status: _filter == 'ALL' ? null : _filter);
      List<ReviewTemplate> templates = const [];
      if (inbox.available) {
        try {
          templates = await _api.templates(branchId);
        } on ApiException {
          templates = const [];
        }
      }
      if (!mounted || branchId != _branchId) return;
      setState(() {
        _inbox = inbox;
        _templates = templates;
        _loading = false;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _error = e.message;
        _loading = false;
      });
    }
  }

  Future<void> _openReply(GoogleReview review) async {
    final branchId = _branchId;
    if (branchId == null) return;
    final sent = await showModalBottomSheet<bool>(
      context: context,
      isScrollControlled: true,
      builder: (_) => _ReplySheet(
        review: review,
        templates: _templates,
        onSubmit: (content) => _api.reply(branchId, review.id, content),
      ),
    );
    if (sent == true) await _load();
  }

  @override
  Widget build(BuildContext context) {
    return AdminPage(
      title: 'Đánh giá Google',
      subtitle: 'D4-07 · Trả lời đánh giá ngay trên điện thoại.',
      actions: OutlinedButton.icon(
        onPressed: _loading ? null : _load,
        icon: const Icon(Icons.refresh, size: 18),
        label: const Text('Làm mới'),
      ),
      children: [
        Wrap(
          spacing: AppSpace.sm,
          children: [
            for (final option in const [
              ('ALL', 'Tất cả'),
              ('PENDING', 'Chờ trả lời'),
              ('REPLIED', 'Đã trả lời'),
            ])
              ChoiceChip(
                label: Text(option.$2),
                selected: _filter == option.$1,
                onSelected: (_) {
                  setState(() => _filter = option.$1);
                  _load();
                },
              ),
          ],
        ),
        const SizedBox(height: AppSpace.lg),
        _buildBody(context),
      ],
    );
  }

  Widget _buildBody(BuildContext context) {
    if (_branchId == null) {
      return const NoticeBanner(message: 'Chọn chi nhánh để xem đánh giá Google.', type: NoticeType.warning);
    }
    if (_loading) {
      return const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()));
    }
    if (_error != null) {
      return NoticeBanner(
        message: _error!,
        type: NoticeType.error,
        action: TextButton(onPressed: _load, child: const Text('Thử lại')),
      );
    }
    final inbox = _inbox;
    if (inbox == null || !inbox.available) {
      return const NoticeBanner(
        message: 'Hộp thư đánh giá Google chưa được kết nối. Cần E12.1 đồng bộ đánh giá từ Google '
            'trước khi trả lời tại đây.',
        type: NoticeType.info,
      );
    }
    if (inbox.items.isEmpty) {
      return const NoticeBanner(message: 'Chưa có đánh giá nào khớp bộ lọc.');
    }
    return Column(
      children: [
        for (final review in inbox.items)
          Card(
            margin: const EdgeInsets.only(bottom: AppSpace.md),
            child: Padding(
              padding: const EdgeInsets.all(AppSpace.lg),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      _RatingBadge(rating: review.rating),
                      const SizedBox(width: AppSpace.md),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(review.author, style: const TextStyle(fontWeight: FontWeight.w600)),
                            if (review.reviewTime != null)
                              Text(
                                _dateTime(review.reviewTime!),
                                style: TextStyle(fontSize: 12, color: context.colors.textMuted),
                              ),
                          ],
                        ),
                      ),
                      if (review.replied)
                        Icon(Icons.mark_chat_read_outlined, size: 18, color: context.colors.success)
                      else
                        Icon(Icons.mark_chat_unread_outlined, size: 18, color: context.colors.accent),
                    ],
                  ),
                  if (review.content.isNotEmpty) ...[
                    const SizedBox(height: AppSpace.md),
                    Text(review.content, style: const TextStyle(height: 1.45)),
                  ],
                  if (review.replied && review.replyContent != null) ...[
                    const SizedBox(height: AppSpace.md),
                    Container(
                      width: double.infinity,
                      padding: const EdgeInsets.all(AppSpace.md),
                      decoration: BoxDecoration(
                        color: context.colors.successSoft,
                        borderRadius: BorderRadius.circular(8),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            'Đã trả lời${review.repliedAt == null ? '' : ' · ${_dateTime(review.repliedAt!)}'}',
                            style: TextStyle(
                              fontSize: 12,
                              fontWeight: FontWeight.w600,
                              color: context.colors.success,
                            ),
                          ),
                          const SizedBox(height: 4),
                          Text(review.replyContent!, style: const TextStyle(height: 1.4)),
                        ],
                      ),
                    ),
                  ] else ...[
                    const SizedBox(height: AppSpace.sm),
                    Align(
                      alignment: Alignment.centerRight,
                      child: FilledButton.tonalIcon(
                        onPressed: () => _openReply(review),
                        icon: const Icon(Icons.reply, size: 18),
                        label: const Text('Trả lời'),
                      ),
                    ),
                  ],
                ],
              ),
            ),
          ),
      ],
    );
  }
}

class _RatingBadge extends StatelessWidget {
  const _RatingBadge({required this.rating});

  final int rating;

  @override
  Widget build(BuildContext context) {
    final negative = rating <= 3;
    return Container(
      width: 38,
      height: 38,
      alignment: Alignment.center,
      decoration: BoxDecoration(
        color: negative ? context.colors.warningSoft : context.colors.successSoft,
        borderRadius: BorderRadius.circular(8),
      ),
      child: Text(
        '$rating★',
        style: TextStyle(
          fontSize: 13,
          fontWeight: FontWeight.w700,
          color: negative ? context.colors.warning : context.colors.success,
        ),
      ),
    );
  }
}

/// Khung soạn trả lời: chọn mẫu có sẵn hoặc tự viết, gửi xong trả `true` để tải lại danh sách.
class _ReplySheet extends StatefulWidget {
  const _ReplySheet({required this.review, required this.templates, required this.onSubmit});

  final GoogleReview review;
  final List<ReviewTemplate> templates;
  final Future<GoogleReview> Function(String content) onSubmit;

  @override
  State<_ReplySheet> createState() => _ReplySheetState();
}

class _ReplySheetState extends State<_ReplySheet> {
  final _controller = TextEditingController();
  bool _sending = false;
  String? _error;

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final content = _controller.text.trim();
    if (content.isEmpty) {
      setState(() => _error = 'Vui lòng nhập nội dung trả lời.');
      return;
    }
    setState(() {
      _sending = true;
      _error = null;
    });
    try {
      await widget.onSubmit(content);
      if (mounted) Navigator.of(context).pop(true);
    } on ApiException catch (e) {
      if (mounted) {
        setState(() {
          _error = e.message;
          _sending = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: EdgeInsets.only(
        left: AppSpace.lg,
        right: AppSpace.lg,
        top: AppSpace.lg,
        bottom: MediaQuery.viewInsetsOf(context).bottom + AppSpace.lg,
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text('Trả lời ${widget.review.author}', style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 16)),
          const SizedBox(height: AppSpace.sm),
          Text(
            widget.review.content,
            maxLines: 3,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(color: context.colors.textSecondary, fontSize: 13),
          ),
          const SizedBox(height: AppSpace.md),
          if (widget.templates.isNotEmpty)
            Wrap(
              spacing: AppSpace.sm,
              runSpacing: AppSpace.xs,
              children: [
                for (final template in widget.templates.take(4))
                  ActionChip(
                    label: Text(
                      template.content.length > 28 ? '${template.content.substring(0, 28)}…' : template.content,
                      style: const TextStyle(fontSize: 12),
                    ),
                    onPressed: () => setState(() => _controller.text = template.content),
                  ),
              ],
            ),
          const SizedBox(height: AppSpace.md),
          TextField(
            controller: _controller,
            minLines: 3,
            maxLines: 6,
            maxLength: 4000,
            decoration: const InputDecoration(labelText: 'Nội dung trả lời', border: OutlineInputBorder()),
          ),
          if (_error != null) ...[
            const SizedBox(height: AppSpace.sm),
            Text(_error!, style: TextStyle(color: context.colors.error, fontSize: 12)),
          ],
          const SizedBox(height: AppSpace.md),
          FilledButton(
            onPressed: _sending ? null : _submit,
            child: _sending
                ? const SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2))
                : const Text('Gửi trả lời'),
          ),
        ],
      ),
    );
  }
}

String _dateTime(DateTime value) =>
    '${value.hour.toString().padLeft(2, '0')}:${value.minute.toString().padLeft(2, '0')} · '
    '${value.day.toString().padLeft(2, '0')}/${value.month.toString().padLeft(2, '0')}/${value.year}';
