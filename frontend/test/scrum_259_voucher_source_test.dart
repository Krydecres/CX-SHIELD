import 'dart:convert';

import 'package:cx_shield/app/router.dart';
import 'package:cx_shield/core/models/rate_result_model.dart';
import 'package:cx_shield/core/models/reward_offer_model.dart';
import 'package:cx_shield/core/models/survey_init_model.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/services/survey_api_service.dart';
import 'package:cx_shield/core/widgets/reward_offer_card.dart';
import 'package:cx_shield/screens/m1_02_google_review_screen.dart';
import 'package:cx_shield/screens/m1_04_feedback_screen.dart';
import 'package:cx_shield/screens/m1_06_thank_you_screen.dart';
import 'package:cx_shield/screens/m2_02_voucher_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:qr_flutter/qr_flutter.dart';

/// SCRUM-259: [E6.2] Kiểm thử mã nguồn màn nhận và lưu voucher (Frontend).
/// Story cha: SCRUM-138 (E6.2) | Task code: SCRUM-258.
void main() {
  const surveyData = SurveyInitModel(
    sessionId: 'session-e62-001',
    qrCode: 'MC-B04',
    businessName: 'Maison Coffee & Bistro',
    branchName: 'Chi nhánh Quận 1',
    branchAddress: '123 Đồng Khởi, Q1',
    tableOrAreaCode: 'Bàn 04',
    logoUrl: null,
    primaryColor: '#1E3A8A',
    hotline: '02838221122',
  );

  // ===========================================================================
  // NHÓM A: LOGIC HIỂN THỊ, ĐẾM NGƯỢC, SAO CHÉP, ĐIỀU HƯỚNG & TÍNH NĂNG LƯU
  // ===========================================================================

  group('SRC-259-01: Hiển thị đầy đủ QR, mã voucher, mô tả theo 4 loại quà & điều kiện', () {
    test('RewardOffer.description sinh đúng mô tả cho cả 4 loại quà và loại fallback', () {
      const percent = RewardOffer(
        rewardId: 'r1',
        name: 'Ưu đãi tháng 12',
        type: 'DISCOUNT_PERCENT',
        value: 20,
        voucherCode: 'CX20PERCENT',
      );
      const freeItem = RewardOffer(
        rewardId: 'r2',
        name: 'Trà đào cam sả',
        type: 'FREE_ITEM',
        value: 1,
        voucherCode: 'CXFREEITEM1',
      );
      const gift = RewardOffer(
        rewardId: 'r3',
        name: 'Ly giữ nhiệt',
        type: 'GIFT',
        value: 2,
        voucherCode: 'CXGIFT0002',
      );
      const amount = RewardOffer(
        rewardId: 'r4',
        name: 'Giảm hóa đơn',
        type: 'DISCOUNT_AMOUNT',
        value: 50000,
        voucherCode: 'CXAMT50000',
      );
      const unknown = RewardOffer(
        rewardId: 'r5',
        name: 'Quà đặc biệt',
        type: 'CUSTOM_TYPE',
        value: 1,
        voucherCode: 'CXCUSTOM01',
      );

      expect(
        percent.description,
        'Voucher giảm 20% cho lần mua tiếp theo: Ưu đãi tháng 12',
      );
      expect(
        freeItem.description,
        'Voucher tặng 1 phần Trà đào cam sả cho lần mua tiếp theo',
      );
      expect(gift.description, 'Quà hiện vật: 2 phần Ly giữ nhiệt');
      expect(
        amount.description,
        'Giảm 50000đ vào hóa đơn hiện tại: Giảm hóa đơn',
      );
      expect(unknown.description, 'Quà đặc biệt');
    });

    testWidgets('M2-02 render đúng QR payload, SelectableText, điều kiện và tuân thủ Google', (
      tester,
    ) async {
      final now = DateTime.utc(2026, 12, 7, 10, 0);
      final offer = RewardOffer(
        rewardId: 'r1',
        name: 'Giảm hóa đơn',
        type: 'DISCOUNT_PERCENT',
        value: 15,
        voucherCode: 'CX-QR-9988',
        conditions: 'Áp dụng hóa đơn từ 100.000đ',
        expiresAt: now.add(const Duration(days: 2, hours: 3)).toIso8601String(),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: M202VoucherScreen(offer: offer, clock: () => now),
        ),
      );

      expect(find.text('M2-02: Voucher của bạn'), findsOneWidget);
      expect(find.text('Quà tri ân của bạn'), findsOneWidget);
      expect(find.text(offer.description), findsOneWidget);

      final qrWidget = tester.widget<QrImageView>(find.byType(QrImageView));
      expect(qrWidget.semanticsLabel, 'Mã QR voucher CX-QR-9988');

      final selectable = tester.widget<SelectableText>(
        find.byType(SelectableText),
      );
      expect(selectable.data, 'CX-QR-9988');

      expect(
        find.text('Điều kiện áp dụng: Áp dụng hóa đơn từ 100.000đ'),
        findsOneWidget,
      );
      expect(
        find.text(
          'Voucher được cấp khi hoàn tất khảo sát; không cần đăng đánh giá Google.',
        ),
        findsOneWidget,
      );
    });

    testWidgets('M2-02 ẩn dòng điều kiện áp dụng khi conditions rỗng/chỉ có khoảng trắng', (
      tester,
    ) async {
      const offer = RewardOffer(
        rewardId: 'r1',
        name: 'Tặng bánh',
        type: 'FREE_ITEM',
        value: 1,
        voucherCode: 'CX-NOCOND1',
        conditions: '   ',
      );

      await tester.pumpWidget(
        const MaterialApp(home: M202VoucherScreen(offer: offer)),
      );

      expect(find.textContaining('Điều kiện áp dụng:'), findsNothing);
    });
  });

  group('SRC-259-02: Đồng hồ đếm ngược định dạng ngày/giờ và vòng đời Timer', () {
    testWidgets('Hiển thị "X ngày HH:mm:ss" khi >= 24h và chuyển sang "HH:mm:ss" khi < 24h', (
      tester,
    ) async {
      var now = DateTime.utc(2026, 12, 7, 10, 0, 0);
      final offer = RewardOffer(
        rewardId: 'r1',
        name: 'Voucher 2 ngày',
        type: 'DISCOUNT_PERCENT',
        value: 10,
        voucherCode: 'CX-2DAYS01',
        expiresAt: now
            .add(const Duration(days: 2, hours: 3, minutes: 4, seconds: 5))
            .toIso8601String(),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: M202VoucherScreen(offer: offer, clock: () => now),
        ),
      );

      expect(find.textContaining('Thời gian còn lại: 2 ngày 03:04:05'), findsOneWidget);

      now = now.add(const Duration(seconds: 1));
      await tester.pump(const Duration(seconds: 1));
      expect(find.textContaining('Thời gian còn lại: 2 ngày 03:04:04'), findsOneWidget);

      // Nhảy sang mốc còn 59 giây -> không còn định dạng "X ngày" trong đếm ngược
      now = now.add(const Duration(days: 2, hours: 3, minutes: 3, seconds: 5));
      await tester.pump(const Duration(seconds: 1));
      expect(find.textContaining('Thời gian còn lại: 00:00:59'), findsOneWidget);
      expect(find.textContaining('ngày 00:00:59'), findsNothing);

      // Gỡ widget trước khi hết hạn -> không gây lỗi pending Timer leak
      await tester.pumpWidget(const MaterialApp(home: SizedBox.shrink()));
      await tester.pump(const Duration(seconds: 2));
    });

    testWidgets('Đếm ngược chạm 0 chuyển sang "Voucher đã hết hạn." và tự hủy Timer', (
      tester,
    ) async {
      var now = DateTime.utc(2026, 12, 7, 10, 0, 0);
      final offer = RewardOffer(
        rewardId: 'r1',
        name: 'Voucher ngắn hạn',
        type: 'GIFT',
        value: 1,
        voucherCode: 'CX-EXPIRE1',
        expiresAt: now.add(const Duration(seconds: 2)).toIso8601String(),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: M202VoucherScreen(offer: offer, clock: () => now),
        ),
      );

      expect(find.textContaining('00:00:02'), findsOneWidget);

      now = now.add(const Duration(seconds: 2));
      await tester.pump(const Duration(seconds: 1));
      expect(find.text('Voucher đã hết hạn.'), findsOneWidget);

      // Chờ thêm 5 giây xác nhận không có exception hoặc timer sống sót
      await tester.pump(const Duration(seconds: 5));
      expect(find.text('Voucher đã hết hạn.'), findsOneWidget);
    });
  });

  testWidgets('SRC-259-03: Bấm "Sao chép mã voucher" ghi đúng mã vào Clipboard và hiện SnackBar', (
    tester,
  ) async {
    String? copiedText;
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(SystemChannels.platform, (call) async {
      if (call.method == 'Clipboard.setData') {
        copiedText = (call.arguments as Map)['text'] as String?;
      }
      return null;
    });
    addTearDown(() {
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(SystemChannels.platform, null);
    });

    const offer = RewardOffer(
      rewardId: 'r1',
      name: 'Voucher test copy',
      type: 'DISCOUNT_PERCENT',
      value: 10,
      voucherCode: 'CX-COPY-77',
    );

    await tester.pumpWidget(
      const MaterialApp(home: M202VoucherScreen(offer: offer)),
    );

    final copyBtn = find.text('Sao chép mã voucher');
    await tester.ensureVisible(copyBtn);
    await tester.tap(copyBtn);
    await tester.pumpAndSettle();

    expect(copiedText, 'CX-COPY-77');
    expect(find.text('Đã sao chép mã voucher.'), findsOneWidget);
  });

  group('SRC-259-04: Điều hướng mở M2-02 từ M1-02 (4-5 sao), M1-04 (1-3 sao) và M1-06', () {
    const offer = RewardOffer(
      rewardId: 'reward-e62',
      name: 'Voucher cảm ơn',
      type: 'DISCOUNT_PERCENT',
      value: 20,
      voucherCode: 'CX-FLOW-20',
    );

    testWidgets('Từ M1-02 (5 sao) bấm "Mở voucher (M2-02)" mở đúng M202VoucherScreen', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(800, 1400);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      const rate5 = RateResultModel(
        responseId: 'resp-5',
        sessionId: 'session-e62-001',
        starRating: 5,
        sentimentGroup: 'SATISFIED',
        targetScreen: 'M1-02',
        allowUrgentCall: false,
        message: 'Cảm ơn bạn!',
        hotline: '02838221122',
        rewardAward: offer,
      );

      await tester.pumpWidget(
        const MaterialApp(
          home: M102GoogleReviewScreen(
            surveyData: surveyData,
            rateResult: rate5,
          ),
        ),
      );
      await tester.pumpAndSettle();

      final btn = find.text('Mở voucher (M2-02)');
      await tester.ensureVisible(btn);
      await tester.tap(btn);
      await tester.pumpAndSettle();

      expect(find.byType(M202VoucherScreen), findsOneWidget);
      expect(find.text('CX-FLOW-20'), findsOneWidget);
    });

    testWidgets('Từ M1-04 (2 sao) bấm "Mở voucher (M2-02)" mở đúng M202VoucherScreen ngay không cần gửi form', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(800, 1600);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      const rate2 = RateResultModel(
        responseId: 'resp-2',
        sessionId: 'session-e62-001',
        starRating: 2,
        sentimentGroup: 'UNSATISFIED',
        targetScreen: 'M1-04',
        allowUrgentCall: false,
        message: 'Rất tiếc!',
        hotline: '02838221122',
        rewardAward: offer,
      );

      final mockApi = SurveyApiService(
        client: MockClient((_) async => http.Response(jsonEncode({'success': true, 'data': []}), 200)),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: M104FeedbackScreen(
            surveyData: surveyData,
            rateResult: rate2,
            apiService: mockApi,
          ),
        ),
      );
      await tester.pumpAndSettle();

      final btn = find.text('Mở voucher (M2-02)');
      await tester.ensureVisible(btn);
      await tester.tap(btn);
      await tester.pumpAndSettle();

      expect(find.byType(M202VoucherScreen), findsOneWidget);
      expect(find.text('CX-FLOW-20'), findsOneWidget);
    });

    testWidgets('Từ M1-06 (Màn cảm ơn) bấm "Mở voucher (M2-02)" mở đúng M202VoucherScreen', (
      tester,
    ) async {
      const rate3 = RateResultModel(
        responseId: 'resp-3',
        sessionId: 'session-e62-001',
        starRating: 3,
        sentimentGroup: 'UNSATISFIED',
        targetScreen: 'M1-04',
        allowUrgentCall: false,
        message: 'Cảm ơn góp ý',
        hotline: '02838221122',
        rewardAward: offer,
      );

      await tester.pumpWidget(
        const MaterialApp(
          home: M106ThankYouScreen(surveyData: surveyData, rateResult: rate3),
        ),
      );

      final btn = find.text('Mở voucher (M2-02)');
      await tester.ensureVisible(btn);
      await tester.tap(btn);
      await tester.pumpAndSettle();

      expect(find.byType(M202VoucherScreen), findsOneWidget);
      expect(find.text('CX-FLOW-20'), findsOneWidget);
    });
  });

  group('SRC-259-05 [BUG-SCRUM259-04]: Thiếu tính năng lưu voucher (tải ảnh/lưu máy) và thiếu route khôi phục khi reload', () {
    testWidgets('M2-02 chỉ có nút sao chép mã, không có bất kỳ nút Lưu/Tải ảnh voucher nào', (
      tester,
    ) async {
      const offer = RewardOffer(
        rewardId: 'r1',
        name: 'Voucher tri ân',
        type: 'DISCOUNT_PERCENT',
        value: 20,
        voucherCode: 'CX-NOSAVE1',
      );

      await tester.pumpWidget(
        const MaterialApp(home: M202VoucherScreen(offer: offer)),
      );

      // Xác nhận bằng chứng gap: chỉ có 1 nút OutlinedButton ("Sao chép mã voucher"),
      // không có nút "Lưu", "Tải", hay icon download/save
      expect(find.text('Sao chép mã voucher'), findsOneWidget);
      expect(find.textContaining('Lưu'), findsNothing);
      expect(find.textContaining('Tải'), findsNothing);
      expect(find.byIcon(Icons.download_rounded), findsNothing);
      expect(find.byIcon(Icons.save_alt_rounded), findsNothing);
    });

    test('GoRouter không hỗ trợ route công khai cho /voucher hay /m2-02 (chỉ cho phép /survey và /s/)', () {
      // Xác nhận bằng chứng gap: sessionRedirect đẩy người chưa đăng nhập khỏi /voucher về /login
      expect(
        sessionRedirect(SessionStatus.signedOut, false, Uri.parse('/voucher/CX-NOSAVE1')),
        '/login',
      );
      expect(
        sessionRedirect(SessionStatus.signedOut, false, Uri.parse('/m2-02')),
        '/login',
      );
    });
  });

  // ===========================================================================
  // NHÓM D: KIỂM TRA DỮ LIỆU ĐẦU VÀO & XỬ LÝ LỖI
  // ===========================================================================

  testWidgets('SRC-259-16: M2-02 xử lý expiresAt null (không có hạn) hiển thị rõ và không tạo Timer', (
    tester,
  ) async {
    const offer = RewardOffer(
      rewardId: 'r1',
      name: 'Voucher vĩnh viễn',
      type: 'FREE_ITEM',
      value: 1,
      voucherCode: 'CX-FOREVER',
      expiresAt: null,
    );

    await tester.pumpWidget(
      const MaterialApp(home: M202VoucherScreen(offer: offer)),
    );

    expect(find.text('Voucher không có hạn sử dụng.'), findsOneWidget);
    await tester.pump(const Duration(seconds: 5));
    expect(find.text('Voucher không có hạn sử dụng.'), findsOneWidget);
  });

  group('SRC-259-17 [BUG-SCRUM259-05]: Lỗi xử lý biên trên M2-02 (mã rỗng, hết hạn vẫn cho copy, sai định dạng ngày dùng màu thường)', () {
    testWidgets('voucherCode rỗng vẫn render QR và cho phép sao chép chuỗi rỗng báo thành công', (
      tester,
    ) async {
      String? copiedText;
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(SystemChannels.platform, (call) async {
        if (call.method == 'Clipboard.setData') {
          copiedText = (call.arguments as Map)['text'] as String?;
        }
        return null;
      });
      addTearDown(() {
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
            .setMockMethodCallHandler(SystemChannels.platform, null);
      });

      const emptyCodeOffer = RewardOffer(
        rewardId: 'r1',
        name: 'Voucher lỗi mã rỗng',
        type: 'GIFT',
        value: 1,
        voucherCode: '',
      );

      await tester.pumpWidget(
        const MaterialApp(home: M202VoucherScreen(offer: emptyCodeOffer)),
      );

      // Bằng chứng bug: không chặn QR và nút copy khi voucherCode rỗng
      expect(find.byType(QrImageView), findsOneWidget);
      final copyBtn = find.text('Sao chép mã voucher');
      await tester.ensureVisible(copyBtn);
      await tester.tap(copyBtn);
      await tester.pumpAndSettle();
      expect(copiedText, '');
      expect(find.text('Đã sao chép mã voucher.'), findsOneWidget);
    });

    testWidgets('Voucher đã hết hạn vẫn cho bấm Sao chép mã và vẫn hiển thị QrImageView', (
      tester,
    ) async {
      final now = DateTime.utc(2026, 12, 7, 12, 0);
      final expiredOffer = RewardOffer(
        rewardId: 'r1',
        name: 'Voucher quá hạn',
        type: 'DISCOUNT_PERCENT',
        value: 20,
        voucherCode: 'CX-EXPIRED',
        expiresAt: now.subtract(const Duration(hours: 1)).toIso8601String(),
      );

      await tester.pumpWidget(
        MaterialApp(
          home: M202VoucherScreen(offer: expiredOffer, clock: () => now),
        ),
      );

      expect(find.text('Voucher đã hết hạn.'), findsOneWidget);
      // Bằng chứng bug: QR vẫn hiển thị đầy đủ và nút sao chép vẫn bật (onPressed != null)
      expect(find.byType(QrImageView), findsOneWidget);
      final copyButton = tester.widget<OutlinedButton>(
        find.byWidgetPredicate((w) => w is OutlinedButton),
      );
      expect(copyButton.onPressed, isNotNull);
    });

    testWidgets('expiresAt sai định dạng hiển thị đúng cảnh báo nhưng tô nền vàng thường thay vì đỏ lỗi', (
      tester,
    ) async {
      const invalidExpiryOffer = RewardOffer(
        rewardId: 'r1',
        name: 'Voucher sai ngày',
        type: 'DISCOUNT_PERCENT',
        value: 10,
        voucherCode: 'CX-BADDATE',
        expiresAt: 'invalid-iso-date',
      );

      await tester.pumpWidget(
        const MaterialApp(home: M202VoucherScreen(offer: invalidExpiryOffer)),
      );

      final msgFinder = find.text('Không đọc được hạn sử dụng của voucher.');
      expect(msgFinder, findsOneWidget);

      // Bằng chứng bug: Text dùng màu vàng nâu (0xFF92400E) thay vì màu đỏ lỗi (0xFFB91C1C)
      final textWidget = tester.widget<Text>(msgFinder);
      expect(textWidget.style?.color, const Color(0xFF92400E));
    });
  });

  group('SRC-259-18 [BUG-SCRUM259-05]: Parse JSON RewardOffer.fromJson thiếu null-safety gây crash/fallback cục bộ', () {
    test('RewardOffer.fromJson ném TypeError khi value là null hoặc thiếu voucherCode', () {
      expect(
        () => RewardOffer.fromJson({
          'rewardId': 'r1',
          'name': 'Voucher',
          'type': 'DISCOUNT_PERCENT',
          'value': null,
          'voucherCode': 'CX123',
        }),
        throwsA(isA<TypeError>()),
      );

      expect(
        () => RewardOffer.fromJson({
          'rewardId': 'r1',
          'name': 'Voucher',
          'type': 'DISCOUNT_PERCENT',
          'value': 10,
        }),
        throwsA(isA<TypeError>()),
      );
    });

    test('SurveyApiService.submitRating rớt sang local fallback khi rewardAward JSON bị thiếu trường', () async {
      final mockApi = SurveyApiService(
        client: MockClient((request) async {
          return http.Response(
            jsonEncode({
              'success': true,
              'data': {
                'responseId': 'real-resp-001',
                'sessionId': 'session-e62-001',
                'starRating': 5,
                'sentimentGroup': 'SATISFIED',
                'targetScreen': 'M1-02',
                'rewardAward': {
                  'rewardId': 'r1',
                  'name': 'Voucher lỗi',
                  'type': 'GIFT',
                  'value': null,
                  'voucherCode': 'CX123',
                },
              },
            }),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }),
      );

      final result = await mockApi.submitRating(
        sessionId: 'session-e62-001',
        starRating: 5,
      );

      // Bằng chứng bug: do TypeError bị nuốt bởi catch (_), client mất luôn real-resp-001 và voucher
      expect(result.responseId, startsWith('local-'));
      expect(result.rewardAward, isNull);
    });
  });

  group('SRC-259-19: RewardOfferCard hiển thị đúng định dạng ngày/điều kiện và ẩn sạch khi rewardAward=null', () {
    testWidgets('RewardOfferCard định dạng ngày dd/MM/yyyy và hiển thị điều kiện', (
      tester,
    ) async {
      const offer = RewardOffer(
        rewardId: 'r1',
        name: 'Cà phê muối',
        type: 'FREE_ITEM',
        value: 1,
        voucherCode: 'CX-CARD-01',
        conditions: 'Chỉ dùng tại quán',
        expiresAt: '2027-01-05T12:00:00Z',
      );

      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: RewardOfferCard(offer: offer, onViewVoucher: () {}),
          ),
        ),
      );

      expect(find.text('Quà tri ân đã được cấp'), findsOneWidget);
      expect(find.text('Mã quà: CX-CARD-01'), findsOneWidget);
      expect(find.text('Điều kiện: Chỉ dùng tại quán'), findsOneWidget);
      expect(find.text('Hạn dùng: 05/01/2027'), findsOneWidget);
      expect(find.text('Mở voucher (M2-02)'), findsOneWidget);
    });

    testWidgets('M1-02 và M1-06 không hiển thị RewardOfferCard khi rewardAward là null', (
      tester,
    ) async {
      const noRewardRate = RateResultModel(
        responseId: 'resp-no-reward',
        sessionId: 'session-e62-001',
        starRating: 5,
        sentimentGroup: 'SATISFIED',
        targetScreen: 'M1-02',
        allowUrgentCall: false,
        message: 'Cảm ơn',
        hotline: '02838221122',
        rewardAward: null,
      );

      await tester.pumpWidget(
        const MaterialApp(
          home: M102GoogleReviewScreen(
            surveyData: surveyData,
            rateResult: noRewardRate,
          ),
        ),
      );
      expect(find.byType(RewardOfferCard), findsNothing);
      expect(find.text('Mở voucher (M2-02)'), findsNothing);

      await tester.pumpWidget(
        const MaterialApp(
          home: M106ThankYouScreen(
            surveyData: surveyData,
            rateResult: noRewardRate,
          ),
        ),
      );
      expect(find.byType(RewardOfferCard), findsNothing);
      expect(find.text('Mở voucher (M2-02)'), findsNothing);
    });
  });
}
