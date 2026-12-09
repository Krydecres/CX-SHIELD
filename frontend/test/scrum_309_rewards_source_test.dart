import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d6_01_rewards/reward_models.dart';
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

/// SCRUM-309: [E6.1] Kiểm thử mã nguồn cấu hình quà tri ân D3-12 (Frontend).
/// Story cha: SCRUM-137 (E6.1) | Task code: SCRUM-257.
void main() {
  SessionController createSession({
    required String role,
    required Future<http.Response> Function(http.Request) handler,
  }) {
    final controller = SessionController(
      api: ApiClient(
        baseUrl: 'http://api',
        accessToken: () => 'jwt-token',
        httpClient: MockClient(handler),
      ),
      auth: _FakeAuth(),
    );
    controller.me = Me.fromJson({
      'userId': 'u-owner',
      'onboarded': true,
      'memberships': [
        {
          'membershipId': 'm1',
          'role': role,
          'business': {'id': 'biz-1', 'brandName': 'Maison Coffee'},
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

  Future<void> pumpRewardsPage(
    WidgetTester tester,
    SessionController session, {
    double textScale = 1.0,
  }) async {
    tester.view.physicalSize = const Size(1400, 1800);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        builder: (context, child) => MediaQuery(
          data: MediaQuery.of(context).copyWith(textScaler: TextScaler.linear(textScale)),
          child: child!,
        ),
        home: Scaffold(body: RewardsPage(session: session)),
      ),
    );
    await tester.pumpAndSettle();
  }

  group('TC-10: RewardModels nhãn 4 loại quà, định dạng giá trị và serialize JSON', () {
    test('rewardTypeLabel & rewardValueLabel xử lý đúng đủ 4 loại quà và loại fallback', () {
      expect(rewardTypeLabel('DISCOUNT_PERCENT'), 'Voucher giảm % lần sau');
      expect(rewardTypeLabel('FREE_ITEM'), 'Voucher tặng món lần sau');
      expect(rewardTypeLabel('GIFT'), 'Quà hiện vật');
      expect(rewardTypeLabel('DISCOUNT_AMOUNT'), 'Giảm trực tiếp vào hóa đơn');
      expect(rewardTypeLabel('OTHER'), 'OTHER');

      expect(
        rewardValueLabel(const Reward(
          id: '1', businessId: 'b', name: 'A', type: 'DISCOUNT_PERCENT', value: 20, pointsCost: 0,
        )),
        '20%',
      );
      expect(
        rewardValueLabel(const Reward(
          id: '2', businessId: 'b', name: 'B', type: 'FREE_ITEM', value: 1, pointsCost: 0,
        )),
        '1 phần',
      );
      expect(
        rewardValueLabel(const Reward(
          id: '3', businessId: 'b', name: 'C', type: 'GIFT', value: 2, pointsCost: 0,
        )),
        '2 phần',
      );
      expect(
        rewardValueLabel(const Reward(
          id: '4', businessId: 'b', name: 'D', type: 'DISCOUNT_AMOUNT', value: 50000, pointsCost: 0,
        )),
        '50000đ',
      );
    });

    test('RewardInput.toJson tạo đầy đủ payload chuẩn gửi backend', () {
      const input = RewardInput(
        name: 'Giảm 15%',
        type: 'DISCOUNT_PERCENT',
        value: 15,
        quantityLimit: 50,
        expiresAt: '2027-01-31T16:59:59.000Z',
        conditions: 'Đơn từ 100k',
      );
      expect(input.toJson(), {
        'name': 'Giảm 15%',
        'type': 'DISCOUNT_PERCENT',
        'value': 15,
        'quantityLimit': 50,
        'expiresAt': '2027-01-31T16:59:59.000Z',
        'conditions': 'Đơn từ 100k',
        'pointsCost': 0,
      });
    });
  });

  group('TC-02 & TC-03 [BUG-SCRUM309-03]: Phân quyền hiển thị và gọi API trên RewardsPage theo vai trò', () {
    testWidgets('Vai trò CASHIER bị ẩn nút Cấu hình quà và hiện banner cảnh báo quyền, nhưng vẫn tự động gọi GET /rewards (BUG-SCRUM309-03)', (
      tester,
    ) async {
      final calledUrls = <String>[];
      final session = createSession(
        role: 'CASHIER',
        handler: (request) async {
          calledUrls.add('${request.method} ${request.url.path}');
          return http.Response.bytes(utf8.encode('[]'), 200);
        },
      );

      await pumpRewardsPage(tester, session);

      // TC-02 PASS: Ẩn nút cấu hình và hiện banner cảnh báo
      expect(find.text('Cấu hình quà'), findsNothing);
      expect(find.text('Chỉnh sửa quà'), findsNothing);
      expect(
        find.text('Chỉ Chủ cơ sở hoặc Quản lý chi nhánh mới được xem và cấu hình quà tri ân.'),
        findsOneWidget,
      );

      // TC-03 FAIL (BUG-SCRUM309-03): _onSessionChanged vẫn bắn GET /api/v1/businesses/biz-1/rewards dù !_canEdit
      expect(calledUrls, contains('GET /api/v1/businesses/biz-1/rewards'));
    });

    testWidgets('Vai trò BRANCH_MANAGER được cấp quyền chỉnh sửa quà cấp cơ sở (canManageFunnel=true)', (
      tester,
    ) async {
      final session = createSession(
        role: 'BRANCH_MANAGER',
        handler: (_) async => http.Response.bytes(utf8.encode('[]'), 200),
      );

      await pumpRewardsPage(tester, session);
      expect(find.text('Cấu hình quà'), findsOneWidget);
    });
  });

  group('TC-11: Luồng cấu hình quà D3-12 — Danh sách rỗng, validation form, tạo mới POST và chỉnh sửa PUT', () {
    testWidgets('OWNER mở form tạo quà, kiểm tra validation biên và tạo mới thành công (POST)', (
      tester,
    ) async {
      http.Request? postRequest;
      final session = createSession(
        role: 'OWNER',
        handler: (request) async {
          if (request.method == 'GET' && request.url.path == '/api/v1/businesses/biz-1/rewards') {
            return http.Response.bytes(utf8.encode('[]'), 200);
          }
          if (request.method == 'POST' && request.url.path == '/api/v1/businesses/biz-1/rewards') {
            postRequest = request;
            return http.Response.bytes(
              utf8.encode(jsonEncode({
                'id': 'rew-1',
                'businessId': 'biz-1',
                'name': 'Voucher cảm ơn',
                'type': 'DISCOUNT_PERCENT',
                'value': 20,
                'quantityLimit': 100,
                'expiresAt': null,
                'conditions': 'Áp dụng tại quán',
                'pointsCost': 0,
              })),
              201,
            );
          }
          return http.Response('Not found', 404);
        },
      );

      await pumpRewardsPage(tester, session, textScale: 0.8);
      expect(find.text('Chưa có quà tri ân. Hãy thêm quà để bắt đầu cấu hình.'), findsOneWidget);

      // Mở dialog thêm quà
      await tester.tap(find.text('Cấu hình quà'));
      await tester.pumpAndSettle();
      expect(find.text('Thêm quà tri ân'), findsOneWidget);

      // Bấm Thêm quà khi bỏ trống -> báo lỗi validation
      await tester.tap(find.text('Thêm quà'));
      await tester.pumpAndSettle();
      expect(find.text('Vui lòng nhập tên quà.'), findsOneWidget);
      expect(find.text('Giá trị phải là số nguyên lớn hơn 0.'), findsOneWidget);

      // Nhập phần trăm > 100 và số lượng <= 0 -> báo lỗi validation
      await tester.enterText(find.widgetWithText(TextFormField, 'Tên quà'), 'Voucher cảm ơn');
      await tester.enterText(find.widgetWithText(TextFormField, 'Phần trăm giảm (%)'), '150');
      await tester.enterText(find.widgetWithText(TextFormField, 'Số lượng quà tối đa (không bắt buộc)'), '0');
      await tester.tap(find.text('Thêm quà'));
      await tester.pumpAndSettle();
      expect(find.text('Phần trăm giảm phải từ 1 đến 100.'), findsOneWidget);
      expect(find.text('Số lượng phải là số nguyên lớn hơn 0.'), findsOneWidget);

      // Nhập hợp lệ -> gửi POST và cập nhật giao diện
      await tester.enterText(find.widgetWithText(TextFormField, 'Phần trăm giảm (%)'), '20');
      await tester.enterText(find.widgetWithText(TextFormField, 'Số lượng quà tối đa (không bắt buộc)'), '100');
      await tester.enterText(find.widgetWithText(TextFormField, 'Điều kiện áp dụng (không bắt buộc)'), 'Áp dụng tại quán');
      await tester.tap(find.text('Thêm quà'));
      await tester.pumpAndSettle();

      expect(postRequest, isNotNull);
      final sent = jsonDecode(postRequest!.body) as Map<String, dynamic>;
      expect(sent['name'], 'Voucher cảm ơn');
      expect(sent['type'], 'DISCOUNT_PERCENT');
      expect(sent['value'], 20);
      expect(sent['quantityLimit'], 100);
      expect(sent['conditions'], 'Áp dụng tại quán');

      expect(find.text('Đã thêm quà tri ân "Voucher cảm ơn".'), findsOneWidget);
      expect(find.text('Chỉnh sửa quà'), findsOneWidget);
    });

    testWidgets('OWNER chỉnh sửa quà hiện có (PUT) và hiển thị cảnh báo khi có > 1 quà', (
      tester,
    ) async {
      http.Request? putRequest;
      final session = createSession(
        role: 'OWNER',
        handler: (request) async {
          if (request.method == 'GET') {
            return http.Response.bytes(
              utf8.encode(jsonEncode([
                {
                  'id': 'rew-1',
                  'businessId': 'biz-1',
                  'name': 'Quà cũ',
                  'type': 'FREE_ITEM',
                  'value': 1,
                  'quantityLimit': 50,
                  'expiresAt': '2027-06-30T16:59:59Z',
                  'conditions': 'Đơn từ 50k',
                  'pointsCost': 0,
                },
                {
                  'id': 'rew-2',
                  'businessId': 'biz-1',
                  'name': 'Quà trùng',
                  'type': 'GIFT',
                  'value': 1,
                  'pointsCost': 0,
                },
              ])),
              200,
            );
          }
          if (request.method == 'PUT' && request.url.path == '/api/v1/businesses/biz-1/rewards/rew-1') {
            putRequest = request;
            return http.Response.bytes(
              utf8.encode(jsonEncode({
                'id': 'rew-1',
                'businessId': 'biz-1',
                'name': 'Quà mới cập nhật',
                'type': 'FREE_ITEM',
                'value': 2,
                'quantityLimit': 80,
                'expiresAt': '2027-06-30T16:59:59Z',
                'conditions': 'Đơn từ 50k',
                'pointsCost': 0,
              })),
              200,
            );
          }
          return http.Response('Not found', 404);
        },
      );

      await pumpRewardsPage(tester, session, textScale: 0.8);
      expect(
        find.text('Cơ sở đang có nhiều cấu hình quà. Hãy giữ lại một cấu hình trước khi chạy migration E6.1.'),
        findsOneWidget,
      );

      await tester.tap(find.text('Chỉnh sửa quà'));
      await tester.pumpAndSettle();
      expect(find.text('Chỉnh sửa quà tri ân'), findsOneWidget);

      await tester.enterText(find.widgetWithText(TextFormField, 'Tên quà'), 'Quà mới cập nhật');
      await tester.enterText(find.widgetWithText(TextFormField, 'Số phần quà'), '2');
      await tester.enterText(find.widgetWithText(TextFormField, 'Số lượng quà tối đa (không bắt buộc)'), '80');
      await tester.tap(find.text('Lưu thay đổi'));
      await tester.pumpAndSettle();

      expect(putRequest, isNotNull);
      expect(find.text('Đã cập nhật quà tri ân "Quà mới cập nhật".'), findsOneWidget);
      expect(find.text('Quà mới cập nhật'), findsOneWidget);
    });
  });

  group('TC-12 [BUG-SCRUM309-05]: Lỗi hiển thị conditions trên danh sách & Reward.fromJson thiếu null-safety', () {
    testWidgets('_RewardListTile không hiển thị trường conditions dù bản ghi quà đã có điều kiện áp dụng', (
      tester,
    ) async {
      final session = createSession(
        role: 'OWNER',
        handler: (_) async => http.Response.bytes(
          utf8.encode(jsonEncode([
            {
              'id': 'rew-1',
              'businessId': 'biz-1',
              'name': 'Quà có điều kiện',
              'type': 'DISCOUNT_PERCENT',
              'value': 15,
              'conditions': 'Chỉ áp dụng thứ 2 - thứ 6',
              'pointsCost': 0,
            },
          ])),
          200,
        ),
      );

      await pumpRewardsPage(tester, session);
      expect(find.text('Quà có điều kiện'), findsOneWidget);
      // Bằng chứng BUG-SCRUM309-05: conditions không được render trong _RewardListTile
      expect(find.textContaining('Chỉ áp dụng thứ 2 - thứ 6'), findsNothing);
    });

    test('Reward.fromJson ném TypeError khi thiếu trường bắt buộc hoặc value=null', () {
      expect(
        () => Reward.fromJson({
          'id': 'rew-1',
          'businessId': 'biz-1',
          'name': 'Quà lỗi',
          'type': 'GIFT',
          'value': null,
        }),
        throwsA(isA<TypeError>()),
      );
    });

    testWidgets('DropdownButtonFormField trong _RewardFormDialog thiếu isExpanded: true gây RenderFlex overflow', (
      tester,
    ) async {
      final errors = <FlutterErrorDetails>[];
      final oldHandler = FlutterError.onError;
      FlutterError.onError = errors.add;
      addTearDown(() => FlutterError.onError = oldHandler);

      final session = createSession(
        role: 'OWNER',
        handler: (_) async => http.Response.bytes(utf8.encode('[]'), 200),
      );

      await pumpRewardsPage(tester, session, textScale: 1.0);
      await tester.tap(find.text('Cấu hình quà'));
      await tester.pumpAndSettle();

      // Bằng chứng BUG-SCRUM309-05: thiếu isExpanded: true trên DropdownButtonFormField gây overflow ngang
      expect(
        errors.any((e) => e.exceptionAsString().contains('A RenderFlex overflowed')),
        isTrue,
      );
    });
  });
}
