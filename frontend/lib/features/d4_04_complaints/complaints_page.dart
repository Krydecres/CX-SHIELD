import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import '../d4_01_alert_channels/alert_channels_page.dart' show formatDateTime;
import 'complaint_api.dart';
import 'complaint_models.dart';

/// D4-04 · Danh sách phản ánh 1-3 sao, lưu trong bảng feedbacks theo schema.
class ComplaintsPage extends StatefulWidget {
  const ComplaintsPage({super.key, required this.session, this.api});

  final SessionController session;
  final ComplaintApi? api;

  @override
  State<ComplaintsPage> createState() => _ComplaintsPageState();
}

class _ComplaintsPageState extends State<ComplaintsPage> {
  late final _api = widget.api ?? ComplaintApi(widget.session.api);
  String? _branchId;
  List<ComplaintItem> _items = const [];
  bool _onlyWithVoice = false;
  bool _loading = true;
  String? _error;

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
    final nextBranchId = widget.session.selectedBranch?.id;
    if (nextBranchId != _branchId) {
      _branchId = nextBranchId;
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
        _items = const [];
        _loading = false;
      });
      return;
    }
    try {
      final items = await _api.list(branchId);
      if (mounted && branchId == _branchId) {
        setState(() {
          _items = items;
          _error = null;
          _loading = false;
        });
      }
    } on ApiException catch (e) {
      // Audit: bỏ qua lỗi của lần tải cũ khi đã chuyển chi nhánh.
      if (mounted && branchId == _branchId) {
        setState(() {
          _error = e.message;
          _loading = false;
        });
      }
    } catch (e) {
      if (mounted && branchId == _branchId) {
        setState(() {
          _error = 'Không thể tải danh sách phản ánh: $e';
          _loading = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) => AdminPage(
    title: 'Khiếu nại nội bộ',
    subtitle: 'D4-04 · Phản ánh 1-3 sao theo chi nhánh đang chọn.',
    actions: OutlinedButton.icon(
      onPressed: _loading ? null : _load,
      icon: const Icon(Icons.refresh, size: 18),
      label: const Text('Làm mới'),
    ),
    children: [
      if (_branchId == null)
        const NoticeBanner(
          message: 'Chọn chi nhánh để xem phản ánh.',
          type: NoticeType.warning,
        )
      else if (_loading)
        const Padding(
          padding: EdgeInsets.all(40),
          child: Center(child: CircularProgressIndicator()),
        )
      else if (_error != null)
        NoticeBanner(
          message: _error!,
          type: NoticeType.error,
          action: TextButton(onPressed: _load, child: const Text('Thử lại')),
        )
      else if (_items.isEmpty)
        const NoticeBanner(
          message: 'Chưa có phản ánh 1-3 sao tại chi nhánh này.',
        )
      else ...[
        Align(
          alignment: Alignment.centerLeft,
          child: Wrap(
            spacing: 8,
            children: [
              FilterChip(
                key: const Key('complaints-voice-filter-chip'),
                avatar: const Icon(Icons.mic_rounded, size: 16),
                label: Text(
                  'Có tệp ghi âm (${_items.where((i) => i.hasVoiceRecording).length})',
                ),
                selected: _onlyWithVoice,
                onSelected: (value) => setState(() => _onlyWithVoice = value),
              ),
            ],
          ),
        ),
        const SizedBox(height: 8),
        if (_filteredItems.isEmpty)
          const NoticeBanner(
            message: 'Không có phản ánh nào có tệp ghi âm tại chi nhánh này.',
          )
        else
          Column(
            children: [
              for (final item in _filteredItems)
                Card(
                  child: ListTile(
                    leading: CircleAvatar(
                      // SCRUM-608 (retest): chữ trắng đậm trên nền đậm để đọc rõ
                      // số sao — trước đây chữ tối trên nền rất nhạt bị chìm.
                      backgroundColor: item.urgentCallback
                          ? const Color(0xFFDC2626)
                          : const Color(0xFFD97706),
                      foregroundColor: Colors.white,
                      child: Text(
                        '${item.starRating}★',
                        style: const TextStyle(
                          fontWeight: FontWeight.bold,
                          color: Colors.white,
                        ),
                      ),
                    ),
                    title: Row(
                      children: [
                        Expanded(
                          child: Text(
                            item.tableCode?.isNotEmpty == true
                                ? item.tableCode!
                                : 'Phản ánh tại chi nhánh',
                            style: const TextStyle(fontWeight: FontWeight.w600),
                          ),
                        ),
                        if (item.hasVoiceRecording)
                          Container(
                            key: Key('complaint-voice-badge-${item.id}'),
                            padding: const EdgeInsets.symmetric(
                              horizontal: 8,
                              vertical: 2,
                            ),
                            decoration: BoxDecoration(
                              color: const Color(0xFFDBEAFE),
                              borderRadius: BorderRadius.circular(12),
                            ),
                            child: const Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Icon(Icons.mic_rounded, size: 13, color: Color(0xFF1D4ED8)),
                                SizedBox(width: 4),
                                Text(
                                  'Có ghi âm',
                                  style: TextStyle(
                                    color: Color(0xFF1D4ED8),
                                    fontSize: 11,
                                    fontWeight: FontWeight.w600,
                                  ),
                                ),
                              ],
                            ),
                          ),
                      ],
                    ),
                    subtitle: Padding(
                      padding: const EdgeInsets.only(top: 6),
                      child: Text(
                        [
                          if (item.submittedAt != null)
                            formatDateTime(item.submittedAt!),
                          if (item.customerPhone?.isNotEmpty == true)
                            item.customerPhone!,
                          _statusLabel(item.status),
                          if (item.commentText?.isNotEmpty == true)
                            item.commentText!,
                        ].join(' · '),
                        maxLines: 3,
                        overflow: TextOverflow.ellipsis,
                      ),
                    ),
                    // SCRUM-608 (retest): hiện badge "Quá hạn" nổi bật khi backend
                    // đánh dấu overdue (quá SLA) để quản lý thấy ngay trong danh sách.
                    trailing: item.overdue
                        ? Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Container(
                                key: const Key('complaint-overdue-badge'),
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 8,
                                  vertical: 3,
                                ),
                                decoration: BoxDecoration(
                                  color: const Color(0xFFDC2626),
                                  borderRadius: BorderRadius.circular(12),
                                ),
                                child: const Text(
                                  'Quá hạn',
                                  style: TextStyle(
                                    color: Colors.white,
                                    fontSize: 12,
                                    fontWeight: FontWeight.bold,
                                  ),
                                ),
                              ),
                              const SizedBox(width: 4),
                              const Icon(Icons.chevron_right),
                            ],
                          )
                        : const Icon(Icons.chevron_right),
                    // Audit: push (không thay stack như go) để nút Quay lại ở D4-05 hoạt động.
                    onTap: () => context.push('/complaints/${item.id}'),
                  ),
                ),
            ],
          ),
      ],
    ],
  );

  List<ComplaintItem> get _filteredItems => _onlyWithVoice
      ? _items.where((i) => i.hasVoiceRecording).toList()
      : _items;
}

String _statusLabel(String status) => switch (status) {
  'IN_PROGRESS' => 'Đang xử lý',
  // SCRUM-606: bước quản lý duyệt phải có nhãn riêng, không rơi về "Mới".
  'PENDING_APPROVAL' => 'Chờ quản lý duyệt',
  'RESOLVED' => 'Đã giải quyết',
  'CLOSED_WITH_NOTE' => 'Đã đóng',
  _ => 'Mới',
};
