import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d3_03_branches/branch_api.dart';
import 'package:cx_shield/features/d3_03_branches/branch_validators.dart';
import 'package:cx_shield/features/d3_03_branches/branches_page.dart';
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

void main() {
  group('branch_validators', () {
    test('kiểm tra mã chi nhánh', () {
      expect(validateBranchCode(null), isNotNull);
      expect(validateBranchCode('  '), isNotNull);
      expect(validateBranchCode('A'), isNotNull);
      expect(validateBranchCode('CN 01'), isNotNull);
      expect(validateBranchCode('CN01'), isNull);
      expect(validateBranchCode(' cn-q1_02 '), isNull);
      expect(normalizeBranchCode(' cn-q1 '), 'CN-Q1');
    });

    test('kiểm tra tên, địa chỉ, hotline và trạng thái', () {
      expect(validateRequiredBranchName(' '), isNotNull);
      expect(validateRequiredBranchName('a' * 121), isNotNull);
      expect(validateRequiredBranchName('Chi nhánh Quận 1'), isNull);

      expect(validateBranchAddress('a' * 301), isNotNull);
      expect(validateBranchAddress('123 Đồng Khởi'), isNull);

      expect(validateBranchHotline(''), isNull);
      expect(validateBranchHotline('0901234567'), isNull);
      expect(validateBranchHotline('028.3822.1122'), isNull);
      expect(validateBranchHotline('12345'), isNotNull);

      expect(branchStatusLabel('ACTIVE'), 'Đang hoạt động');
      expect(branchStatusLabel('INACTIVE'), 'Tạm ngưng');
      expect(branchStatusLabel('CLOSED'), 'Đã đóng');
    });

    test('gợi ý mã chi nhánh tiếp theo không trùng', () {
      const existing = [
        Branch(id: '1', businessId: 'b', code: 'CN01', name: 'CN1'),
        Branch(id: '2', businessId: 'b', code: 'CN02', name: 'CN2'),
      ];
      expect(suggestNextBranchCode(existing), 'CN03');
      expect(suggestNextBranchCode(const [Branch(id: '1', businessId: 'b', code: 'CN02', name: 'CN2')]), 'CN03');
    });
  });

  group('BranchApi', () {
    test('gọi đúng endpoint GET, POST, PUT và chuẩn hóa dữ liệu', () async {
      final sent = <http.Request>[];
      final api = BranchApi(
        ApiClient(
          baseUrl: 'http://api.test',
          accessToken: () => 'token',
          httpClient: MockClient((request) async {
            sent.add(request);
            if (request.method == 'GET') {
              return http.Response.bytes(
                utf8.encode(jsonEncode([
                  {'id': 'c1', 'businessId': 'b1', 'code': 'CN01', 'name': 'Quận 1', 'status': 'ACTIVE'},
                ])),
                200,
              );
            }
            return http.Response.bytes(
              utf8.encode(jsonEncode({
                'id': 'c2',
                'businessId': 'b1',
                'code': 'CN02',
                'name': 'Quận 3',
                'address': '10 Võ Văn Tần',
                'hotline': '0901234567',
                'status': 'ACTIVE',
              })),
              request.method == 'POST' ? 201 : 200,
            );
          }),
        ),
      );

      final list = await api.list('b1');
      expect(list.single.code, 'CN01');
      expect(sent.last.method, 'GET');
      expect(sent.last.url.path, '/api/v1/businesses/b1/branches');

      final created = await api.create(
        'b1',
        code: ' cn02 ',
        name: ' Quận 3 ',
        address: ' 10 Võ Văn Tần ',
        hotline: '090.123.4567',
      );
      expect(created.id, 'c2');
      expect(sent.last.method, 'POST');
      expect(sent.last.url.path, '/api/v1/businesses/b1/branches');
      expect(jsonDecode(sent.last.body), {
        'code': 'CN02',
        'name': 'Quận 3',
        'address': '10 Võ Văn Tần',
        'hotline': '0901234567',
        'status': 'ACTIVE',
      });

      await api.update(
        'b1',
        'c2',
        code: 'cn02',
        name: 'Quận 3 mới',
        address: '  ',
        hotline: '',
        status: 'INACTIVE',
      );
      expect(sent.last.method, 'PUT');
      expect(sent.last.url.path, '/api/v1/businesses/b1/branches/c2');
      expect(jsonDecode(sent.last.body), {
        'code': 'CN02',
        'name': 'Quận 3 mới',
        'address': null,
        'hotline': null,
        'status': 'INACTIVE',
      });
    });
  });

  group('D3-03 BranchesPage', () {
    late List<http.Request> requests;

    SessionController makeSession({
      required Future<http.Response> Function(http.Request) handler,
      String role = 'OWNER',
      List<Branch> initialBranches = const [Branch(id: 'c1', businessId: 'biz', code: 'CN01', name: 'Quận 1')],
    }) {
      final client = MockClient((request) async {
        requests.add(request);
        return handler(request);
      });
      final controller = SessionController(
        api: ApiClient(baseUrl: 'http://api', accessToken: () => 'token', httpClient: client),
        auth: _FakeAuth(),
      );
      controller.me = Me.fromJson({
        'userId': 'u1',
        'onboarded': true,
        'memberships': [
          {
            'membershipId': 'm1',
            'role': role,
            'business': {'id': 'biz', 'brandName': 'Maison Coffee'},
          },
        ],
      });
      controller.branches = initialBranches;
      controller.selectedBranch = initialBranches.firstOrNull;
      controller.status = SessionStatus.ready;
      return controller;
    }

    Future<void> pumpBranchesPage(WidgetTester tester, SessionController session, {Size size = const Size(1400, 1200)}) async {
      tester.view.physicalSize = size;
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: Scaffold(body: BranchesPage(session: session)),
        ),
      );
    }

    setUp(() {
      requests = [];
    });

    testWidgets('hiển thị trạng thái loading rồi danh sách nhiều chi nhánh', (tester) async {
      final completer = Completer<http.Response>();
      final session = makeSession(handler: (_) => completer.future);

      await pumpBranchesPage(tester, session);
      expect(find.byType(CircularProgressIndicator), findsOneWidget);

      completer.complete(
        http.Response.bytes(
          utf8.encode(jsonEncode([
            {
              'id': 'c1',
              'businessId': 'biz',
              'code': 'CN01',
              'name': 'Chi nhánh Quận 1',
              'address': '123 Đồng Khởi, Q1',
              'hotline': '02838221122',
              'status': 'ACTIVE',
            },
            {
              'id': 'c2',
              'businessId': 'biz',
              'code': 'CN02',
              'name': 'Chi nhánh Quận 3',
              'address': '10 Võ Văn Tần, Q3',
              'hotline': '0901234567',
              'status': 'INACTIVE',
            },
          ])),
          200,
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Quản lý chi nhánh'), findsOneWidget);
      expect(find.text('Tổng số chi nhánh: 2'), findsOneWidget);
      expect(find.text('Đang hoạt động: 1'), findsOneWidget);
      expect(find.text('CN01'), findsOneWidget);
      expect(find.text('Chi nhánh Quận 1'), findsOneWidget);
      expect(find.text('CN02'), findsOneWidget);
      expect(find.text('Chi nhánh Quận 3'), findsOneWidget);
      expect(find.text('Tạm ngưng'), findsOneWidget);
      expect(find.text('Đang chọn'), findsOneWidget);
      expect(session.branches, hasLength(2));

      await tester.tap(find.text('Chọn làm việc'));
      await tester.pumpAndSettle();
      expect(session.selectedBranch?.id, 'c2');
      expect(tester.takeException(), isNull);
    });

    testWidgets('hiển thị trạng thái rỗng khi chưa có chi nhánh', (tester) async {
      final session = makeSession(
        initialBranches: const [],
        handler: (_) async => http.Response.bytes(utf8.encode('[]'), 200),
      );

      await pumpBranchesPage(tester, session);
      await tester.pumpAndSettle();

      expect(find.text('Chưa có chi nhánh nào'), findsOneWidget);
      expect(find.text('Thêm chi nhánh'), findsNWidgets(2));
      expect(tester.takeException(), isNull);
    });

    testWidgets('hiển thị lỗi và tải lại thành công khi nhấn thử lại', (tester) async {
      var attempt = 0;
      final session = makeSession(handler: (_) async {
        attempt++;
        if (attempt == 1) {
          return http.Response.bytes(
            utf8.encode(jsonEncode({'code': 'UPSTREAM_ERROR', 'message': 'Không kết nối được máy chủ.'})),
            502,
          );
        }
        return http.Response.bytes(
          utf8.encode(jsonEncode([
            {'id': 'c1', 'businessId': 'biz', 'code': 'CN01', 'name': 'Quận 1', 'status': 'ACTIVE'},
          ])),
          200,
        );
      });

      await pumpBranchesPage(tester, session);
      await tester.pumpAndSettle();

      expect(find.text('Không kết nối được máy chủ.'), findsOneWidget);
      await tester.tap(find.text('Tải lại chi nhánh'));
      await tester.pumpAndSettle();

      expect(find.text('Quận 1'), findsOneWidget);
      expect(attempt, 2);
    });

    testWidgets('OWNER thêm mới chi nhánh có validation và đồng bộ session', (tester) async {
      final session = makeSession(handler: (request) async {
        if (request.method == 'GET') {
          return http.Response.bytes(
            utf8.encode(jsonEncode([
              {'id': 'c1', 'businessId': 'biz', 'code': 'CN01', 'name': 'Quận 1', 'status': 'ACTIVE'},
            ])),
            200,
          );
        }
        if (request.method == 'POST') {
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          return http.Response.bytes(
            utf8.encode(jsonEncode({
              'id': 'c2',
              'businessId': 'biz',
              'code': body['code'],
              'name': body['name'],
              'address': body['address'],
              'hotline': body['hotline'],
              'status': body['status'],
            })),
            201,
          );
        }
        return http.Response('', 404);
      });

      await pumpBranchesPage(tester, session);
      await tester.pumpAndSettle();

      await tester.tap(find.text('Thêm chi nhánh'));
      await tester.pumpAndSettle();

      // Kiểm tra validation khi để trống tên chi nhánh
      await tester.tap(find.text('Tạo chi nhánh'));
      await tester.pumpAndSettle();
      expect(find.text('Vui lòng nhập tên chi nhánh.'), findsOneWidget);

      // Nhập dữ liệu hợp lệ (mã gợi ý đã điền sẵn CN02)
      final fields = find.byType(TextFormField);
      await tester.enterText(fields.at(1), 'Chi nhánh Quận 3');
      await tester.enterText(fields.at(2), '10 Võ Văn Tần, Q3');
      await tester.enterText(fields.at(3), '090.123.4567');
      await tester.tap(find.text('Tạo chi nhánh'));
      await tester.pumpAndSettle();

      final postReq = requests.singleWhere((r) => r.method == 'POST');
      expect(postReq.url.path, '/api/v1/businesses/biz/branches');
      expect(jsonDecode(postReq.body), {
        'code': 'CN02',
        'name': 'Chi nhánh Quận 3',
        'address': '10 Võ Văn Tần, Q3',
        'hotline': '0901234567',
        'status': 'ACTIVE',
      });
      expect(find.text('Chi nhánh Quận 3'), findsOneWidget);
      expect(find.text('Tổng số chi nhánh: 2'), findsOneWidget);
      expect(session.branches, hasLength(2));
      expect(find.textContaining('Đã thêm chi nhánh'), findsOneWidget);
    });

    testWidgets('hiển thị lỗi khi tạo trùng mã chi nhánh', (tester) async {
      final session = makeSession(handler: (request) async {
        if (request.method == 'GET') {
          return http.Response.bytes(
            utf8.encode(jsonEncode([
              {'id': 'c1', 'businessId': 'biz', 'code': 'CN01', 'name': 'Quận 1', 'status': 'ACTIVE'},
            ])),
            200,
          );
        }
        return http.Response.bytes(
          utf8.encode(jsonEncode({
            'code': 'DUPLICATE_BRANCH_CODE',
            'message': 'Mã chi nhánh "CN01" đã tồn tại trong cơ sở.',
          })),
          409,
        );
      });

      await pumpBranchesPage(tester, session);
      await tester.pumpAndSettle();

      await tester.tap(find.text('Thêm chi nhánh'));
      await tester.pumpAndSettle();

      final fields = find.byType(TextFormField);
      await tester.enterText(fields.at(0), 'CN01');
      await tester.enterText(fields.at(1), 'Chi nhánh trùng');
      await tester.tap(find.text('Tạo chi nhánh'));
      await tester.pumpAndSettle();

      expect(find.text('Mã chi nhánh "CN01" đã tồn tại trong cơ sở.'), findsWidgets);
      expect(find.text('Tạo chi nhánh'), findsOneWidget);
    });

    testWidgets('chỉnh sửa thông tin và trạng thái chi nhánh', (tester) async {
      final session = makeSession(handler: (request) async {
        if (request.method == 'GET') {
          return http.Response.bytes(
            utf8.encode(jsonEncode([
              {
                'id': 'c1',
                'businessId': 'biz',
                'code': 'CN01',
                'name': 'Quận 1',
                'address': 'Địa chỉ cũ',
                'hotline': '0901234567',
                'status': 'ACTIVE',
              },
            ])),
            200,
          );
        }
        if (request.method == 'PUT') {
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          return http.Response.bytes(
            utf8.encode(jsonEncode({
              'id': 'c1',
              'businessId': 'biz',
              'code': body['code'],
              'name': body['name'],
              'address': body['address'],
              'hotline': body['hotline'],
              'status': body['status'],
            })),
            200,
          );
        }
        return http.Response('', 404);
      });

      await pumpBranchesPage(tester, session);
      await tester.pumpAndSettle();

      await tester.tap(find.text('Chỉnh sửa'));
      await tester.pumpAndSettle();

      final fields = find.byType(TextFormField);
      await tester.enterText(fields.at(1), 'Quận 1 - Đồng Khởi');
      await tester.enterText(fields.at(2), '123 Đồng Khởi');
      await tester.tap(find.byType(DropdownButtonFormField<String>));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Tạm ngưng').last);
      await tester.pumpAndSettle();

      await tester.tap(find.text('Lưu thay đổi'));
      await tester.pumpAndSettle();

      final putReq = requests.singleWhere((r) => r.method == 'PUT');
      expect(putReq.url.path, '/api/v1/businesses/biz/branches/c1');
      expect(jsonDecode(putReq.body)['status'], 'INACTIVE');
      expect(find.text('Quận 1 - Đồng Khởi'), findsOneWidget);
      expect(find.text('123 Đồng Khởi'), findsOneWidget);
      expect(find.text('Tạm ngưng'), findsOneWidget);
      expect(session.selectedBranch?.name, 'Quận 1 - Đồng Khởi');
    });

    testWidgets('BRANCH_MANAGER được sửa nhưng không được thêm mới; CS_STAFF chỉ xem', (tester) async {
      Future<http.Response> okList(http.Request _) async => http.Response.bytes(
            utf8.encode(jsonEncode([
              {'id': 'c1', 'businessId': 'biz', 'code': 'CN01', 'name': 'Quận 1', 'status': 'ACTIVE'},
            ])),
            200,
          );

      final managerSession = makeSession(role: 'BRANCH_MANAGER', handler: okList);
      await pumpBranchesPage(tester, managerSession);
      await tester.pumpAndSettle();
      expect(find.text('Thêm chi nhánh'), findsNothing);
      expect(find.text('Chỉnh sửa'), findsOneWidget);
      expect(find.textContaining('Chỉ Chủ cơ sở được thêm chi nhánh mới'), findsOneWidget);

      final staffSession = makeSession(role: 'CS_STAFF', handler: okList);
      await pumpBranchesPage(tester, staffSession);
      await tester.pumpAndSettle();
      expect(find.text('Thêm chi nhánh'), findsNothing);
      expect(find.text('Chỉnh sửa'), findsNothing);
      expect(find.textContaining('Bạn chỉ có quyền xem'), findsOneWidget);
    });

    testWidgets('hộp thoại thêm chi nhánh hiển thị ổn định trên điện thoại và xử lý lỗi bất ngờ', (tester) async {
      final session = makeSession(handler: (request) async {
        if (request.method == 'GET') {
          return http.Response.bytes(
            utf8.encode(jsonEncode([
              {'id': 'c1', 'businessId': 'biz', 'code': 'CN01', 'name': 'Quận 1', 'status': 'ACTIVE'},
            ])),
            200,
          );
        }
        return http.Response('<html>Bad Gateway</html>', 502);
      });

      await pumpBranchesPage(tester, session, size: const Size(390, 844));
      await tester.pumpAndSettle();

      await tester.tap(find.text('Thêm chi nhánh'));
      await tester.pumpAndSettle();
      expect(find.text('Thêm chi nhánh mới'), findsOneWidget);
      expect(tester.takeException(), isNull);

      await tester.enterText(find.byType(TextFormField).at(1), 'Chi nhánh Q7');
      await tester.tap(find.text('Tạo chi nhánh'));
      await tester.pumpAndSettle();

      expect(find.text('Không lưu được thông tin chi nhánh, vui lòng thử lại.'), findsOneWidget);
      expect(find.text('Tạo chi nhánh'), findsOneWidget);
    });
  });
}
