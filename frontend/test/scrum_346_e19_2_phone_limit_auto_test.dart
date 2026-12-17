import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/screens/m2_01_reward_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  const bizId = '1be9950c-230b-464c-a915-b557caf06575';

  group('SCRUM-346 E19.2 Phone Voucher Limit Automation', () {
    testWidgets('TC01 hien thong bao 429 khi SDT vuot gioi han tan suat nhan voucher', (tester) async {
      final api = ApiClient(
        baseUrl: 'http://api.test',
        accessToken: () => null,
        httpClient: MockClient((req) async {
          return http.Response.bytes(
            utf8.encode(jsonEncode({
              'code': 'REWARD_FREQUENCY_LIMIT_EXCEEDED',
              'message': 'Số điện thoại này đã nhận tối đa 1 ưu đãi trong 30 ngày gần nhất.',
            })),
            429,
          );
        }),
      );

      await tester.pumpWidget(
        MaterialApp(theme: AppTheme.light(), home: M201RewardScreen(businessId: bizId, apiClient: api)),
      );

      await tester.enterText(find.byType(TextFormField), '0987654321');
      await tester.tap(find.text('Nhận mã ưu đãi'));
      await tester.pumpAndSettle();

      expect(find.textContaining('đã nhận tối đa 1 ưu đãi'), findsOneWidget);
      expect(find.text('Nhận ưu đãi thành công'), findsNothing);
    });

    testWidgets('TC02 dinh dang +84 duoc chap nhan va van bi chan 429 neu trung SDT', (tester) async {
      String? sentPhone;
      final api = ApiClient(
        baseUrl: 'http://api.test',
        accessToken: () => null,
        httpClient: MockClient((req) async {
          final body = jsonDecode(req.body) as Map<String, dynamic>;
          sentPhone = body['phone'] as String?;
          return http.Response.bytes(
            utf8.encode(jsonEncode({
              'code': 'REWARD_FREQUENCY_LIMIT_EXCEEDED',
              'message': 'Số điện thoại này đã nhận tối đa 1 ưu đãi trong 30 ngày gần nhất.',
            })),
            429,
          );
        }),
      );

      await tester.pumpWidget(
        MaterialApp(theme: AppTheme.light(), home: M201RewardScreen(businessId: bizId, apiClient: api)),
      );

      await tester.enterText(find.byType(TextFormField), '+84987654321');
      await tester.tap(find.text('Nhận mã ưu đãi'));
      await tester.pumpAndSettle();

      expect(sentPhone, '+84987654321');
      expect(find.textContaining('đã nhận tối đa 1 ưu đãi'), findsOneWidget);
    });

    testWidgets('TC03 SDT moi hop le nhan duoc ma voucher CX thanh cong', (tester) async {
      final api = ApiClient(
        baseUrl: 'http://api.test',
        accessToken: () => null,
        httpClient: MockClient((req) async {
          return http.Response.bytes(
            utf8.encode(jsonEncode({
              'customerId': 'c-2',
              'voucherId': 'v-2',
              'voucherCode': 'CX-FRESH9',
              'messageId': 'm-2',
              'channel': 'ZALO',
              'messageStatus': 'PENDING',
              'simulated': true,
              'notice': 'Đã cấp mã ưu đãi.',
            })),
            201,
          );
        }),
      );

      await tester.pumpWidget(
        MaterialApp(theme: AppTheme.light(), home: M201RewardScreen(businessId: bizId, apiClient: api)),
      );

      await tester.enterText(find.byType(TextFormField), '0987654322');
      await tester.tap(find.text('Nhận mã ưu đãi'));
      await tester.pumpAndSettle();

      expect(find.text('Nhận ưu đãi thành công'), findsOneWidget);
      expect(find.text('CX-FRESH9'), findsOneWidget);
    });

    test('TC04 validateRewardPhone chan cac dinh dang SDT khong hop le', () {
      expect(validateRewardPhone(''), isNotNull);
      expect(validateRewardPhone('abc1234567'), isNotNull);
      expect(validateRewardPhone('098765432'), isNotNull);
      expect(validateRewardPhone('0987654321'), isNull);
      expect(validateRewardPhone('+84987654321'), isNull);
    });
  });
}
