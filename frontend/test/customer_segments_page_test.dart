import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_colors.dart';
import 'package:cx_shield/features/d4_09_customer_segments/customer_segment_models.dart';
import 'package:cx_shield/features/d4_09_customer_segments/customer_segment_service.dart';
import 'package:cx_shield/features/d4_09_customer_segments/customer_segments_page.dart';

class _FakeSession extends ChangeNotifier implements SessionController {
  @override
  dynamic noSuchMethod(Invocation invocation) => null;
}

class _FakeCustomerSegmentService extends CustomerSegmentService {
  _FakeCustomerSegmentService({
    required this.onList,
    required this.onComplaints,
  }) : super(ApiClient(baseUrl: 'http://localhost'));

  final Future<CustomerSegmentPage> Function(CustomerSegmentType? segment) onList;
  final Future<List<CustomerComplaintItem>> Function(String segmentId) onComplaints;

  @override
  Future<CustomerSegmentPage> listSegments({
    String? branchId,
    CustomerSegmentType? segment,
    String? search,
    int page = 0,
    int size = 20,
  }) {
    return onList(segment);
  }

  @override
  Future<List<CustomerComplaintItem>> getComplaintHistory(String segmentId) {
    return onComplaints(segmentId);
  }
}

void main() {
  testWidgets('hiển thị danh sách Promoters và mở lịch sử khiếu nại', (tester) async {
    final session = _FakeSession();
    final fakeService = _FakeCustomerSegmentService(
      onList: (segment) async {
        if (segment == CustomerSegmentType.detractors) {
          return const CustomerSegmentPage(
            items: [],
            page: 0,
            size: 20,
            totalElements: 0,
            totalPages: 0,
          );
        }
        return const CustomerSegmentPage(
          items: [
            CustomerSegmentItem(
              id: 'seg-1',
              customerName: 'Nguyễn Văn A',
              customerPhone: '0901234567',
              segment: CustomerSegmentType.promoters,
              lastRating: 5,
              complaintCount: 1,
            ),
          ],
          page: 0,
          size: 20,
          totalElements: 1,
          totalPages: 1,
        );
      },
      onComplaints: (_) async => const [
        CustomerComplaintItem(
          feedbackId: 'fb-1',
          commentText: 'Phục vụ hơi chậm giờ cao điểm',
          status: 'NEW',
          urgencyLevel: 2,
          urgentCallback: true,
        ),
      ],
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(extensions: const [AppColors.light]),
        home: Scaffold(
          body: CustomerSegmentsPage(session: session, service: fakeService),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Nguyễn Văn A'), findsOneWidget);
    expect(find.text('0901234567'), findsOneWidget);

    await tester.ensureVisible(find.text('Lịch sử khiếu nại'));
    await tester.tap(find.text('Lịch sử khiếu nại'));
    await tester.pumpAndSettle();

    expect(find.text('Phục vụ hơi chậm giờ cao điểm'), findsOneWidget);
  });

  testWidgets('hiển thị empty state khi chuyển sang nhóm Detractors không có dữ liệu', (tester) async {
    final session = _FakeSession();
    final fakeService = _FakeCustomerSegmentService(
      onList: (_) async => const CustomerSegmentPage(
        items: [],
        page: 0,
        size: 20,
        totalElements: 0,
        totalPages: 0,
      ),
      onComplaints: (_) async => const [],
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(extensions: const [AppColors.light]),
        home: Scaffold(
          body: CustomerSegmentsPage(session: session, service: fakeService),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text('Detractors (Khách hàng có trải nghiệm xấu)'));
    await tester.pumpAndSettle();

    expect(find.text('Chưa có khách hàng trong nhóm Detractors'), findsOneWidget);
  });

  testWidgets('hiển thị error banner khi tải dữ liệu thất bại', (tester) async {
    final session = _FakeSession();
    final fakeService = _FakeCustomerSegmentService(
      onList: (_) async => throw ApiException(statusCode: 500, code: 'SERVER_ERROR', message: 'Lỗi máy chủ'),
      onComplaints: (_) async => const [],
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: ThemeData(extensions: const [AppColors.light]),
        home: Scaffold(
          body: CustomerSegmentsPage(session: session, service: fakeService),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Lỗi máy chủ'), findsOneWidget);
  });
}
