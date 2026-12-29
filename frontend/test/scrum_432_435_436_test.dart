import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d4_04_complaints/complaint_detail_page.dart';
import 'package:cx_shield/screens/complaint_tracking_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart' as http_testing;
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => events.stream;
}

SessionController _session(http_testing.MockClient client, {String role = 'OWNER'}) {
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
        business: const Business(id: 'b-1', brandName: 'Demo Business', displayName: 'Demo Business'),
      ),
    ],
  );
  session.selectedBranch = const Branch(id: 'br-1', businessId: 'b-1', code: 'CN01', name: 'Branch Q1');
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

Map<String, dynamic> _itemJson({
  required String status,
  String? assignedToUserId,
  String? compensationVoucherId,
}) => {
      'id': 'fb-1',
      'branchId': 'br-1',
      'responseId': 'resp-1',
      'starRating': 2,
      'urgentCallback': false,
      'status': status,
      'submittedAt': '2026-12-10T03:30:00Z',
      'commentText': 'Slow service',
      'overdue': false,
      'slaDueAt': null,
      'slaHours': 0,
      'ticket': {
        'id': 'tk-1',
        'status': status,
        'priority': 'NORMAL',
        'assignedToUserId': assignedToUserId,
        'compensationVoucherId': compensationVoucherId,
      },
    };

void main() {
  group('SCRUM-432 ComplaintTrackingScreen (complaint tracking screen)', () {
    testWidgets('empty token shows error message and retry button', (tester) async {
      _bigViewport(tester);

      await tester.pumpWidget(_wrap(ComplaintTrackingScreen(token: '', apiClient: null)));
      await tester.pumpAndSettle();

      expect(find.text('Liên kết theo dõi không hợp lệ.'), findsOneWidget);
      expect(find.text('Thử lại'), findsOneWidget);
      expect(find.byType(CircularProgressIndicator), findsNothing);
      expect(tester.takeException(), isNull);
    });

    testWidgets('valid token shows business name, status, steps', (tester) async {
      _bigViewport(tester);
      final client = http_testing.MockClient((request) async {
        return _json({
          'business_name': 'Demo Business',
          'status_label': 'Processing',
          'summary': 'Complaint is being processed by the team.',
          'steps': [
            {'label': 'Received complaint', 'complete': true},
            {'label': 'Assigned staff', 'complete': true},
            {'label': 'Processing complaint', 'complete': false},
            {'label': 'Completed', 'complete': false},
          ],
          'messages': [],
        });
      });
      final apiClient = ApiClient(httpClient: client, accessToken: () async => null);

      await tester.pumpWidget(_wrap(ComplaintTrackingScreen(token: 'tok-123', apiClient: apiClient)));
      await tester.pumpAndSettle();

      expect(find.byType(CircularProgressIndicator), findsNothing);
      expect(find.text('Demo Business'), findsOneWidget);
      expect(find.textContaining('Trạng thái hiện tại: Processing'), findsOneWidget);
      expect(find.textContaining('team'), findsOneWidget);
      expect(find.text('Received complaint'), findsOneWidget);
      expect(find.text('Assigned staff'), findsOneWidget);
      expect(find.text('Processing complaint'), findsOneWidget);
      expect(find.text('Completed'), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  });

  group('SCRUM-435/436 ComplaintDetailPage compensation delivery', () {
    final rewardFixtures = <Map<String, dynamic>>[
      {
        'id': 'reward-1',
        'businessId': 'b-1',
        'name': '10% discount',
        'type': 'DISCOUNT_PERCENT',
        'value': 10,
        'pointsCost': 0,
      },
      {
        'id': 'reward-2',
        'businessId': 'b-1',
        'name': 'Free iced tea',
        'type': 'FREE_ITEM',
        'value': 1,
        'pointsCost': 0,
      },
    ];

    http_testing.MockClient detailClient({
      required List<http.Request> log,
      required String ticketStatus,
      String? assignedToUserId,
      String? compensationVoucherId,
      List<Map<String, dynamic>> staff = const [],
      bool staffFails = false,
      List<Map<String, dynamic>> rewards = const [],
      bool rewardsFails = false,
      List<Map<String, dynamic>> logs = const [],
    }) {
      return http_testing.MockClient((request) async {
        log.add(request);
        final path = request.url.path;
        if (path.endsWith('/staff')) {
          if (staffFails) return _json({'code': 'ERR', 'message': 'Server error'}, status: 500);
          return _json(staff);
        }
        if (path.endsWith('/rewards')) {
          if (rewardsFails) return _json({'code': 'ERR', 'message': 'Server error'}, status: 500);
          return _json(rewards);
        }
        if (path.endsWith('/logs')) return _json(logs);
        if (request.method == 'PUT' && path.contains('/complaints/')) {
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          return _json(_itemJson(
            status: body['status'] as String,
            assignedToUserId: body['assignedToUserId'] as String?,
            compensationVoucherId: body['compensationVoucherId'] as String?,
          ));
        }
        return _json(_itemJson(
          status: ticketStatus,
          assignedToUserId: assignedToUserId,
          compensationVoucherId: compensationVoucherId,
        ));
      });
    }

    testWidgets('SCRUM-435: OWNER processing sees Submit for approval button', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      final client = detailClient(log: log, ticketStatus: 'IN_PROGRESS');

      await tester.pumpWidget(_wrap(ComplaintDetailPage(session: _session(client), feedbackId: 'fb-1')));
      await tester.pumpAndSettle();

      final submit = find.byKey(const Key('complaint-submit-approval-button'));
      expect(submit, findsOneWidget);
      expect(find.text('Pending manager approval'), findsNothing);
      await tester.ensureVisible(submit);
      await tester.tap(submit);
      await tester.pumpAndSettle();

      final put = log.where((r) => r.method == 'PUT').single;
      expect((jsonDecode(put.body) as Map<String, dynamic>)['status'], 'PENDING_APPROVAL');
      expect(tester.takeException(), isNull);
    });

    testWidgets('SCRUM-436: manager approves from Pending to Resolved', (tester) async {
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

    testWidgets('SCRUM-436: select compensation voucher from rewards dropdown saves correct id', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      final client = detailClient(log: log, ticketStatus: 'IN_PROGRESS', rewards: rewardFixtures);

      await tester.pumpWidget(_wrap(ComplaintDetailPage(session: _session(client), feedbackId: 'fb-1')));
      await tester.pumpAndSettle();

      expect(find.textContaining('Voucher ID phải là UUID'), findsNothing);
      expect(find.text('Mã voucher đền bù (nếu có)'), findsNothing);
      expect(find.text('Không đền bù'), findsOneWidget);

      await tester.ensureVisible(find.text('Không đền bù'));
      await tester.tap(find.text('Không đền bù'));
      await tester.pumpAndSettle();
      expect(find.textContaining('10% discount'), findsWidgets);
      expect(find.textContaining('Free iced tea'), findsWidgets);

      await tester.tap(find.textContaining('10% discount').last);
      await tester.pumpAndSettle();

      final save = find.widgetWithText(FilledButton, 'Lưu xử lý');
      await tester.ensureVisible(save);
      await tester.tap(save);
      await tester.pumpAndSettle();

      final put = log.where((r) => r.method == 'PUT').single;
      expect((jsonDecode(put.body) as Map<String, dynamic>)['compensationVoucherId'], 'reward-1');
      expect(tester.takeException(), isNull);
    });

    testWidgets('SCRUM-436: old voucher not in list still displayed and kept when saving', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      final client = detailClient(
        log: log,
        ticketStatus: 'IN_PROGRESS',
        compensationVoucherId: 'reward-old-9',
        rewards: rewardFixtures,
      );

      await tester.pumpWidget(_wrap(ComplaintDetailPage(session: _session(client), feedbackId: 'fb-1')));
      await tester.pumpAndSettle();

      expect(find.textContaining('Voucher đã lưu trước đây (reward-old-9)'), findsOneWidget);

      final save = find.widgetWithText(FilledButton, 'Lưu xử lý');
      await tester.ensureVisible(save);
      await tester.tap(save);
      await tester.pumpAndSettle();

      final put = log.where((r) => r.method == 'PUT').single;
      expect((jsonDecode(put.body) as Map<String, dynamic>)['compensationVoucherId'], 'reward-old-9');
      expect(tester.takeException(), isNull);
    });

    testWidgets('SCRUM-436: rewards load fails shows error + reload button, can still pick No compensation', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      final client = detailClient(log: log, ticketStatus: 'IN_PROGRESS', rewardsFails: true);

      await tester.pumpWidget(_wrap(ComplaintDetailPage(session: _session(client), feedbackId: 'fb-1')));
      await tester.pumpAndSettle();

      expect(find.text('Không đền bù'), findsOneWidget);
      expect(find.textContaining('Không tải được danh sách voucher đền bù.'), findsWidgets);
      expect(find.byKey(const Key('complaint-compensation-reload-button')), findsOneWidget);
      expect(find.textContaining('Slow service'), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  });
}
