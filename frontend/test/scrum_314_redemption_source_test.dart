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

/// SCRUM-314: [E6.3] Kiểm thử mã nguồn (qa-wb) màn thu ngân đổi quà M2-08 (Frontend).
/// Story cha: SCRUM-139 | Task code: SCRUM-260.
void main() {
  SessionController createSession(Future<http.Response> Function(http.Request) handler) {
    final controller = SessionController(
      api: ApiClient(
        baseUrl: 'http://api.test',
        accessToken: () => 'cashier-jwt',
        httpClient: MockClient(handler),
      ),
      auth: _FakeAuth(),
    );
    controller.me = Me.fromJson({
      'userId': 'u-cashier',
      'onboarded': true,
      'memberships': [
        {
          'membershipId': 'm-cashier',
          'role': 'CASHIER',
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

  testWidgets('TC-08: Validate trống mã voucher và hiển thị lỗi 409 ApiException mà vẫn mở khóa form', (tester) async {
    var apiCalls = 0;
    final session = createSession((req) async {
      apiCalls++;
      return http.Response(
        jsonEncode({'code': 'VOUCHER_ALREADY_REDEEMED', 'message': 'Voucher này đã được đổi trước đó.'}),
        409,
        headers: {'content-type': 'application/json'},
      );
    });

    await tester.pumpWidget(
      MaterialApp(theme: AppTheme.light(), home: Scaffold(body: M208CashierScreen(session: session))),
    );
    await tester.pumpAndSettle();

    // Bỏ trống mã -> chặn gọi API
    final submitBtn = find.byType(FilledButton).first;
    await tester.tap(submitBtn);
    await tester.pumpAndSettle();
    expect(apiCalls, 0);
    expect(find.text('Vui lòng nhập hoặc quét mã voucher.'), findsOneWidget);

    // Nhập mã đã dùng -> backend trả 409 -> hiện lỗi và mở khóa ô nhập
    await tester.enterText(find.byKey(const Key('voucher-code-field')), 'CXUSED1234');
    await tester.tap(submitBtn);
    await tester.pumpAndSettle();
    expect(apiCalls, 1);
    expect(find.text('Voucher này đã được đổi trước đó.'), findsOneWidget);
    final field = tester.widget<TextField>(find.byKey(const Key('voucher-code-field')));
    expect(field.enabled, isTrue);
  });

  testWidgets('TC-09: Xử lý an toàn ngoại lệ mạng ClientException qua ApiClient và mở khóa lại form',
      (tester) async {
    final session = createSession((req) async {
      throw http.ClientException('Network timeout');
    });

    await tester.pumpWidget(
      MaterialApp(theme: AppTheme.light(), home: Scaffold(body: M208CashierScreen(session: session))),
    );
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('voucher-code-field')), 'CXNET12345');
    final submitBtn = find.byType(FilledButton).first;
    await tester.tap(submitBtn);
    await tester.pumpAndSettle();

    // ApiClient bọc lỗi mạng thành ApiException -> M208CashierScreen reset _isSubmitting = false và không khóa form
    final field = tester.widget<TextField>(find.byKey(const Key('voucher-code-field')));
    expect(field.enabled, isTrue);
  });
}
