import 'dart:convert';

import 'package:cx_shield/core/services/referral_landing_api.dart';
import 'package:cx_shield/screens/m2_04_referral_landing_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  testWidgets('SCRUM-294 (E25.2): M2-04 loads referral landing, validates phone and claims voucher', (tester) async {
    tester.view.physicalSize = const Size(800, 1200);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    String? claimedPhone;
    final client = MockClient((request) async {
      if (request.method == 'GET' && request.url.path.endsWith('/api/v1/public/referrals/FRIEND2026')) {
        return http.Response.bytes(
          utf8.encode(jsonEncode({
            'success': true,
            'data': {
              'referralId': 'ref-1',
              'code': 'FRIEND2026',
              'businessId': 'biz-1',
              'businessName': 'Maison Coffee',
              'branchName': 'Quận 1',
              'primaryColor': '#1E3A8A',
              'referrerDisplayName': 'Nguyễn Văn A',
              'rewardName': 'Giảm 20% hóa đơn đầu tiên',
              'rewardDescription': 'Áp dụng cho khách mới',
              'rewardType': 'DISCOUNT_PERCENT',
              'rewardValue': 20,
              'status': 'PENDING',
              'totalClicks': 3,
              'totalClaims': 1,
            },
          })),
          200,
        );
      }
      if (request.method == 'POST' && request.url.path.endsWith('/api/v1/public/referrals/FRIEND2026/claim')) {
        final body = jsonDecode(request.body) as Map<String, dynamic>;
        claimedPhone = body['refereePhone'] as String?;
        return http.Response.bytes(
          utf8.encode(jsonEncode({
            'success': true,
            'data': {
              'referralId': 'ref-1',
              'code': 'FRIEND2026',
              'voucherId': 'v-1',
              'voucherCode': 'REF-ABC123',
              'rewardName': 'Giảm 20% hóa đơn đầu tiên',
              'rewardType': 'DISCOUNT_PERCENT',
              'rewardValue': 20,
              'businessName': 'Maison Coffee',
              'expiresAt': '2027-01-15T00:00:00Z',
              'alreadyClaimed': false,
              'message': 'Chúc mừng! Bạn đã nhận thành công voucher ưu đãi khách mới.',
            },
          })),
          200,
        );
      }
      return http.Response.bytes(utf8.encode('{"message":"Không tìm thấy"}'), 404);
    });

    await tester.pumpWidget(
      MaterialApp(
        home: M204ReferralLandingScreen(
          referralCode: 'FRIEND2026',
          api: ReferralLandingApi(client: client, baseUrl: 'http://api'),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Maison Coffee'), findsOneWidget);
    expect(find.text('Giảm 20% hóa đơn đầu tiên'), findsOneWidget);

    // Nhập SĐT sai định dạng -> hiện lỗi validate
    await tester.enterText(find.byKey(const Key('referral-phone-input')), '12345');
    await tester.tap(find.byKey(const Key('referral-claim-button')));
    await tester.pumpAndSettle();
    expect(find.textContaining('không đúng định dạng'), findsOneWidget);
    expect(claimedPhone, isNull);

    // Nhập SĐT hợp lệ -> nhận mã voucher
    await tester.enterText(find.byKey(const Key('referral-phone-input')), '0987654321');
    await tester.enterText(find.byKey(const Key('referral-name-input')), 'Trần Thị B');
    await tester.tap(find.byKey(const Key('referral-claim-button')));
    await tester.pumpAndSettle();

    expect(claimedPhone, '0987654321');
    expect(find.byKey(const Key('referral-voucher-card')), findsOneWidget);
    expect(find.text('REF-ABC123'), findsOneWidget);
  });

  testWidgets('SCRUM-294 (E25.2): M2-04 shows clear error when referral code is invalid (404)', (tester) async {
    final client = MockClient((_) async => http.Response.bytes(
          utf8.encode('{"message":"Liên kết giới thiệu không tồn tại hoặc đã hết hạn."}'),
          404,
        ));

    await tester.pumpWidget(
      MaterialApp(
        home: M204ReferralLandingScreen(
          referralCode: 'BADCODE',
          api: ReferralLandingApi(client: client, baseUrl: 'http://api'),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('referral-error-text')), findsOneWidget);
    expect(find.textContaining('không tồn tại'), findsOneWidget);
  });
}
