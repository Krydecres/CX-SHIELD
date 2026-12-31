import 'package:flutter/material.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/notice_banner.dart';
import '../d4_01_alert_channels/alert_channels_page.dart' show formatDateTime;
import 'customer_segment_models.dart';
import 'customer_segment_service.dart';

/// D4-09 · Danh sách khách hàng phân nhóm (Customer Segment Hub - E9.2).
class CustomerSegmentsPage extends StatefulWidget {
  const CustomerSegmentsPage({
    super.key,
    required this.session,
    this.service,
  });

  final SessionController session;
  final CustomerSegmentService? service;

  @override
  State<CustomerSegmentsPage> createState() => _CustomerSegmentsPageState();
}

class _CustomerSegmentsPageState extends State<CustomerSegmentsPage> {
  late final CustomerSegmentService _service =
      widget.service ?? CustomerSegmentService(widget.session.api);

  CustomerSegmentType _selectedSegment = CustomerSegmentType.promoters;
  final TextEditingController _searchController = TextEditingController();
  String? _branchId;

  bool _loading = true;
  String? _loadError;
  CustomerSegmentPage? _pageData;
  int _currentPage = 0;
  static const int _pageSize = 20;

  @override
  void initState() {
    super.initState();
    widget.session.addListener(_onSessionChanged);
    _branchId = widget.session.selectedBranch?.id;
    _loadSegments();
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    _searchController.dispose();
    super.dispose();
  }

  void _onSessionChanged() {
    final nextBranchId = widget.session.selectedBranch?.id;
    if (nextBranchId != _branchId) {
      _branchId = nextBranchId;
      _currentPage = 0;
      _loadSegments();
    }
  }

  Future<void> _loadSegments() async {
    setState(() {
      _loading = true;
      _loadError = null;
    });
    try {
      final result = await _service.listSegments(
        branchId: _branchId,
        segment: _selectedSegment,
        search: _searchController.text,
        page: _currentPage,
        size: _pageSize,
      );
      if (!mounted) return;
      setState(() {
        _pageData = result;
        _loading = false;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _loadError = e.message;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _loadError = 'Không thể tải danh sách khách hàng phân nhóm: $e';
        _loading = false;
      });
    }
  }

  void _onSelectSegment(CustomerSegmentType segment) {
    if (_selectedSegment == segment) return;
    setState(() {
      _selectedSegment = segment;
      _currentPage = 0;
    });
    _loadSegments();
  }

  Future<void> _openComplaintHistory(CustomerSegmentItem item) async {
    await showDialog<void>(
      context: context,
      builder: (context) => _ComplaintHistoryDialog(
        customer: item,
        service: _service,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return AdminPage(
      title: 'Khách hàng phân nhóm',
      subtitle: 'D4-09 · Danh sách khách hàng theo nhóm Promoters và Detractors.',
      actions: OutlinedButton.icon(
        onPressed: _loading ? null : _loadSegments,
        icon: const Icon(Icons.refresh, size: 18),
        label: const Text('Làm mới'),
      ),
      children: [
        _buildFilterBar(),
        const SizedBox(height: 16),
        if (_loading)
          const Padding(
            padding: EdgeInsets.symmetric(vertical: 48),
            child: Center(child: CircularProgressIndicator()),
          )
        else if (_loadError != null)
          NoticeBanner(
            message: _loadError!,
            type: NoticeType.error,
          )
        else
          _buildContent(),
      ],
    );
  }

  Widget _buildFilterBar() {
    return Wrap(
      spacing: 12,
      runSpacing: 12,
      crossAxisAlignment: WrapCrossAlignment.center,
      alignment: WrapAlignment.spaceBetween,
      children: [
        SegmentedButton<CustomerSegmentType>(
          segments: CustomerSegmentType.values
              .map(
                (type) => ButtonSegment<CustomerSegmentType>(
                  value: type,
                  label: Text('${type.label} (${type.subtitle})'),
                  icon: Icon(
                    type == CustomerSegmentType.promoters
                        ? Icons.sentiment_satisfied_alt
                        : Icons.sentiment_dissatisfied,
                    size: 18,
                  ),
                ),
              )
              .toList(),
          selected: {_selectedSegment},
          onSelectionChanged: (selection) {
            if (selection.isNotEmpty) {
              _onSelectSegment(selection.first);
            }
          },
        ),
        SizedBox(
          width: 300,
          child: TextField(
            controller: _searchController,
            decoration: InputDecoration(
              hintText: 'Tìm theo tên hoặc SĐT...',
              prefixIcon: const Icon(Icons.search, size: 18),
              suffixIcon: _searchController.text.isNotEmpty
                  ? IconButton(
                      icon: const Icon(Icons.clear, size: 18),
                      onPressed: () {
                        _searchController.clear();
                        _currentPage = 0;
                        _loadSegments();
                      },
                    )
                  : null,
              isDense: true,
              border: const OutlineInputBorder(),
            ),
            onSubmitted: (_) {
              _currentPage = 0;
              _loadSegments();
            },
          ),
        ),
      ],
    );
  }

  Widget _buildContent() {
    final items = _pageData?.items ?? const [];
    if (items.isEmpty) {
      return Card(
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 48, horizontal: 24),
          child: Column(
            children: [
              Icon(
                Icons.people_outline,
                size: 48,
                color: Colors.grey.shade500,
              ),
              const SizedBox(height: 12),
              Text(
                'Chưa có khách hàng trong nhóm ${_selectedSegment.label}',
                style: Theme.of(context).textTheme.titleMedium,
              ),
              const SizedBox(height: 4),
              Text(
                'Dữ liệu sẽ hiển thị khi có khách hàng được phân loại vào nhóm này.',
                style: Theme.of(context).textTheme.bodySmall,
              ),
            ],
          ),
        ),
      );
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Card(
          child: SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: DataTable(
              columns: const [
                DataColumn(label: Text('Khách hàng')),
                DataColumn(label: Text('Số điện thoại')),
                DataColumn(label: Text('Đánh giá gần nhất')),
                DataColumn(label: Text('Số khiếu nại')),
                DataColumn(label: Text('Tương tác gần nhất')),
                DataColumn(label: Text('Thao tác')),
              ],
              rows: items.map((item) {
                return DataRow(
                  cells: [
                    DataCell(Text(item.displayName)),
                    DataCell(Text(item.customerPhone ?? '—')),
                    DataCell(Text(item.lastRating != null ? '${item.lastRating} sao' : '—')),
                    DataCell(Text('${item.complaintCount}')),
                    DataCell(Text(
                      item.lastInteractionAt != null
                          ? formatDateTime(item.lastInteractionAt!)
                          : '—',
                    )),
                    DataCell(
                      TextButton.icon(
                        onPressed: () => _openComplaintHistory(item),
                        icon: const Icon(Icons.history, size: 16),
                        label: const Text('Lịch sử khiếu nại'),
                      ),
                    ),
                  ],
                );
              }).toList(),
            ),
          ),
        ),
        if ((_pageData?.totalPages ?? 0) > 1) ...[
          const SizedBox(height: 12),
          Row(
            mainAxisAlignment: MainAxisAlignment.end,
            children: [
              Text(
                'Trang ${_currentPage + 1} / ${_pageData!.totalPages} (${_pageData!.totalElements} khách hàng)',
              ),
              const SizedBox(width: 12),
              IconButton(
                onPressed: _currentPage > 0
                    ? () {
                        setState(() => _currentPage--);
                        _loadSegments();
                      }
                    : null,
                icon: const Icon(Icons.chevron_left),
              ),
              IconButton(
                onPressed: _currentPage + 1 < _pageData!.totalPages
                    ? () {
                        setState(() => _currentPage++);
                        _loadSegments();
                      }
                    : null,
                icon: const Icon(Icons.chevron_right),
              ),
            ],
          ),
        ],
      ],
    );
  }
}

class _ComplaintHistoryDialog extends StatefulWidget {
  const _ComplaintHistoryDialog({
    required this.customer,
    required this.service,
  });

  final CustomerSegmentItem customer;
  final CustomerSegmentService service;

  @override
  State<_ComplaintHistoryDialog> createState() => _ComplaintHistoryDialogState();
}

class _ComplaintHistoryDialogState extends State<_ComplaintHistoryDialog> {
  late Future<List<CustomerComplaintItem>> _future;

  @override
  void initState() {
    super.initState();
    _future = widget.service.getComplaintHistory(widget.customer.id);
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text('Lịch sử khiếu nại · ${widget.customer.displayName}'),
      content: SizedBox(
        width: 560,
        child: FutureBuilder<List<CustomerComplaintItem>>(
          future: _future,
          builder: (context, snapshot) {
            if (snapshot.connectionState == ConnectionState.waiting) {
              return const SizedBox(
                height: 160,
                child: Center(child: CircularProgressIndicator()),
              );
            }
            if (snapshot.hasError) {
              return NoticeBanner(
                message: 'Không thể tải lịch sử khiếu nại: ${snapshot.error}',
                type: NoticeType.error,
              );
            }
            final complaints = snapshot.data ?? const [];
            if (complaints.isEmpty) {
              return const Padding(
                padding: EdgeInsets.symmetric(vertical: 24),
                child: Text('Khách hàng này chưa có lịch sử khiếu nại nào.'),
              );
            }
            return ListView.separated(
              shrinkWrap: true,
              itemCount: complaints.length,
              separatorBuilder: (_, _) => const Divider(height: 16),
              itemBuilder: (context, index) {
                final c = complaints[index];
                return ListTile(
                  contentPadding: EdgeInsets.zero,
                  title: Text(c.commentText?.isNotEmpty == true
                      ? c.commentText!
                      : '(Không có nội dung)'),
                  subtitle: Text(
                    'Trạng thái: ${_complaintStatus(c.status)} · Mức độ: ${c.urgencyLevel}'
                    '${c.submittedAt != null ? ' · ${formatDateTime(c.submittedAt!)}' : ''}',
                  ),
                  trailing: c.urgentCallback
                      ? const Chip(label: Text('Khẩn cấp'))
                      : null,
                );
              },
            );
          },
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(),
          child: const Text('Đóng'),
        ),
      ],
    );
  }
}

String _complaintStatus(String status) => switch (status) {
      'NEW' => 'Mới',
      'IN_PROGRESS' => 'Đang xử lý',
      'PENDING_APPROVAL' => 'Chờ quản lý duyệt',
      'RESOLVED' => 'Đã giải quyết',
      'CLOSED_WITH_NOTE' => 'Đóng kèm ghi chú',
      _ => status,
    };
