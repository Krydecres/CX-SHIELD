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

SessionController _session(MockClient client) {
  final session = SessionController(
    api: ApiClient(
      baseUrl: 'http://api.test',
      accessToken: () => 'jwt',
      httpClient: client,
    ),
    auth: _FakeAuth(),
  );
  session.me = const Me(
    userId: 'u-1',
    onboarded: true,
    memberships: [
      Membership(
        id: 'm-1',
        role: 'CASHIER',
        business: Business(
          id: 'b-1',
          brandName: 'Quán Demo',
          displayName: 'Quán Demo',
        ),
      ),
    ],
  );
  session.branches = const [
    Branch(id: 'br-1', businessId: 'b-1', code: 'CN01', name: 'Chi nhánh Q1'),
  ];
  session.selectedBranch = session.branches.first;
  session.status = SessionStatus.ready;
  return session;
}

Map<String, dynamic> _success({String method = 'MANUAL_CODE'}) => {
  'redemptionId': 'red-1',
  'method': method,
  'voucherCode': 'CX-ABC123',
  'rewardName': 'Voucher giảm 20%',
  'rewardType': 'DISCOUNT_PERCENT',
  'rewardValue': 20,
};

void main() {
  testWidgets('nhập mã và đổi voucher thành công', (tester) async {
    http.Request? sent;
    final session = _session(
      MockClient((request) async {
        sent = request;
        return http.Response.bytes(utf8.encode(jsonEncode(_success())), 200);
      }),
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: M208CashierScreen(session: session)),
      ),
    );

    await tester.enterText(
      find.byKey(const Key('voucher-code-field')),
      'CX-ABC123',
    );
    await tester.tap(find.byKey(const Key('redeem-voucher-button')));
    await tester.pumpAndSettle();

    expect(find.text('Đổi thành công: Voucher giảm 20%.'), findsOneWidget);
    expect(sent?.method, 'POST');
    expect(sent?.url.path, '/api/v1/businesses/b-1/voucher-redemptions');
    expect(jsonDecode(sent!.body), {
      'branchId': 'br-1',
      'voucherCode': 'CX-ABC123',
      'method': 'MANUAL_CODE',
    });
  });

  testWidgets('hiển thị lỗi khi voucher đã được đổi', (tester) async {
    final session = _session(
      MockClient(
        (_) async => http.Response.bytes(
          utf8.encode(
            jsonEncode({
              'code': 'VOUCHER_ALREADY_REDEEMED',
              'message': 'Voucher này đã được đổi trước đó.',
            }),
          ),
          409,
        ),
      ),
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: M208CashierScreen(session: session)),
      ),
    );

    await tester.enterText(
      find.byKey(const Key('voucher-code-field')),
      'CX-ABC123',
    );
    await tester.tap(find.byKey(const Key('redeem-voucher-button')));
    await tester.pumpAndSettle();

    expect(find.text('Voucher này đã được đổi trước đó.'), findsOneWidget);
  });

  testWidgets('ghi nhận quà tại bàn bằng voucher hợp lệ với phương thức POS', (
    tester,
  ) async {
    http.Request? sent;
    final session = _session(
      MockClient((request) async {
        sent = request;
        return http.Response.bytes(
          utf8.encode(jsonEncode(_success(method: 'POS'))),
          200,
        );
      }),
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: M208CashierScreen(session: session)),
      ),
    );

    await tester.enterText(
      find.byKey(const Key('voucher-code-field')),
      'CX-ABC123',
    );
    await tester.tap(find.byKey(const Key('table-gift-checkbox')));
    await tester.tap(find.byKey(const Key('redeem-voucher-button')));
    await tester.pumpAndSettle();

    expect(find.text('Đã ghi nhận đổi voucher tại bàn.'), findsOneWidget);
    expect(jsonDecode(sent!.body), {
      'branchId': 'br-1',
      'voucherCode': 'CX-ABC123',
      'method': 'POS',
    });
  });

  testWidgets('không gọi backend nếu thiếu mã kể cả với phương thức POS', (
    tester,
  ) async {
    var requests = 0;
    final session = _session(
      MockClient((_) async {
        requests++;
        return http.Response('{}', 200);
      }),
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: M208CashierScreen(session: session)),
      ),
    );

    await tester.tap(find.byKey(const Key('table-gift-checkbox')));
    await tester.tap(find.byKey(const Key('redeem-voucher-button')));
    await tester.pumpAndSettle();

    expect(requests, 0);
    expect(find.text('Vui lòng nhập hoặc quét mã voucher.'), findsOneWidget);
  });
}
