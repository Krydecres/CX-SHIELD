import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/screens/m2_08_cashier_screen.dart';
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

/// SCRUM-316: [E6.3] Kiểm thử tự động (qa-auto) luồng chính M2-08 Màn thu ngân đổi quà (Frontend).
/// Story cha: SCRUM-139 | Task code: SCRUM-260.
void main() {
  SessionController createSession({
    required List<Branch> branches,
    required Future<http.Response> Function(http.Request) handler,
  }) {
    final controller = SessionController(
      api: ApiClient(
        baseUrl: 'http://api.test',
        accessToken: () => 'test-cashier-jwt',
        httpClient: MockClient(handler),
      ),
      auth: _FakeAuth(),
    );
    controller.me = Me.fromJson({
      'userId': 'qa-cashier-316',
      'onboarded': true,
      'memberships': [
        {
          'membershipId': 'm-qa-316',
          'role': 'CASHIER',
          'business': {'id': 'biz-1', 'brandName': 'Maison Coffee QA'},
        },
      ],
    });
    controller.branches = branches;
    controller.selectedBranch = branches.first;
    controller.status = SessionStatus.ready;
    return controller;
  }

  testWidgets('TC-04: Smoke thu ngân nhập mã thủ công, xác nhận thành công và tự xóa trắng ô nhập', (tester) async {
    Map<String, dynamic>? sentBody;
    final session = createSession(
      branches: const [Branch(id: 'br-1', businessId: 'biz-1', code: 'CN01', name: 'Quận 1')],
      handler: (req) async {
        sentBody = jsonDecode(req.body) as Map<String, dynamic>;
        return http.Response(
          jsonEncode({
            'redemptionId': 'rd-1',
            'method': 'MANUAL_CODE',
            'voucherCode': 'CXAUTO2026',
            'rewardName': 'Tặng 1 ly trà đào',
            'rewardType': 'FREE_ITEM',
            'rewardValue': 1,
          }),
          200,
          headers: {'content-type': 'application/json'},
        );
      },
    );

    await tester.pumpWidget(
      MaterialApp(theme: AppTheme.light(), home: Scaffold(body: M208CashierScreen(session: session))),
    );
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('voucher-code-field')), 'CXAUTO2026');
    await tester.tap(find.byType(FilledButton).first);
    await tester.pumpAndSettle();

    expect(sentBody?['method'], 'MANUAL_CODE');
    expect(sentBody?['voucherCode'], 'CXAUTO2026');
    expect(find.text('Đổi thành công: Tặng 1 ly trà đào.'), findsOneWidget);
    final field = tester.widget<TextField>(find.byKey(const Key('voucher-code-field')));
    expect(field.controller?.text, isEmpty);
  });

  testWidgets('TC-05: Automation tích Đã gửi quà tại bàn (POS) và tự reset checkbox sau khi đổi', (tester) async {
    Map<String, dynamic>? sentBody;
    final session = createSession(
      branches: const [Branch(id: 'br-1', businessId: 'biz-1', code: 'CN01', name: 'Quận 1')],
      handler: (req) async {
        sentBody = jsonDecode(req.body) as Map<String, dynamic>;
        return http.Response(
          jsonEncode({
            'redemptionId': 'rd-2',
            'method': 'POS',
            'voucherCode': 'CXPOS99999',
            'rewardName': 'Giảm 20.000đ',
          }),
          200,
          headers: {'content-type': 'application/json'},
        );
      },
    );

    await tester.pumpWidget(
      MaterialApp(theme: AppTheme.light(), home: Scaffold(body: M208CashierScreen(session: session))),
    );
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('voucher-code-field')), 'CXPOS99999');
    await tester.tap(find.byType(CheckboxListTile));
    await tester.pumpAndSettle();
    await tester.tap(find.byType(FilledButton).first);
    await tester.pumpAndSettle();

    expect(sentBody?['method'], 'POS');
    expect(find.text('Đã ghi nhận đổi voucher tại bàn.'), findsOneWidget);
    final checkbox = tester.widget<CheckboxListTile>(find.byType(CheckboxListTile));
    expect(checkbox.value, isFalse);
  });

  testWidgets('TC-06: Automation chuyển chi nhánh trên dropdown khi cơ sở có nhiều chi nhánh', (tester) async {
    Map<String, dynamic>? sentBody;
    final session = createSession(
      branches: const [
        Branch(id: 'br-1', businessId: 'biz-1', code: 'CN01', name: 'Chi nhánh Quận 1'),
        Branch(id: 'br-2', businessId: 'biz-1', code: 'CN02', name: 'Chi nhánh Quận 3'),
      ],
      handler: (req) async {
        sentBody = jsonDecode(req.body) as Map<String, dynamic>;
        return http.Response(
          jsonEncode({'redemptionId': 'rd-3', 'method': 'MANUAL_CODE', 'voucherCode': 'CXBR2'}),
          200,
          headers: {'content-type': 'application/json'},
        );
      },
    );

    await tester.pumpWidget(
      MaterialApp(theme: AppTheme.light(), home: Scaffold(body: M208CashierScreen(session: session))),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byType(DropdownButtonFormField<String>));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Chi nhánh Quận 3').last);
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('voucher-code-field')), 'CXBR2');
    await tester.tap(find.byType(FilledButton).first);
    await tester.pumpAndSettle();

    expect(sentBody?['branchId'], 'br-2');
    expect(find.text('Đổi voucher thành công.'), findsOneWidget);
  });
}
