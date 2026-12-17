import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d3_04_staff/staff_api.dart';
import 'package:cx_shield/features/d3_04_staff/staff_page.dart';
import 'package:cx_shield/features/d3_04_staff/staff_validators.dart';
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

List<Map<String, dynamic>> _sampleRoles() => [
      {
        'id': 'r-1',
        'name': 'OWNER',
        'permissions': ['*'],
      },
      {
        'id': 'r-2',
        'name': 'BRANCH_MANAGER',
        'permissions': ['branch.view', 'branch.edit', 'staff.manage', 'review.manage'],
      },
      {
        'id': 'r-3',
        'name': 'SHIFT_MANAGER',
        'permissions': ['shift.view', 'feedback.view', 'alert.receive'],
      },
      {
        'id': 'r-4',
        'name': 'CS_STAFF',
        'permissions': ['feedback.manage', 'complaint.manage'],
      },
      {
        'id': 'r-5',
        'name': 'CASHIER',
        'permissions': ['voucher.redeem', 'pos.view'],
      },
      {
        'id': 'r-6',
        'name': 'SERVER',
        'permissions': ['qr.view'],
      },
    ];

List<Map<String, dynamic>> _sampleBranches() => [
      {'id': 'br-1', 'businessId': 'b-1', 'code': 'CN01', 'name': 'Chi nhánh Q1', 'status': 'ACTIVE'},
      {'id': 'br-2', 'businessId': 'b-1', 'code': 'CN02', 'name': 'Chi nhánh Q3', 'status': 'ACTIVE'},
    ];

List<Map<String, dynamic>> _sampleStaff() => [
      {
        'membershipId': 'm-1',
        'userId': 'u-1',
        'email': 'owner@example.com',
        'fullName': 'Chủ Cơ Sở',
        'staffCode': null,
        'role': 'OWNER',
        'status': 'ACTIVE',
        'branchIds': <String>[],
        'branchNames': <String>[],
      },
      {
        'membershipId': 'm-2',
        'userId': 'u-2',
        'email': 'manager@example.com',
        'fullName': 'Nguyễn Quản Lý',
        'staffCode': 'NV02',
        'role': 'BRANCH_MANAGER',
        'status': 'ACTIVE',
        'branchIds': ['br-1'],
        'branchNames': ['Chi nhánh Q1'],
      },
    ];

void main() {
  group('staff_validators', () {
    test('kiểm tra email, mã nhân sự và chi nhánh', () {
      expect(validateStaffEmail(null), isNotNull);
      expect(validateStaffEmail('not-email'), isNotNull);
      expect(validateStaffEmail('staff@example.com'), isNull);

      expect(validateStaffCode('a' * 51), isNotNull);
      expect(validateStaffCode('NV01'), isNull);

      expect(validateBranchSelection(role: 'OWNER', status: 'ACTIVE', branchIds: const []), isNull);
      expect(validateBranchSelection(role: 'BRANCH_MANAGER', status: 'INACTIVE', branchIds: const []), isNull);
      expect(validateBranchSelection(role: 'BRANCH_MANAGER', status: 'ACTIVE', branchIds: const []), isNotNull);
      expect(validateBranchSelection(role: 'BRANCH_MANAGER', status: 'ACTIVE', branchIds: const ['br-1']), isNull);
    });
  });

  group('StaffApi', () {
    test('gọi đúng endpoint GET/POST/PUT và chuẩn hóa email', () async {
      final sent = <http.Request>[];
      final api = StaffApi(
        ApiClient(
          baseUrl: 'http://api.test',
          accessToken: () => 'jwt',
          httpClient: MockClient((request) async {
            sent.add(request);
            if (request.url.path.endsWith('/roles')) {
              return http.Response.bytes(utf8.encode(jsonEncode(_sampleRoles())), 200);
            }
            if (request.url.path.endsWith('/staff') && request.method == 'GET') {
              return http.Response.bytes(utf8.encode(jsonEncode(_sampleStaff())), 200);
            }
            if (request.method == 'POST') {
              return http.Response.bytes(
                utf8.encode(jsonEncode({
                  'membershipId': 'm-3',
                  'userId': 'u-3',
                  'email': 'new@example.com',
                  'fullName': 'Nhân Viên Mới',
                  'staffCode': 'NV03',
                  'role': 'CS_STAFF',
                  'status': 'ACTIVE',
                  'branchIds': ['br-1', 'br-2'],
                  'branchNames': ['Chi nhánh Q1', 'Chi nhánh Q3'],
                })),
                201,
              );
            }
            return http.Response.bytes(
              utf8.encode(jsonEncode({
                'membershipId': 'm-2',
                'userId': 'u-2',
                'email': 'manager@example.com',
                'fullName': 'Nguyễn Quản Lý',
                'staffCode': 'NV02',
                'role': 'BRANCH_MANAGER',
                'status': 'INACTIVE',
                'branchIds': ['br-1'],
                'branchNames': ['Chi nhánh Q1'],
              })),
              200,
            );
          }),
        ),
      );

      final roles = await api.listRoles('b-1');
      final staff = await api.listStaff('b-1');
      final created = await api.addStaff(
        'b-1',
        email: ' New@Example.COM ',
        role: 'CS_STAFF',
        branchIds: const ['br-1', 'br-2'],
        staffCode: ' NV03 ',
      );
      final updated = await api.updateStaff(
        'b-1',
        'm-2',
        role: 'BRANCH_MANAGER',
        status: 'INACTIVE',
        branchIds: const ['br-1'],
      );

      expect(roles, hasLength(6));
      expect(staff, hasLength(2));
      expect(created.email, 'new@example.com');
      expect(updated.status, 'INACTIVE');
      expect(jsonDecode(sent[2].body)['email'], 'new@example.com');
      expect(sent[3].method, 'PUT');
      expect(sent[3].url.path, '/api/v1/businesses/b-1/staff/m-2');
    });
  });

  group('StaffPage', () {
    testWidgets('OWNER xem danh sách, ma trận quyền và có nút thêm/sửa nhân sự', (tester) async {
      final session = _readySession(
        role: 'OWNER',
        client: MockClient((request) async {
          if (request.url.path.endsWith('/staff')) {
            return http.Response.bytes(utf8.encode(jsonEncode(_sampleStaff())), 200);
          }
          if (request.url.path.endsWith('/roles')) {
            return http.Response.bytes(utf8.encode(jsonEncode(_sampleRoles())), 200);
          }
          if (request.url.path.endsWith('/branches')) {
            return http.Response.bytes(utf8.encode(jsonEncode(_sampleBranches())), 200);
          }
          return http.Response('Not found', 404);
        }),
      );

      await tester.pumpWidget(MaterialApp(theme: AppTheme.light(), home: Scaffold(body: StaffPage(session: session))));
      await tester.pumpAndSettle();

      expect(find.text('Nhân sự & phân quyền'), findsOneWidget);
      expect(find.text('Thêm nhân sự'), findsOneWidget);
      expect(find.text('Chỉnh sửa'), findsNWidgets(2));
      expect(find.text('Nguyễn Quản Lý'), findsOneWidget);
      expect(find.text('Ma trận vai trò & quyền hạn (Chỉ xem)'), findsOneWidget);
      expect(find.text('Toàn quyền hệ thống'), findsOneWidget);

      await tester.enterText(find.byType(TextField).first, 'Quản Lý');
      await tester.pump();
      expect(find.text('Nguyễn Quản Lý'), findsOneWidget);
      expect(find.text('Chủ Cơ Sở'), findsNothing);
    });

    testWidgets('Role không phải OWNER chỉ được xem, không có nút thao tác quản lý', (tester) async {
      final session = _readySession(
        role: 'BRANCH_MANAGER',
        client: MockClient((request) async {
          if (request.url.path.endsWith('/staff')) {
            return http.Response.bytes(utf8.encode(jsonEncode(_sampleStaff())), 200);
          }
          if (request.url.path.endsWith('/roles')) {
            return http.Response.bytes(utf8.encode(jsonEncode(_sampleRoles())), 200);
          }
          if (request.url.path.endsWith('/branches')) {
            return http.Response.bytes(utf8.encode(jsonEncode(_sampleBranches())), 200);
          }
          return http.Response('Not found', 404);
        }),
      );

      await tester.pumpWidget(MaterialApp(theme: AppTheme.light(), home: Scaffold(body: StaffPage(session: session))));
      await tester.pumpAndSettle();

      expect(find.text('Nguyễn Quản Lý'), findsOneWidget);
      expect(find.text('Thêm nhân sự'), findsNothing);
      expect(find.text('Chỉnh sửa'), findsNothing);
      expect(find.textContaining('chế độ chỉ xem'), findsOneWidget);
    });

    testWidgets('Hiển thị lỗi và nút Thử lại khi API lỗi', (tester) async {
      var fail = true;
      final session = _readySession(
        role: 'OWNER',
        client: MockClient((request) async {
          if (fail) {
            return http.Response.bytes(
              utf8.encode(jsonEncode({'code': 'SERVER_ERROR', 'message': 'Lỗi tải nhân sự'})),
              500,
            );
          }
          if (request.url.path.endsWith('/staff')) {
            return http.Response.bytes(utf8.encode(jsonEncode(_sampleStaff())), 200);
          }
          if (request.url.path.endsWith('/roles')) {
            return http.Response.bytes(utf8.encode(jsonEncode(_sampleRoles())), 200);
          }
          return http.Response.bytes(utf8.encode(jsonEncode(_sampleBranches())), 200);
        }),
      );

      await tester.pumpWidget(MaterialApp(theme: AppTheme.light(), home: Scaffold(body: StaffPage(session: session))));
      await tester.pumpAndSettle();

      expect(find.text('Lỗi tải nhân sự'), findsOneWidget);
      expect(find.text('Thử lại'), findsOneWidget);

      fail = false;
      await tester.tap(find.text('Thử lại'));
      await tester.pumpAndSettle();
      expect(find.text('Nguyễn Quản Lý'), findsOneWidget);
    });

    testWidgets('SCRUM-624: hiển thị phụ đề toàn cơ sở, lọc chi nhánh và gửi lời mời cho email chưa đăng ký', (
      tester,
    ) async {
      var invited = false;
      final invitations = <Map<String, dynamic>>[];

      final session = _readySession(
        role: 'OWNER',
        client: MockClient((request) async {
          final path = request.url.path;
          if (path.endsWith('/staff') && request.method == 'GET') {
            return http.Response.bytes(utf8.encode(jsonEncode(_sampleStaff())), 200);
          }
          if (path.endsWith('/roles')) {
            return http.Response.bytes(utf8.encode(jsonEncode(_sampleRoles())), 200);
          }
          if (path.endsWith('/branches')) {
            return http.Response.bytes(utf8.encode(jsonEncode(_sampleBranches())), 200);
          }
          if (path.endsWith('/staff-invitations') && request.method == 'GET') {
            return http.Response.bytes(utf8.encode(jsonEncode(invitations)), 200);
          }
          if (path.endsWith('/staff') && request.method == 'POST') {
            return http.Response.bytes(
              utf8.encode(jsonEncode({
                'code': 'USER_NOT_FOUND',
                'message': 'Không tìm thấy tài khoản đã đăng ký với email này.',
              })),
              404,
            );
          }
          if (path.endsWith('/staff/invitations') && request.method == 'POST') {
            invited = true;
            final inv = {
              'id': 'inv-1',
              'businessId': 'b-1',
              'email': 'moimo@example.com',
              'role': 'BRANCH_MANAGER',
              'staffCode': null,
              'status': 'PENDING',
              'branchIds': ['br-1'],
              'branchNames': ['Chi nhánh Q1'],
              'emailSent': false,
            };
            invitations.add(inv);
            return http.Response.bytes(utf8.encode(jsonEncode(inv)), 201);
          }
          return http.Response('Not found', 404);
        }),
      );

      await tester.pumpWidget(MaterialApp(theme: AppTheme.light(), home: Scaffold(body: StaffPage(session: session))));
      await tester.pumpAndSettle();

      expect(find.textContaining('toàn cơ sở Phở Demo'), findsOneWidget);

      await tester.tap(find.text('Thêm nhân sự'));
      await tester.pumpAndSettle();
      await tester.enterText(find.byType(TextFormField).first, 'moimo@example.com');
      await tester.tap(find.text('Chi nhánh Q1').last);
      await tester.pump();
      await tester.tap(find.text('Thêm nhân sự').last);
      await tester.pumpAndSettle();

      expect(invited, isTrue);
      expect(find.textContaining('Lời mời đang chờ đăng ký (1)'), findsOneWidget);
      expect(find.text('moimo@example.com'), findsOneWidget);
    });
  });
}
