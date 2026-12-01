import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d5_14_audit_logs/audit_log_api.dart';
import 'package:cx_shield/features/d5_14_audit_logs/audit_logs_page.dart';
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

SessionController _readySession({required String role, required MockClient client}) {
  final session = SessionController(
    api: ApiClient(baseUrl: 'http://api.test', accessToken: () => 'jwt', httpClient: client),
    auth: _FakeAuth(),
  );
  session.status = SessionStatus.ready;
  session.me = Me(
    userId: 'u-1',
    email: 'user@example.com',
    onboarded: true,
    memberships: [
      Membership(
        id: 'm-1',
        role: role,
        business: const Business(id: 'b-1', brandName: 'Phở Demo', displayName: 'Phở Demo', industry: 'F&B'),
      ),
    ],
  );
  return session;
}

Map<String, dynamic> _samplePage({bool hasMore = false}) => {
      'items': [
        {
          'id': 'log-1',
          'businessId': 'b-1',
          'actorUserId': 'u-1',
          'actorEmail': 'owner@example.com',
          'actorFullName': 'Chủ Cơ Sở',
          'actorRole': 'OWNER',
          'action': 'CREATE',
          'objectType': 'BRANCH',
          'objectId': 'br-1',
          'beforeData': null,
          'afterData': {'code': 'CN01', 'name': 'Chi nhánh Q1'},
          'branchId': 'br-1',
          'branchName': 'Chi nhánh Q1',
          'reason': null,
          'createdAt': '2026-12-01T09:00:00Z',
        },
      ],
      'page': 0,
      'size': 20,
      'hasMore': hasMore,
    };

void main() {
  group('AuditLogApi', () {
    test('gọi đúng endpoint list và exportExcel', () async {
      final sent = <http.Request>[];
      final api = AuditLogApi(
        ApiClient(
          baseUrl: 'http://api.test',
          accessToken: () => 'jwt',
          httpClient: MockClient((request) async {
            sent.add(request);
            if (request.url.path.endsWith('/export')) {
              return http.Response.bytes([80, 75, 3, 4], 200);
            }
            return http.Response.bytes(utf8.encode(jsonEncode(_samplePage())), 200);
          }),
        ),
      );

      final page = await api.list('b-1', action: 'CREATE', page: 0, size: 20);
      final bytes = await api.exportExcel('b-1', action: 'CREATE');

      expect(page.items, hasLength(1));
      expect(page.items.first.action, 'CREATE');
      expect(bytes, [80, 75, 3, 4]);
      expect(sent[0].url.path, '/api/v1/businesses/b-1/audit-logs');
      expect(sent[1].url.path, '/api/v1/businesses/b-1/audit-logs/export');
    });
  });

  group('AuditLogsPage', () {
    testWidgets('OWNER xem nhật ký, mở chi tiết before/after và xuất Excel', (tester) async {
      final session = _readySession(
        role: 'OWNER',
        client: MockClient((request) async {
          if (request.url.path.endsWith('/audit-logs/export')) {
            return http.Response.bytes([80, 75, 3, 4], 200);
          }
          if (request.url.path.endsWith('/audit-logs')) {
            return http.Response.bytes(utf8.encode(jsonEncode(_samplePage(hasMore: true))), 200);
          }
          return http.Response.bytes(
            utf8.encode(jsonEncode([
              {'id': 'br-1', 'businessId': 'b-1', 'code': 'CN01', 'name': 'Chi nhánh Q1', 'status': 'ACTIVE'},
            ])),
            200,
          );
        }),
      );

      await tester.pumpWidget(MaterialApp(theme: AppTheme.light(), home: Scaffold(body: AuditLogsPage(session: session))));
      await tester.pumpAndSettle();

      expect(find.text('Nhật ký thao tác hệ thống'), findsOneWidget);
      expect(find.text('Xuất Excel'), findsOneWidget);
      expect(find.text('Chủ Cơ Sở (owner@example.com)'), findsOneWidget);
      expect(find.text('Trang 1'), findsOneWidget);

      await tester.tap(find.text('Chủ Cơ Sở (owner@example.com)'));
      await tester.pumpAndSettle();
      expect(find.text('Dữ liệu trước (before):'), findsOneWidget);
      expect(find.text('Dữ liệu sau (after):'), findsOneWidget);
      await tester.tap(find.text('Đóng'));
      await tester.pumpAndSettle();

      await tester.tap(find.text('Xuất Excel'));
      await tester.pumpAndSettle();
      expect(find.textContaining('Đã xuất file Excel nhật ký thao tác'), findsOneWidget);
    });

    testWidgets('Role không phải OWNER/BRANCH_MANAGER bị chặn xem', (tester) async {
      final session = _readySession(
        role: 'CS_STAFF',
        client: MockClient((request) async => http.Response('Forbidden', 403)),
      );

      await tester.pumpWidget(MaterialApp(theme: AppTheme.light(), home: Scaffold(body: AuditLogsPage(session: session))));
      await tester.pumpAndSettle();

      expect(find.textContaining('Chỉ Chủ cơ sở hoặc Quản lý chi nhánh'), findsOneWidget);
      expect(find.text('Xuất Excel'), findsNothing);
    });

    testWidgets('Hiển thị lỗi và nút Thử lại khi API lỗi', (tester) async {
      var fail = true;
      final session = _readySession(
        role: 'BRANCH_MANAGER',
        client: MockClient((request) async {
          if (fail) {
            return http.Response.bytes(
              utf8.encode(jsonEncode({'code': 'SERVER_ERROR', 'message': 'Lỗi tải nhật ký'})),
              500,
            );
          }
          if (request.url.path.endsWith('/audit-logs')) {
            return http.Response.bytes(utf8.encode(jsonEncode(_samplePage())), 200);
          }
          return http.Response.bytes(utf8.encode(jsonEncode([])), 200);
        }),
      );

      await tester.pumpWidget(MaterialApp(theme: AppTheme.light(), home: Scaffold(body: AuditLogsPage(session: session))));
      await tester.pumpAndSettle();

      expect(find.text('Lỗi tải nhật ký'), findsOneWidget);
      expect(find.text('Thử lại'), findsOneWidget);

      fail = false;
      await tester.tap(find.text('Thử lại'));
      await tester.pumpAndSettle();
      expect(find.text('Chủ Cơ Sở (owner@example.com)'), findsOneWidget);
    });
  });
}
