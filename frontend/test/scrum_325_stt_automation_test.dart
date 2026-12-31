import 'dart:async';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d4_04_complaints/complaint_api.dart';
import 'package:cx_shield/features/d4_04_complaints/complaint_detail_page.dart';
import 'package:cx_shield/features/d4_04_complaints/complaint_models.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => events.stream;
}

class _FakeComplaintApi extends ComplaintApi {
  _FakeComplaintApi(this.item) : super(ApiClient(baseUrl: 'http://api.test', accessToken: () => 't'));

  ComplaintItem item;
  int updateCalls = 0;
  String? savedNote;

  @override
  Future<ComplaintItem> get(String branchId, String feedbackId) async => item;

  @override
  Future<List<ComplaintStaff>> listStaff(String businessId) async => const [];

  @override
  Future<ComplaintItem> updateTicket(
    String branchId,
    String feedbackId, {
    required String status,
    required String priority,
    String? assignedToUserId,
    String? resolutionNote,
    String? compensationVoucherId,
  }) async {
    updateCalls++;
    savedNote = resolutionNote;
    item = ComplaintItem(
      id: item.id,
      branchId: item.branchId,
      responseId: item.responseId,
      starRating: item.starRating,
      status: status,
      urgentCallback: item.urgentCallback,
      commentText: item.commentText,
      transcriptText: item.transcriptText,
      sttStatus: item.sttStatus,
      ticket: ComplaintTicket(
        id: 'tk-1',
        status: status,
        priority: priority,
        assignedToUserId: assignedToUserId,
        resolutionNote: resolutionNote,
        compensationVoucherId: compensationVoucherId,
      ),
    );
    return item;
  }
}

/// SCRUM-325: [E20.2] Kiểm thử tự động (qa-auto) D4-05 hiển thị & xử lý khiếu nại có bản chữ STT (Frontend).
/// Story cha: SCRUM-170 | Task code: SCRUM-263.
void main() {
  SessionController createSession(String role) {
    final controller = SessionController(
      api: ApiClient(baseUrl: 'http://api.test', accessToken: () => 'test-jwt'),
      auth: _FakeAuth(),
    );
    controller.me = Me.fromJson({
      'userId': 'u-qa-325',
      'onboarded': true,
      'memberships': [
        {
          'membershipId': 'm-qa-325',
          'role': role,
          'business': {'id': 'biz-1', 'brandName': 'Maison Coffee QA'},
        },
      ],
    });
    controller.branches = const [
      Branch(id: 'br-1', businessId: 'biz-1', code: 'CN01', name: 'Quận 1'),
    ];
    controller.selectedBranch = controller.branches.first;
    controller.status = SessionStatus.ready;
    return controller;
  }

  Future<void> pumpDetail(WidgetTester tester, SessionController session, _FakeComplaintApi api) async {
    tester.view.physicalSize = const Size(1440, 1400);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: ComplaintDetailPage(session: session, feedbackId: 'fb-1', api: api)),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets('TC-04: Smoke OWNER xem bản chữ STT trên D4-05, nhập ghi chú xử lý và lưu tiến độ', (tester) async {
    final api = _FakeComplaintApi(
      ComplaintItem.fromJson({
        'id': 'fb-1',
        'branchId': 'br-1',
        'responseId': 'resp-1',
        'starRating': 2,
        'status': 'NEW',
        'urgentCallback': false,
        'commentText': 'Đợi món hơi lâu',
        'transcriptText': 'Bản chữ STT: Khách đợi món hơn 20 phút',
        'sttStatus': 'COMPLETED',
      }),
    );

    await pumpDetail(tester, createSession('OWNER'), api);

    expect(find.text('Bản chuyển giọng nói thành chữ'), findsOneWidget);
    expect(find.text('Bản chữ STT: Khách đợi món hơn 20 phút'), findsOneWidget);

    final saveBtn = find.text('Lưu xử lý');
    await tester.ensureVisible(saveBtn);
    await tester.tap(saveBtn);
    await tester.pumpAndSettle();

    expect(api.updateCalls, 1);
    expect(find.text('Bản chữ STT: Khách đợi món hơn 20 phút'), findsOneWidget);
  });

  testWidgets('TC-05: Automation khiếu nại không có bản chữ STT ẩn khối Bản chuyển giọng nói thành chữ',
      (tester) async {
    final api = _FakeComplaintApi(
      ComplaintItem.fromJson({
        'id': 'fb-2',
        'branchId': 'br-1',
        'responseId': 'resp-2',
        'starRating': 3,
        'status': 'NEW',
        'urgentCallback': false,
        'commentText': 'Góp ý nhập tay',
        'transcriptText': null,
        'sttStatus': 'NONE',
      }),
    );

    await pumpDetail(tester, createSession('OWNER'), api);
    expect(find.text('Bản chuyển giọng nói thành chữ'), findsNothing);
    expect(find.text('Góp ý nhập tay'), findsOneWidget);
  });

  testWidgets('TC-06: Automation vai trò CASHIER đọc được bản chữ STT nhưng không có nút lưu chỉnh sửa ticket',
      (tester) async {
    final api = _FakeComplaintApi(
      ComplaintItem.fromJson({
        'id': 'fb-3',
        'branchId': 'br-1',
        'responseId': 'resp-3',
        'starRating': 1,
        'status': 'NEW',
        'urgentCallback': true,
        'commentText': 'Cần hỗ trợ gấp',
        'transcriptText': 'Bản chữ STT khẩn cấp',
        'sttStatus': 'COMPLETED',
      }),
    );

    await pumpDetail(tester, createSession('CASHIER'), api);
    expect(find.text('Bản chuyển giọng nói thành chữ'), findsOneWidget);
    expect(find.text('Bản chữ STT khẩn cấp'), findsOneWidget);
    final saveBtn = tester.widget<FilledButton>(
      find.ancestor(of: find.text('Lưu xử lý'), matching: find.byType(FilledButton)),
    );
    expect(saveBtn.onPressed, isNull);
  });
}
