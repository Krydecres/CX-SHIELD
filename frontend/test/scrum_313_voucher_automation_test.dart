import 'package:cx_shield/core/models/rate_result_model.dart';
import 'package:cx_shield/core/models/reward_offer_model.dart';
import 'package:cx_shield/core/models/survey_init_model.dart';
import 'package:cx_shield/screens/m1_02_google_review_screen.dart';
import 'package:cx_shield/screens/m1_06_thank_you_screen.dart';
import 'package:cx_shield/screens/m2_02_voucher_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:qr_flutter/qr_flutter.dart';

/// SCRUM-313: [E6.2] Kiểm thử tự động (qa-auto) luồng chính M2-02 Nhận & Lưu voucher (Frontend).
/// Story cha: SCRUM-138 (E6.2) | Task code: SCRUM-258.
void main() {
  const surveyData = SurveyInitModel(
    sessionId: 'session-auto-313',
    qrCode: 'MC-B04',
    businessName: 'Maison Coffee & Bistro',
    branchName: 'Chi nhánh Quận 1',
    branchAddress: '123 Đồng Khởi, Q1',
    tableOrAreaCode: 'Bàn 04',
    logoUrl: null,
    primaryColor: '#1E3A8A',
    hotline: '02838221122',
  );

  testWidgets('TC-05: Smoke M2-02 hiển thị QR Code, mã voucher, thông tin quà và sao chép mã', (tester) async {
    String? copiedText;
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger.setMockMethodCallHandler(
      SystemChannels.platform,
      (call) async {
        if (call.method == 'Clipboard.setData') {
          copiedText = (call.arguments as Map)['text'] as String?;
        }
        return null;
      },
    );
    addTearDown(() {
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger.setMockMethodCallHandler(
        SystemChannels.platform,
        null,
      );
    });

    final now = DateTime(2026, 12, 9, 12, 0, 0);
    final offer = RewardOffer(
      rewardId: 'rw-313',
      name: 'Voucher giảm 15% tri ân',
      type: 'DISCOUNT_PERCENT',
      value: 15,
      conditions: 'Áp dụng cho lần quay lại tiếp theo',
      expiresAt: now.add(const Duration(hours: 2, minutes: 15)).toUtc().toIso8601String(),
      voucherCode: 'CXAUTO2345',
    );

    await tester.pumpWidget(
      MaterialApp(
        home: M202VoucherScreen(offer: offer, clock: () => now),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('M2-02: Voucher của bạn'), findsOneWidget);
    expect(find.byType(QrImageView), findsOneWidget);
    expect(find.text('CXAUTO2345'), findsOneWidget);
    expect(find.textContaining('Voucher giảm 15% tri ân'), findsOneWidget);
    expect(find.textContaining('Áp dụng cho lần quay lại tiếp theo'), findsOneWidget);

    final copyBtn = find.text('Sao chép mã voucher');
    await tester.ensureVisible(copyBtn);
    await tester.tap(copyBtn);
    await tester.pumpAndSettle();
    expect(copiedText, 'CXAUTO2345');
    expect(find.text('Đã sao chép mã voucher.'), findsOneWidget);
  });

  testWidgets('TC-06: Automation đồng hồ đếm ngược chạy theo giây và chuyển sang trạng thái hết hạn', (tester) async {
    var current = DateTime(2026, 12, 9, 12, 0, 0);
    final expiresAt = current.add(const Duration(seconds: 3));
    final offer = RewardOffer(
      rewardId: 'rw-timer',
      name: 'Giảm 20.000đ bill',
      type: 'DISCOUNT_AMOUNT',
      value: 20000,
      expiresAt: expiresAt.toUtc().toIso8601String(),
      voucherCode: 'CXTIME9999',
    );

    await tester.pumpWidget(
      MaterialApp(
        home: M202VoucherScreen(offer: offer, clock: () => current),
      ),
    );
    await tester.pump();
    expect(find.textContaining('00:00:03'), findsOneWidget);

    current = current.add(const Duration(seconds: 1));
    await tester.pump(const Duration(seconds: 1));
    expect(find.textContaining('00:00:02'), findsOneWidget);

    current = current.add(const Duration(seconds: 3));
    await tester.pump(const Duration(seconds: 3));
    expect(find.textContaining('hết hạn'), findsOneWidget);
  });

  testWidgets('TC-07: Automation E2E cả M1-02 (5 sao) và M1-06 (2 sao) đều mở M2-02 không bắt đăng Google',
      (tester) async {
    tester.view.physicalSize = const Size(1080, 1920);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    const offer = RewardOffer(
      rewardId: 'rw-equal',
      name: 'Tặng 1 ly trà đào',
      type: 'FREE_ITEM',
      value: 1,
      voucherCode: 'CXEQUAL123',
    );

    // 1. Luồng 5 sao (M1-02) -> bấm mở voucher trực tiếp không cần đăng Google Maps
    await tester.pumpWidget(
      MaterialApp(
        home: M102GoogleReviewScreen(
          surveyData: surveyData,
          rateResult: const RateResultModel(
            responseId: 'resp-5',
            sessionId: 'session-auto-313',
            starRating: 5,
            sentimentGroup: 'POSITIVE',
            targetScreen: 'M1-02',
            allowUrgentCall: false,
            message: 'Cảm ơn bạn đã đánh giá 5 sao',
            hotline: '02838221122',
            googleReviewUrl: 'https://maps.google.com/?cid=123',
            suggestedKeywords: ['Cà phê ngon'],
            rewardAward: offer,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.textContaining('CXEQUAL123'), findsOneWidget);
    final openBtn5 = find.textContaining('Xem mã').evaluate().isNotEmpty
        ? find.textContaining('Xem mã')
        : find.textContaining('voucher');
    await tester.ensureVisible(openBtn5.first);
    await tester.tap(openBtn5.first);
    await tester.pumpAndSettle();
    expect(find.byType(M202VoucherScreen), findsOneWidget);

    // 2. Luồng 2 sao (M1-06) -> nhận cùng ưu đãi và mở M2-02
    await tester.pumpWidget(
      const MaterialApp(
        home: M106ThankYouScreen(
          surveyData: surveyData,
          rateResult: RateResultModel(
            responseId: 'resp-2',
            sessionId: 'session-auto-313',
            starRating: 2,
            sentimentGroup: 'NEGATIVE',
            targetScreen: 'M1-04',
            allowUrgentCall: true,
            message: 'Cảm ơn góp ý của bạn',
            hotline: '02838221122',
            rewardAward: offer,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.textContaining('CXEQUAL123'), findsOneWidget);
    final openBtn2 = find.textContaining('Xem mã').evaluate().isNotEmpty
        ? find.textContaining('Xem mã')
        : find.textContaining('voucher');
    await tester.ensureVisible(openBtn2.first);
    await tester.tap(openBtn2.first);
    await tester.pumpAndSettle();
    expect(find.byType(M202VoucherScreen), findsOneWidget);
  });

  testWidgets('TC-08: Automation biên M2-02 xử lý an toàn khi expiresAt null hoặc sai định dạng', (tester) async {
    const noExpiry = RewardOffer(
      rewardId: 'rw-null',
      name: 'Quà không giới hạn hạn dùng',
      type: 'GIFT',
      value: 1,
      expiresAt: null,
      voucherCode: 'CXNULL1234',
    );
    await tester.pumpWidget(const MaterialApp(home: M202VoucherScreen(offer: noExpiry)));
    await tester.pumpAndSettle();
    expect(find.byType(QrImageView), findsOneWidget);
    expect(find.text('CXNULL1234'), findsOneWidget);

    const invalidExpiry = RewardOffer(
      rewardId: 'rw-bad',
      name: 'Quà hạn dùng sai định dạng',
      type: 'GIFT',
      value: 1,
      expiresAt: 'not-a-valid-iso-date',
      voucherCode: 'CXBAD12345',
    );
    await tester.pumpWidget(const MaterialApp(home: M202VoucherScreen(key: ValueKey('bad-exp'), offer: invalidExpiry)));
    await tester.pumpAndSettle();
    // Da fix SCRUM-551: khi expiresAt sai dinh dang, man hinh an toan khong crash va khoa dung/sao chep ma
    expect(find.byType(M202VoucherScreen), findsOneWidget);
    expect(find.byType(QrImageView), findsNothing);
  });
}
