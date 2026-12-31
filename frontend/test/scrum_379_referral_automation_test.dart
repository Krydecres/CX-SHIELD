import 'package:cx_shield/core/models/referral_model.dart';
import 'package:cx_shield/core/services/survey_api_service.dart';
import 'package:cx_shield/screens/m2_03_referral_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

class _FakeReferralApi extends SurveyApiService {
  bool failOnce = false;
  int calls = 0;

  @override
  Future<ReferralModel> getOrCreateReferral({required String sessionId}) async {
    calls++;
    if (failOnce && calls == 1) {
      throw Exception('Không thể tải link giới thiệu.');
    }
    return const ReferralModel(
      referralCode: 'REFAUTO234',
      referralUrl: 'https://app.cxshield.vn/s/MC-B04?ref=REFAUTO234',
    );
  }
}

/// SCRUM-379: [E25.1] Kiểm thử tự động (qa-auto) màn M2-03 Link giới thiệu sau khảo sát (Frontend).
/// Story cha: SCRUM-180 | Task code: SCRUM-281.
void main() {
  testWidgets('TC-03: Smoke M2-03 hiển thị link giới thiệu và sao chép vào clipboard kèm snackbar', (tester) async {
    tester.view.physicalSize = const Size(1080, 1920);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    String? copied;
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger.setMockMethodCallHandler(
      SystemChannels.platform,
      (call) async {
        if (call.method == 'Clipboard.setData') {
          copied = (call.arguments as Map)['text'] as String?;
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

    await tester.pumpWidget(
      MaterialApp(
        home: M203ReferralScreen(
          sessionId: 'sess-379',
          businessName: 'Maison Coffee QA',
          apiService: _FakeReferralApi(),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.textContaining('REFAUTO234'), findsWidgets);
    final copyBtn = find.textContaining('Sao chép').first;
    await tester.ensureVisible(copyBtn);
    await tester.tap(copyBtn);
    await tester.pumpAndSettle();

    expect(copied, 'https://app.cxshield.vn/s/MC-B04?ref=REFAUTO234');
    expect(find.text('Đã sao chép link giới thiệu!'), findsOneWidget);
  });

  testWidgets('TC-04: Automation M2-03 hiển thị lỗi và khôi phục thành công khi bấm Thử lại', (tester) async {
    tester.view.physicalSize = const Size(1080, 1920);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final api = _FakeReferralApi()..failOnce = true;
    await tester.pumpWidget(
      MaterialApp(
        home: M203ReferralScreen(
          sessionId: 'sess-379',
          businessName: 'Maison Coffee QA',
          apiService: api,
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Không thể tải link giới thiệu.'), findsOneWidget);
    final retryBtn = find.textContaining('Thử lại').first;
    await tester.tap(retryBtn);
    await tester.pumpAndSettle();

    expect(api.calls, 2);
    expect(find.textContaining('REFAUTO234'), findsWidgets);
  });
}
