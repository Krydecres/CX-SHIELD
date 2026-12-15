import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d4_04_complaints/complaint_detail_page.dart';
import 'package:cx_shield/features/d4_06_crisis_alerts/crisis_alerts_page.dart';
import 'package:cx_shield/features/e35_1_mobile_app/review_inbox_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => events.stream;
}

SessionController _session(MockClient client, {String role = 'OWNER'}) {
  final session = SessionController(
    api: ApiClient(baseUrl: 'http://api.test', accessToken: () => 'jwt', httpClient: client),
    auth: _FakeAuth(),
  );
  session.status = SessionStatus.ready;
  session.me = Me(
    userId: 'u-1',
    email: 'owner@example.com',
    onboarded: true,
    memberships: [
      Membership(
        id: 'm-1',
        role: role,
        business: const Business(id: 'b-1', brandName: 'Phở Demo', displayName: 'Phở Demo'),
      ),
    ],
  );
  session.selectedBranch = const Branch(id: 'br-1', businessId: 'b-1', code: 'CN01', name: 'Chi nhánh Q1');
  return session;
}

http.Response _json(Object body, {int status = 200}) => http.Response.bytes(
      utf8.encode(jsonEncode(body)),
      status,
      headers: {'content-type': 'application/json; charset=utf-8'},
    );

Widget _wrap(Widget child) => MaterialApp(theme: AppTheme.light(), home: Scaffold(body: child));

void _bigViewport(WidgetTester tester) {
  tester.view.physicalSize = const Size(1400, 2400);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(() => tester.view.resetPhysicalSize());
}

Map<String, dynamic> _itemJson({required String status, String? assignedToUserId}) => {
      'id': 'fb-1',
      'branchId': 'br-1',
      'responseId': 'resp-1',
      'starRating': 2,
      'urgentCallback': false,
      'status': status,
      'submittedAt': '2026-12-10T03:30:00Z',
      'commentText': 'Phục vụ chậm',
      'overdue': false,
      'slaDueAt': null,
      'slaHours': 0,
      'ticket': {
        'id': 'tk-1',
        'status': status,
        'priority': 'NORMAL',
        'assignedToUserId': assignedToUserId,
      },
    };

void main() {
  group('SCRUM-606/607/608 trên D4-05', () {
    MockClient detailClient({
      required List<http.Request> log,
      required String ticketStatus,
      String? assignedToUserId,
      List<Map<String, dynamic>> staff = const [],
      bool staffFails = false,
      List<Map<String, dynamic>> logs = const [],
    }) {
      return MockClient((request) async {
        log.add(request);
        final path = request.url.path;
        if (path.endsWith('/staff')) {
          if (staffFails) return _json({'code': 'ERR', 'message': 'Lỗi máy chủ'}, status: 500);
          return _json(staff);
        }
        if (path.endsWith('/logs')) return _json(logs);
        if (request.method == 'PUT' && path.contains('/complaints/')) {
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          return _json(_itemJson(
            status: body['status'] as String,
            assignedToUserId: body['assignedToUserId'] as String?,
          ));
        }
        return _json(_itemJson(status: ticketStatus, assignedToUserId: assignedToUserId));
      });
    }

    testWidgets('SCRUM-606: OWNER đang xử lý thấy nút Gửi quản lý duyệt và bấm gửi đúng trạng thái', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      final client = detailClient(log: log, ticketStatus: 'IN_PROGRESS');

      await tester.pumpWidget(_wrap(ComplaintDetailPage(session: _session(client), feedbackId: 'fb-1')));
      await tester.pumpAndSettle();

      final submit = find.byKey(const Key('complaint-submit-approval-button'));
      expect(submit, findsOneWidget);
      expect(find.text('Chờ quản lý duyệt'), findsNothing); // nhãn chỉ hiện trong menu thả xuống
      await tester.ensureVisible(submit);
      await tester.tap(submit);
      await tester.pumpAndSettle();

      final put = log.where((r) => r.method == 'PUT').single;
      expect((jsonDecode(put.body) as Map<String, dynamic>)['status'], 'PENDING_APPROVAL');
      expect(tester.takeException(), isNull);
    });

    testWidgets('SCRUM-606: quản lý duyệt từ Chờ quản lý duyệt sang Đã giải quyết', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      final client = detailClient(log: log, ticketStatus: 'PENDING_APPROVAL');

      await tester.pumpWidget(_wrap(ComplaintDetailPage(session: _session(client), feedbackId: 'fb-1')));
      await tester.pumpAndSettle();

      final approve = find.byKey(const Key('complaint-approve-button'));
      expect(approve, findsOneWidget);
      expect(find.byKey(const Key('complaint-reject-approval-button')), findsOneWidget);
      await tester.ensureVisible(approve);
      await tester.tap(approve);
      await tester.pumpAndSettle();

      final put = log.where((r) => r.method == 'PUT').single;
      expect((jsonDecode(put.body) as Map<String, dynamic>)['status'], 'RESOLVED');
      expect(tester.takeException(), isNull);
    });

    testWidgets('SCRUM-607: giữ tên người phụ trách hiện tại kể cả khi không còn trong danh sách đủ điều kiện', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      // Backend đã giao u-9 nhưng danh sách nhân sự đủ điều kiện trả rỗng.
      final client = detailClient(log: log, ticketStatus: 'IN_PROGRESS', assignedToUserId: 'u-9');

      await tester.pumpWidget(_wrap(ComplaintDetailPage(session: _session(client), feedbackId: 'fb-1')));
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(find.textContaining('Người phụ trách trước đây'), findsOneWidget);
    });

    testWidgets('SCRUM-607: tải nhân sự lỗi thì báo rõ + nút tải lại, nội dung chính vẫn hiện', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      final client = detailClient(log: log, ticketStatus: 'IN_PROGRESS', staffFails: true);

      await tester.pumpWidget(_wrap(ComplaintDetailPage(session: _session(client), feedbackId: 'fb-1')));
      await tester.pumpAndSettle();

      expect(find.textContaining('Không tải được danh sách nhân sự phụ trách.'), findsWidgets);
      expect(find.text('Tải lại danh sách nhân sự'), findsOneWidget);
      expect(find.textContaining('Phục vụ chậm'), findsOneWidget);
      expect(tester.takeException(), isNull);
    });

    testWidgets('SCRUM-608: giờ gửi theo dd/MM/yyyy HH:mm và nhật ký tiếng Anh cũ được Việt hóa', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      final client = detailClient(
        log: log,
        ticketStatus: 'IN_PROGRESS',
        logs: [
          {
            'id': 'log-1',
            'actorUserId': 'u-2',
            'actorName': 'Lan Anh',
            'action': 'Ticket updated: status=RESOLVED, assignment=set, note=updated, compensation=cleared',
            'createdAt': '2026-12-10T04:00:00Z',
          },
          {
            'id': 'log-2',
            'actorUserId': 'u-2',
            'actorName': 'Lan Anh',
            'action':
                'Escalated by 11111111-2222-4333-8444-555555555555: priority NORMAL -> HIGH, status NEW -> IN_PROGRESS',
            'createdAt': '2026-12-10T05:00:00Z',
          },
        ],
      );

      await tester.pumpWidget(_wrap(ComplaintDetailPage(session: _session(client), feedbackId: 'fb-1')));
      await tester.pumpAndSettle();

      final timeText = tester.widget<Text>(find.textContaining('Thời gian:')).data ?? '';
      expect(timeText, startsWith('Thời gian: '));
      expect(timeText.substring('Thời gian: '.length),
          matches(RegExp(r'^\d{2}/\d{2}/\d{4} \d{2}:\d{2}$')));
      expect(find.textContaining('2026-12-10'), findsNothing);

      expect(
        find.text('Cập nhật xử lý: trạng thái Đã giải quyết, phân công đã đặt, '
            'ghi chú đã cập nhật, voucher đền bù đã gỡ.'),
        findsOneWidget,
      );
      expect(
        find.text('Leo thang xử lý: mức ưu tiên Bình thường -> Cao, trạng thái Mới -> Đang xử lý.'),
        findsOneWidget,
      );
      expect(find.textContaining('Ticket updated:'), findsNothing);
      expect(tester.takeException(), isNull);
    });
  });

  group('SCRUM-609 trên D4-06 + mẫu trả lời', () {
    testWidgets('SCRUM-609: lỗi lưu ngưỡng tự mất ngay khi bắt đầu sửa input', (tester) async {
      _bigViewport(tester);
      final client = MockClient((request) async {
        if (request.method == 'PUT') {
          return _json({'code': 'INVALID_THRESHOLD', 'message': 'Ngưỡng không hợp lệ'}, status: 422);
        }
        // Endpoint crisis trả config trần (không bọc success/data như ApiResponse).
        return _json({
          'branchId': 'br-1',
          'oneStarCount': 3,
          'timeWindowMinutes': 30,
          'satisfactionThreshold': 70,
          'enabled': true,
        });
      });

      await tester.pumpWidget(_wrap(CrisisAlertsPage(session: _session(client))));
      await tester.pumpAndSettle();

      final save = find.widgetWithText(FilledButton, 'Lưu ngưỡng');
      await tester.ensureVisible(save);
      await tester.tap(save);
      await tester.pumpAndSettle();
      expect(find.text('Ngưỡng không hợp lệ'), findsOneWidget);

      await tester.enterText(find.widgetWithText(TextFormField, 'Số phản hồi 1 sao liên tiếp'), '4');
      await tester.pump();

      expect(find.text('Ngưỡng không hợp lệ'), findsNothing);
      expect(tester.takeException(), isNull);
    });

    testWidgets('SCRUM-609: xóa mẫu trả lời phải hỏi xác nhận; Hủy thì không gọi API xóa', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      final client = MockClient((request) async {
        log.add(request);
        final path = request.url.path;
        if (path.endsWith('/reviews/templates')) {
          return _json({
            'success': true,
            'data': [
              {'id': 't-1', 'content': 'Cảm ơn bạn đã góp ý!'},
            ],
          });
        }
        return _json({
          'success': true,
          'data': {'available': true, 'total': 0, 'items': []},
        });
      });

      await tester.pumpWidget(_wrap(ReviewInboxPage(session: _session(client))));
      await tester.pumpAndSettle();

      await tester.ensureVisible(find.byKey(const Key('review-templates-button')));
      await tester.tap(find.byKey(const Key('review-templates-button')));
      await tester.pumpAndSettle();
      expect(find.text('Cảm ơn bạn đã góp ý!'), findsOneWidget);

      await tester.tap(find.byTooltip('Xóa mẫu'));
      await tester.pumpAndSettle();

      // Hộp xác nhận hiện, API xóa CHƯA được gọi.
      expect(find.text('Xóa mẫu trả lời?'), findsOneWidget);
      expect(log.any((r) => r.method == 'DELETE'), isFalse);

      await tester.tap(find.text('Hủy'));
      await tester.pumpAndSettle();
      expect(log.any((r) => r.method == 'DELETE'), isFalse);
      expect(find.text('Cảm ơn bạn đã góp ý!'), findsOneWidget);

      await tester.tap(find.byTooltip('Xóa mẫu'));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('review-template-confirm-delete-button')));
      await tester.pumpAndSettle();

      expect(log.any((r) => r.method == 'DELETE' && r.url.path.endsWith('/reviews/templates/t-1')), isTrue);
      expect(find.text('Cảm ơn bạn đã góp ý!'), findsNothing);
      expect(tester.takeException(), isNull);
    });

    testWidgets('SCRUM-605: đồng bộ chưa cấu hình Google hiện thông báo rõ, không có dữ liệu bịa sẵn', (tester) async {
      _bigViewport(tester);
      final client = MockClient((request) async {
        final path = request.url.path;
        if (path.endsWith('/reviews/sync')) {
          return _json({
            'success': true,
            'data': {'branchId': 'br-1', 'mode': 'NOT_CONFIGURED', 'imported': 0, 'skipped': 0, 'total': 0},
          });
        }
        if (path.endsWith('/reviews/templates')) return _json({'success': true, 'data': []});
        return _json({
          'success': true,
          'data': {'available': true, 'total': 0, 'items': []},
        });
      });

      await tester.pumpWidget(_wrap(ReviewInboxPage(session: _session(client))));
      await tester.pumpAndSettle();

      expect(find.textContaining('Chưa có đánh giá nào khớp bộ lọc.'), findsOneWidget);
      final syncButton = find.byKey(const Key('review-sync-button'));
      await tester.ensureVisible(syncButton);
      await tester.tap(syncButton);
      await tester.pumpAndSettle();

      expect(find.textContaining('Chưa cấu hình kết nối Google Business Profile'), findsOneWidget);
      expect(find.textContaining('Lan Anh'), findsNothing);
      expect(tester.takeException(), isNull);
    });
  });
}
