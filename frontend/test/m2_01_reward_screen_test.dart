import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/screens/m2_01_reward_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  group('validateRewardPhone', () {
    test('kiểm tra SĐT hợp lệ và không hợp lệ', () {
      expect(validateRewardPhone(null), isNotNull);
      expect(validateRewardPhone('12345'), isNotNull);
      expect(validateRewardPhone('0901234567'), isNull);
      expect(validateRewardPhone('+84901234567'), isNull);
    });
  });

  group('M201RewardScreen', () {
    testWidgets('gửi SĐT hợp lệ và hiển thị mã Voucher kèm trạng thái mô phỏng', (tester) async {
      final api = ApiClient(
        baseUrl: 'http://api.test',
        accessToken: () => null,
        httpClient: MockClient((request) async {
          expect(request.url.path, '/api/v1/public/rewards/claim');
          return http.Response.bytes(
            utf8.encode(jsonEncode({
              'customerId': 'c-1',
              'voucherId': 'v-1',
              'voucherCode': 'CX-ABC123',
              'messageId': 'm-1',
              'channel': 'ZALO',
              'messageStatus': 'PENDING',
              'simulated': true,
              'notice': 'Đã cấp mã ưu đãi (chế độ mô phỏng).',
            })),
            201,
          );
        }),
      );

      await tester.pumpWidget(
        MaterialApp(theme: AppTheme.light(), home: M201RewardScreen(businessId: '11111111-2222-4333-8444-555555555555', apiClient: api)),
      );

      await tester.enterText(find.byType(TextFormField), '0901234567');
      await tester.tap(find.text('Nhận mã ưu đãi'));
      await tester.pumpAndSettle();

      expect(find.text('Nhận ưu đãi thành công'), findsOneWidget);
      expect(find.text('CX-ABC123'), findsOneWidget);
      expect(find.textContaining('hãy lưu lại mã'), findsOneWidget);
    });

    testWidgets('hiển thị lỗi validation khi SĐT không hợp lệ', (tester) async {
      await tester.pumpWidget(
        MaterialApp(theme: AppTheme.light(), home: const M201RewardScreen(businessId: '11111111-2222-4333-8444-555555555555')),
      );

      await tester.enterText(find.byType(TextFormField), '123');
      await tester.tap(find.text('Nhận mã ưu đãi'));
      await tester.pump();

      expect(find.textContaining('Số điện thoại không hợp lệ'), findsOneWidget);
    });

    testWidgets('link thiếu/sai businessId hiện cảnh báo và vô hiệu nút nhận mã', (tester) async {
      await tester.pumpWidget(
        MaterialApp(theme: AppTheme.light(), home: const M201RewardScreen(businessId: '')),
      );
      await tester.pump();

      expect(find.textContaining('Liên kết nhận ưu đãi không hợp lệ'), findsWidgets);
      final button = tester.widget<FilledButton>(find.widgetWithText(FilledButton, 'Nhận mã ưu đãi'));
      expect(button.onPressed, isNull);
    });
  });
}
