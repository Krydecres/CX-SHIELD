import 'dart:convert';

import 'package:cx_shield/core/services/referral_landing_api.dart';
import 'package:cx_shield/screens/m2_04_referral_landing_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// SCRUM-418 — Kiểm thử tự động giao diện [E25.2] M2-04 Trang nhận quà giới thiệu.

http.Response _json(Object body, [int status = 200]) => http.Response.bytes(
      utf8.encode(jsonEncode(body)),
      status,
      headers: {'content-type': 'application/json; charset=utf-8'},
    );

final _landingBody = {
  'success': true,
  'data': {
    'referralId': 'ref-qa-1',
    'code': 'FRIEND2026',
    'businessId': 'biz-qa-1',
    'businessName': 'Phở QA Demo',
    'branchName': 'Quận 1',
    'primaryColor': '#F97316',
    'referrerDisplayName': 'Nguyễn Văn A',
    'rewardName': 'Giảm 20% hóa đơn đầu tiên',
    'rewardDescription': 'Áp dụng cho khách mới qua link giới thiệu',
    'rewardType': 'DISCOUNT_PERCENT',
    'rewardValue': 20,
    'status': 'PENDING',
    'totalClicks': 5,
    'totalClaims': 2,
  },
};

void _setViewport(WidgetTester tester) {
  tester.view.physicalSize = const Size(800, 1400);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(tester.view.reset);
}

void main() {
  testWidgets('TC-FE-01 Tải trang M2-04 thành công hiển thị thương hiệu, người mời và ưu đãi', (tester) async {
    _setViewport(tester);
    final client = MockClient((req) async => _json(_landingBody));

    await tester.pumpWidget(MaterialApp(
      home: M204ReferralLandingScreen(
        referralCode: 'FRIEND2026',
        api: ReferralLandingApi(client: client, baseUrl: 'http://api.test'),
      ),
    ));
    await tester.pumpAndSettle();

    expect(find.text('Phở QA Demo'), findsOneWidget);
    expect(find.text('Giảm 20% hóa đơn đầu tiên'), findsOneWidget);
    expect(find.textContaining('Nguyễn Văn A'), findsOneWidget);
  });

  testWidgets('TC-FE-02 Luồng sai: mã giới thiệu rỗng báo lỗi ngay không gọi API', (tester) async {
    _setViewport(tester);
    var calls = 0;
    final client = MockClient((req) async {
      calls++;
      return _json(_landingBody);
    });

    await tester.pumpWidget(MaterialApp(
      home: M204ReferralLandingScreen(
        referralCode: '   ',
        api: ReferralLandingApi(client: client, baseUrl: 'http://api.test'),
      ),
    ));
    await tester.pumpAndSettle();

    expect(calls, 0);
    expect(find.textContaining('Thiếu mã giới thiệu'), findsOneWidget);
  });

  testWidgets('TC-FE-03 Luồng sai: validate SĐT rỗng và SĐT sai định dạng chặn gửi API', (tester) async {
    _setViewport(tester);
    var postCalls = 0;
    final client = MockClient((req) async {
      if (req.method == 'POST') postCalls++;
      return _json(_landingBody);
    });

    await tester.pumpWidget(MaterialApp(
      home: M204ReferralLandingScreen(
        referralCode: 'FRIEND2026',
        api: ReferralLandingApi(client: client, baseUrl: 'http://api.test'),
      ),
    ));
    await tester.pumpAndSettle();

    // Bấm gửi khi SĐT rỗng
    await tester.tap(find.byKey(const Key('referral-claim-button')));
    await tester.pumpAndSettle();
    expect(postCalls, 0);

    // Nhập SĐT sai định dạng
    await tester.enterText(find.byKey(const Key('referral-phone-input')), '01234');
    await tester.tap(find.byKey(const Key('referral-claim-button')));
    await tester.pumpAndSettle();
    expect(find.textContaining('không đúng định dạng'), findsOneWidget);
    expect(postCalls, 0);
  });

  testWidgets('TC-FE-04 Luồng sai: tự giới thiệu (422 SELF_REFERRAL_NOT_ALLOWED) hiện thông báo lỗi', (tester) async {
    _setViewport(tester);
    final client = MockClient((req) async {
      if (req.method == 'POST') {
        return _json({
          'code': 'SELF_REFERRAL_NOT_ALLOWED',
          'message': 'Bạn không thể dùng chính số điện thoại của người giới thiệu để nhận ưu đãi khách mới.',
        }, 422);
      }
      return _json(_landingBody);
    });

    await tester.pumpWidget(MaterialApp(
      home: M204ReferralLandingScreen(
        referralCode: 'FRIEND2026',
        api: ReferralLandingApi(client: client, baseUrl: 'http://api.test'),
      ),
    ));
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('referral-phone-input')), '0901234567');
    await tester.tap(find.byKey(const Key('referral-claim-button')));
    await tester.pumpAndSettle();

    expect(find.textContaining('chính số điện thoại của người giới thiệu'), findsOneWidget);
  });

  testWidgets('TC-FE-05 Nhận voucher thành công hiện mã REF-XXXXXX và thẻ QR voucher', (tester) async {
    _setViewport(tester);
    final client = MockClient((req) async {
      if (req.method == 'POST') {
        return _json({
          'success': true,
          'data': {
            'referralId': 'ref-qa-1',
            'code': 'FRIEND2026',
            'voucherId': 'v-qa-1',
            'voucherCode': 'REF-QA2026',
            'rewardName': 'Giảm 20% hóa đơn đầu tiên',
            'rewardType': 'DISCOUNT_PERCENT',
            'rewardValue': 20,
            'businessName': 'Phở QA Demo',
            'expiresAt': '2027-01-18T00:00:00Z',
            'alreadyClaimed': false,
            'message': 'Chúc mừng! Bạn đã nhận thành công voucher ưu đãi khách mới.',
          },
        });
      }
      return _json(_landingBody);
    });

    await tester.pumpWidget(MaterialApp(
      home: M204ReferralLandingScreen(
        referralCode: 'FRIEND2026',
        api: ReferralLandingApi(client: client, baseUrl: 'http://api.test'),
      ),
    ));
    await tester.pumpAndSettle();

    await tester.enterText(find.byKey(const Key('referral-phone-input')), '+84987654321');
    await tester.enterText(find.byKey(const Key('referral-name-input')), 'Trần Thị QA');
    await tester.tap(find.byKey(const Key('referral-claim-button')));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('referral-voucher-card')), findsOneWidget);
    expect(find.text('REF-QA2026'), findsOneWidget);
  });
}
