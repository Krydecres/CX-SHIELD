import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import 'review_inbox_api.dart';

/// D4-07 (bản di động) · E35.1 — hộp thư đánh giá Google và trả lời ngay trên điện thoại.
///
/// SCRUM-155/156 (E12.1–E12.2): dữ liệu do backend đồng bộ từ Google Business
/// Profile (hoặc dữ liệu mẫu cục bộ khi chưa cấu hình OAuth); thư viện mẫu trả
/// lời được quản lý CRUD ngay trên màn hình này. Khi bảng google_reviews chưa
/// tồn tại (chưa chạy migration E12), màn hình báo "chưa kết nối" thay vì lỗi.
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
  bool _syncing = false;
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

  /// SCRUM-155 (E12.1): đồng bộ đánh giá Google về hộp thư rồi tải lại danh sách.
  Future<void> _sync() async {
    final branchId = _branchId;
    if (branchId == null || _syncing) return;
    setState(() => _syncing = true);
    try {
      final result = await _api.sync(branchId);
      if (!mounted) return;
      // SCRUM-605: không còn dữ liệu mẫu — thông báo theo mode thật của backend.
      final message = switch (result.mode) {
        'GOOGLE_API' =>
          'Đã đồng bộ đánh giá: nhập mới ${result.imported}, bỏ qua ${result.skipped}.',
        'NOT_CONFIGURED' =>
          'Chưa cấu hình kết nối Google Business Profile nên chưa đồng bộ được đánh giá nào.',
        'GOOGLE_ERROR' =>
          'Đồng bộ Google thất bại, chưa nhập thêm đánh giá nào. Vui lòng thử lại sau.',
        'UNAVAILABLE' =>
          'Hộp thư đánh giá chưa sẵn sàng. Vui lòng kiểm tra lại cấu hình kết nối.',
        _ =>
          'Đã đồng bộ đánh giá: nhập mới ${result.imported}, bỏ qua ${result.skipped}.',
      };
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(message)),
      );
      await _load();
    } on ApiException catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(e.message)));
      }
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text('Không thể đồng bộ đánh giá: $e')),
        );
      }
    } finally {
      if (mounted) setState(() => _syncing = false);
    }
  }

  /// SCRUM-156 (E12.2): mở dialog quản lý thư viện mẫu trả lời; đóng dialog thì tải lại mẫu.
  Future<void> _openTemplateManager() async {
    final branchId = _branchId;
    if (branchId == null) return;
    await showDialog<void>(
      context: context,
      builder: (_) => _TemplateManagerDialog(
        api: _api,
        branchId: branchId,
        initialTemplates: _templates,
      ),
    );
    if (mounted) await _load();
  }

  @override
  Widget build(BuildContext context) {
    return AdminPage(
      title: 'Đánh giá Google',
      subtitle: 'D4-07 · Trả lời đánh giá ngay trên điện thoại.',
      actions: Wrap(
        spacing: AppSpace.sm,
        runSpacing: AppSpace.sm,
        children: [
          FilledButton.icon(
            key: const Key('review-sync-button'),
            onPressed: _syncing || _loading || _branchId == null ? null : _sync,
            icon: _syncing
                ? const SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2))
                : const Icon(Icons.sync, size: 18),
            label: const Text('Đồng bộ đánh giá'),
          ),
          OutlinedButton.icon(
            key: const Key('review-templates-button'),
            onPressed: _branchId == null ? null : _openTemplateManager,
            icon: const Icon(Icons.library_books_outlined, size: 18),
            label: const Text('Quản lý mẫu trả lời'),
          ),
          OutlinedButton.icon(
            onPressed: _loading ? null : _load,
            icon: const Icon(Icons.refresh, size: 18),
            label: const Text('Làm mới'),
          ),
        ],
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
        message: 'Hộp thư đánh giá Google chưa được kết nối cơ sở dữ liệu. '
            'Bấm "Đồng bộ đánh giá" để nhập đánh giá về hộp thư (đồng bộ thật từ Google Business Profile '
            'khi đã cấu hình OAuth, hoặc dùng dữ liệu mẫu cục bộ khi chưa có).',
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
                          // SCRUM-156 (E12.2): trạng thái đồng bộ câu trả lời lên Google.
                          if (review.replySyncStatus == 'SYNCED' ||
                              review.replySyncStatus == 'QUEUED_LOCAL') ...[
                            const SizedBox(height: 4),
                            Text(
                              review.replySyncStatus == 'SYNCED'
                                  ? 'Đã đồng bộ lên Google'
                                  : 'Đã lưu cục bộ · chờ đồng bộ lên Google',
                              style: TextStyle(fontSize: 12, color: context.colors.textMuted),
                            ),
                          ],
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
  void initState() {
    super.initState();
    // SCRUM-609: gõ tiếp sau lỗi gửi là xóa lỗi cũ ngay.
    _controller.addListener(() {
      if (_error == null || !mounted) return;
      setState(() => _error = null);
    });
  }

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

/// SCRUM-156 (E12.2): dialog quản lý thư viện mẫu trả lời — thêm / sửa / xóa mẫu
/// cho chi nhánh hiện tại (kèm các mẫu toàn cục do hệ thống seed).
class _TemplateManagerDialog extends StatefulWidget {
  const _TemplateManagerDialog({
    required this.api,
    required this.branchId,
    required this.initialTemplates,
  });

  final ReviewInboxApi api;
  final String branchId;
  final List<ReviewTemplate> initialTemplates;

  @override
  State<_TemplateManagerDialog> createState() => _TemplateManagerDialogState();
}

class _TemplateManagerDialogState extends State<_TemplateManagerDialog> {
  late List<ReviewTemplate> _items = List.of(widget.initialTemplates);
  final _controller = TextEditingController();
  String? _editingId;
  bool _busy = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    // SCRUM-609: bắt đầu gõ lại là xóa lỗi cũ ngay, không để bám dính khi thao tác tiếp.
    _controller.addListener(_clearErrorOnEdit);
  }

  void _clearErrorOnEdit() {
    if (_error == null || !mounted) return;
    setState(() => _error = null);
  }

  @override
  void dispose() {
    _controller.removeListener(_clearErrorOnEdit);
    _controller.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    final content = _controller.text.trim();
    if (content.isEmpty || _busy) {
      if (content.isEmpty) setState(() => _error = 'Vui lòng nhập nội dung mẫu trả lời.');
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final editingId = _editingId;
      final saved = editingId == null
          ? await widget.api.createTemplate(widget.branchId, content)
          : await widget.api.updateTemplate(widget.branchId, editingId, content);
      if (!mounted) return;
      setState(() {
        if (editingId == null) {
          _items = [saved, ..._items];
        } else {
          _items = _items.map((item) => item.id == saved.id ? saved : item).toList();
        }
        _controller.clear();
        _editingId = null;
      });
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } catch (e) {
      if (mounted) setState(() => _error = 'Không thể lưu mẫu trả lời: $e');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  /// SCRUM-609: xóa mẫu phải hỏi xác nhận trước khi gọi API xóa.
  Future<bool> _confirmDelete(ReviewTemplate template) async {
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('Xóa mẫu trả lời?'),
        content: Text(
          'Mẫu sau sẽ bị xóa khỏi thư viện và không khôi phục được:\n\n${template.content}',
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(dialogContext).pop(false),
            child: const Text('Hủy'),
          ),
          FilledButton(
            key: const Key('review-template-confirm-delete-button'),
            onPressed: () => Navigator.of(dialogContext).pop(true),
            style: FilledButton.styleFrom(
              backgroundColor: Theme.of(dialogContext).colorScheme.error,
            ),
            child: const Text('Xóa'),
          ),
        ],
      ),
    );
    return confirmed ?? false;
  }

  Future<void> _delete(ReviewTemplate template) async {
    if (_busy) return;
    if (!await _confirmDelete(template)) return;
    if (!mounted) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await widget.api.deleteTemplate(widget.branchId, template.id);
      if (!mounted) return;
      setState(() {
        _items = _items.where((item) => item.id != template.id).toList();
        if (_editingId == template.id) {
          _editingId = null;
          _controller.clear();
        }
      });
    } on ApiException catch (e) {
      if (mounted) setState(() => _error = e.message);
    } catch (e) {
      if (mounted) setState(() => _error = 'Không thể xóa mẫu trả lời: $e');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  void _startEdit(ReviewTemplate template) {
    setState(() {
      _editingId = template.id;
      _controller.text = template.content;
      _error = null;
    });
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('Quản lý mẫu trả lời'),
      content: SizedBox(
        width: 520,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (_error != null) ...[
              Text(_error!, style: TextStyle(color: context.colors.error)),
              const SizedBox(height: AppSpace.md),
            ],
            ConstrainedBox(
              constraints: const BoxConstraints(maxHeight: 300),
              child: _items.isEmpty
                  ? const Text('Chưa có mẫu trả lời nào. Hãy thêm mẫu đầu tiên bên dưới.')
                  : ListView(
                      shrinkWrap: true,
                      children: [
                        for (final template in _items)
                          ListTile(
                            contentPadding: EdgeInsets.zero,
                            title: Text(
                              template.content,
                              maxLines: 3,
                              overflow: TextOverflow.ellipsis,
                            ),
                            trailing: template.shared
                                ? const Text('Mẫu chung')
                                : Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                IconButton(
                                  tooltip: 'Sửa mẫu',
                                  onPressed: _busy ? null : () => _startEdit(template),
                                  icon: const Icon(Icons.edit_outlined, size: 18),
                                ),
                                IconButton(
                                  tooltip: 'Xóa mẫu',
                                  onPressed: _busy ? null : () => _delete(template),
                                  icon: const Icon(Icons.delete_outline, size: 18),
                                ),
                              ],
                            ),
                          ),
                      ],
                    ),
            ),
            const SizedBox(height: AppSpace.md),
            TextField(
              key: const Key('review-template-content-field'),
              controller: _controller,
              minLines: 2,
              maxLines: 4,
              maxLength: 2000,
              decoration: InputDecoration(
                labelText: _editingId == null ? 'Nội dung mẫu mới' : 'Sửa nội dung mẫu',
                border: const OutlineInputBorder(),
              ),
            ),
            const SizedBox(height: AppSpace.md),
            Row(
              mainAxisAlignment: MainAxisAlignment.end,
              children: [
                if (_editingId != null)
                  TextButton(
                    onPressed: _busy
                        ? null
                        : () => setState(() {
                              _editingId = null;
                              _controller.clear();
                              // SCRUM-609: hủy sửa cũng xóa lỗi cũ.
                              _error = null;
                            }),
                    child: const Text('Hủy sửa'),
                  ),
                const SizedBox(width: AppSpace.sm),
                FilledButton(
                  key: const Key('review-template-save-button'),
                  onPressed: _busy ? null : _save,
                  child: _busy
                      ? const SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2))
                      : Text(_editingId == null ? 'Thêm mẫu' : 'Lưu mẫu'),
                ),
              ],
            ),
          ],
        ),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.of(context).pop(), child: const Text('Đóng')),
      ],
    );
  }
}

String _dateTime(DateTime value) =>
    '${value.hour.toString().padLeft(2, '0')}:${value.minute.toString().padLeft(2, '0')} · '
    '${value.day.toString().padLeft(2, '0')}/${value.month.toString().padLeft(2, '0')}/${value.year}';
