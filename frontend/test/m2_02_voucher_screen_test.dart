import 'package:cx_shield/core/models/reward_offer_model.dart';
import 'package:cx_shield/screens/m2_02_voucher_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:qr_flutter/qr_flutter.dart';

void main() {
  testWidgets('M2-02 hiển thị QR, mã voucher và đếm ngược tới khi hết hạn', (
    tester,
  ) async {
    var now = DateTime.utc(2026, 12, 6, 20, 0);
    final offer = RewardOffer(
      rewardId: 'reward-1',
      name: 'Voucher cảm ơn',
      type: 'VOUCHER_PERCENT',
      value: 20,
      voucherCode: 'CX-TEST123',
      expiresAt: now.add(const Duration(seconds: 2)).toIso8601String(),
    );

    await tester.pumpWidget(
      MaterialApp(
        home: M202VoucherScreen(offer: offer, clock: () => now),
      ),
    );

    expect(find.text('M2-02: Voucher của bạn'), findsOneWidget);
    expect(find.byType(QrImageView), findsOneWidget);
    expect(find.text('CX-TEST123'), findsOneWidget);
    expect(find.textContaining('Thời gian còn lại:'), findsOneWidget);
    expect(
      find.text(
        'Voucher được cấp khi hoàn tất khảo sát; không cần đăng đánh giá Google.',
      ),
      findsOneWidget,
    );

    now = now.add(const Duration(seconds: 1));
    await tester.pump(const Duration(seconds: 1));
    expect(find.textContaining('00:00:01'), findsOneWidget);

    now = now.add(const Duration(seconds: 1));
    await tester.pump(const Duration(seconds: 1));

    expect(find.text('Voucher đã hết hạn.'), findsOneWidget);
  });

  testWidgets(
    'M2-02 ghi rõ voucher không có hạn khi phần thưởng không cấu hình ngày hết hạn',
    (tester) async {
      const offer = RewardOffer(
        rewardId: 'reward-1',
        name: 'Voucher không hạn',
        type: 'VOUCHER_FREE_ITEM',
        value: 1,
        voucherCode: 'CX-NOEXPIRY',
      );

      await tester.pumpWidget(
        const MaterialApp(home: M202VoucherScreen(offer: offer)),
      );

      expect(find.text('Voucher không có hạn sử dụng.'), findsOneWidget);
      expect(find.byType(QrImageView), findsOneWidget);
    },
  );
}
