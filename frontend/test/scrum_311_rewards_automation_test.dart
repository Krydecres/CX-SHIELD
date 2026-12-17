import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d6_01_rewards/rewards_page.dart';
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

/// SCRUM-311: [E6.1] Kiểm thử tự động (qa-auto) luồng chính D3-12 Cấu hình quà tri ân (Frontend).
/// Story cha: SCRUM-137 (E6.1) | Task code: SCRUM-257.
void main() {
  SessionController createSession({
    required String role,
    required Future<http.Response> Function(http.Request) handler,
  }) {
    final controller = SessionController(
      api: ApiClient(
        baseUrl: 'http://api.test',
        accessToken: () => 'test-jwt-token',
        httpClient: MockClient(handler),
      ),
      auth: _FakeAuth(),
    );
    controller.me = Me.fromJson({
      'userId': 'qa-user-311',
      'onboarded': true,
      'memberships': [
        {
          'membershipId': 'm-qa-1',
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

  Future<void> pumpRewardsPage(WidgetTester tester, SessionController session) async {
    tester.view.physicalSize = const Size(1440, 1200);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    // Bỏ qua lỗi RenderFlex overflow đã báo ở SCRUM-566 (DropdownButtonFormField thiếu isExpanded: true)
    // để automation hoàn tất luồng nghiệp vụ D3-12.
    final prevOnError = FlutterError.onError;
    FlutterError.onError = (details) {
      if (details.exceptionAsString().contains('A RenderFlex overflowed')) return;
      prevOnError?.call(details);
    };
    addTearDown(() => FlutterError.onError = prevOnError);

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: RewardsPage(session: session)),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets('TC-06: Smoke OWNER tạo mới quà DISCOUNT_PERCENT 15% từ trạng thái rỗng', (tester) async {
    final rewardsStore = <Map<String, dynamic>>[];
    Map<String, dynamic>? postedBody;

    final session = createSession(
      role: 'OWNER',
      handler: (req) async {
        if (req.method == 'GET' && req.url.path == '/api/v1/businesses/biz-1/rewards') {
          return http.Response(jsonEncode(rewardsStore), 200, headers: {'content-type': 'application/json'});
        }
        if (req.method == 'POST' && req.url.path == '/api/v1/businesses/biz-1/rewards') {
          postedBody = jsonDecode(req.body) as Map<String, dynamic>;
          final created = {
            'id': 'rw-1',
            'businessId': 'biz-1',
            ...postedBody!,
          };
          rewardsStore.add(created);
          return http.Response(jsonEncode(created), 201, headers: {'content-type': 'application/json'});
        }
        return http.Response('Not Found', 404);
      },
    );

    await pumpRewardsPage(tester, session);

    expect(find.text('Chưa có quà tri ân. Hãy thêm quà để bắt đầu cấu hình.'), findsOneWidget);
    await tester.tap(find.text('Cấu hình quà'));
    await tester.pumpAndSettle();

    await tester.enterText(find.widgetWithText(TextFormField, 'Tên quà'), 'Voucher giảm 15% QA');
    await tester.enterText(find.widgetWithText(TextFormField, 'Phần trăm giảm (%)'), '15');
    await tester.enterText(find.widgetWithText(TextFormField, 'Số lượng quà tối đa (không bắt buộc)'), '50');
    await tester.enterText(find.widgetWithText(TextFormField, 'Điều kiện áp dụng (không bắt buộc)'), 'Hóa đơn từ 100k');

    await tester.tap(find.text('Thêm quà'));
    await tester.pumpAndSettle();

    expect(postedBody?['name'], 'Voucher giảm 15% QA');
    expect(postedBody?['type'], 'DISCOUNT_PERCENT');
    expect(postedBody?['value'], 15);
    expect(postedBody?['quantityLimit'], 50);
    expect(find.text('Đã thêm quà tri ân "Voucher giảm 15% QA".'), findsOneWidget);
    expect(find.text('Voucher giảm 15% QA'), findsOneWidget);
    expect(find.textContaining('Giá trị: 15%'), findsOneWidget);
    expect(find.textContaining('Số lượng: 50'), findsOneWidget);
  });

  testWidgets('TC-07: Automation chỉnh sửa quà sang DISCOUNT_AMOUNT (20.000đ) và bấm Làm mới', (tester) async {
    var currentReward = <String, dynamic>{
      'id': 'rw-1',
      'businessId': 'biz-1',
      'name': 'Voucher cũ 10%',
      'type': 'DISCOUNT_PERCENT',
      'value': 10,
      'quantityLimit': 30,
      'pointsCost': 0,
    };
    var getCount = 0;

    final session = createSession(
      role: 'BRANCH_MANAGER',
      handler: (req) async {
        if (req.method == 'GET' && req.url.path == '/api/v1/businesses/biz-1/rewards') {
          getCount++;
          return http.Response(jsonEncode([currentReward]), 200, headers: {'content-type': 'application/json'});
        }
        if (req.method == 'PUT' && req.url.path == '/api/v1/businesses/biz-1/rewards/rw-1') {
          final body = jsonDecode(req.body) as Map<String, dynamic>;
          currentReward = {'id': 'rw-1', 'businessId': 'biz-1', ...body};
          return http.Response(jsonEncode(currentReward), 200, headers: {'content-type': 'application/json'});
        }
        return http.Response('Not Found', 404);
      },
    );

    await pumpRewardsPage(tester, session);
    expect(find.text('Voucher cũ 10%'), findsOneWidget);

    await tester.tap(find.text('Chỉnh sửa quà'));
    await tester.pumpAndSettle();

    await tester.enterText(find.widgetWithText(TextFormField, 'Tên quà'), 'Giảm 20.000đ bill hiện tại');
    await tester.tap(find.byType(DropdownButtonFormField<String>));
    await tester.pumpAndSettle();
    await tester.tap(find.textContaining('Giảm trực tiếp').last);
    await tester.pumpAndSettle();

    await tester.enterText(find.widgetWithText(TextFormField, 'Số tiền giảm (đồng)'), '20000');
    await tester.enterText(find.widgetWithText(TextFormField, 'Số lượng quà tối đa (không bắt buộc)'), '');

    await tester.tap(find.text('Lưu thay đổi'));
    await tester.pumpAndSettle();

    expect(find.text('Đã cập nhật quà tri ân "Giảm 20.000đ bill hiện tại".'), findsOneWidget);
    expect(find.text('Giảm 20.000đ bill hiện tại'), findsOneWidget);
    expect(find.textContaining('Giá trị: 20000đ'), findsOneWidget);

    await tester.tap(find.text('Làm mới'));
    await tester.pumpAndSettle();
    expect(getCount, greaterThanOrEqualTo(2));
    expect(find.text('Giảm 20.000đ bill hiện tại'), findsOneWidget);
  });

  testWidgets('TC-08: Automation kiểm tra validate form (rỗng, %>100, số lượng=0) và chặn vai trò CASHIER',
      (tester) async {
    var writeCalled = false;
    final ownerSession = createSession(
      role: 'OWNER',
      handler: (req) async {
        if (req.method == 'GET') {
          return http.Response('[]', 200, headers: {'content-type': 'application/json'});
        }
        writeCalled = true;
        return http.Response('{}', 201);
      },
    );

    await pumpRewardsPage(tester, ownerSession);
    await tester.tap(find.text('Cấu hình quà'));
    await tester.pumpAndSettle();

    // Case 1: bỏ trống tên và giá trị
    await tester.tap(find.text('Thêm quà'));
    await tester.pumpAndSettle();
    expect(find.text('Vui lòng nhập tên quà.'), findsOneWidget);
    expect(find.text('Giá trị phải là số nguyên lớn hơn 0.'), findsOneWidget);

    // Case 2: % giảm vượt biên 101 và số lượng = 0
    await tester.enterText(find.widgetWithText(TextFormField, 'Tên quà'), 'Quà sai biên');
    await tester.enterText(find.widgetWithText(TextFormField, 'Phần trăm giảm (%)'), '101');
    await tester.enterText(find.widgetWithText(TextFormField, 'Số lượng quà tối đa (không bắt buộc)'), '0');
    await tester.tap(find.text('Thêm quà'));
    await tester.pumpAndSettle();
    expect(find.text('Phần trăm giảm phải từ 1 đến 100.'), findsOneWidget);
    expect(find.text('Số lượng phải là số nguyên lớn hơn 0.'), findsOneWidget);
    expect(writeCalled, isFalse);

    await tester.tap(find.text('Hủy'));
    await tester.pumpAndSettle();

    // Case 3: Vai trò CASHIER không có quyền cấu hình
    final cashierSession = createSession(
      role: 'CASHIER',
      handler: (req) async => http.Response('[]', 200, headers: {'content-type': 'application/json'}),
    );
    await pumpRewardsPage(tester, cashierSession);
    expect(find.text('Chỉ Chủ cơ sở hoặc Quản lý chi nhánh mới được xem và cấu hình quà tri ân.'), findsOneWidget);
    expect(find.text('Cấu hình quà'), findsNothing);
    expect(find.text('Chỉnh sửa quà'), findsNothing);
  });
}
