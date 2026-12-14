import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/e35_1_mobile_app/mobile_nav_bar.dart';
import 'package:cx_shield/features/e35_1_mobile_app/push_device_api.dart';
import 'package:cx_shield/features/e35_1_mobile_app/push_device_registrar.dart';
import 'package:cx_shield/features/e35_1_mobile_app/review_inbox_api.dart';
import 'package:cx_shield/features/e35_1_mobile_app/review_inbox_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => events.stream;
}

/// Ghi lại lần đăng ký thiết bị, không gọi mạng.
class _RecordingPushDeviceApi extends PushDeviceApi {
  _RecordingPushDeviceApi()
    : super(ApiClient(httpClient: MockClient((_) async => http.Response('{}', 200))));

  int calls = 0;
  String? lastPushToken;

  @override
  Future<PushDevice> register({
    required String deviceId,
    required String platform,
    String? appVersion,
    String? pushToken,
  }) async {
    calls++;
    lastPushToken = pushToken;
    return PushDevice(
      id: 'device-1',
      deviceId: deviceId,
      platform: platform,
      appVersion: appVersion,
      hasPushToken: pushToken != null,
    );
  }
}

void main() {
  const me = {
    'userId': 'u1',
    'email': 'chu@example.com',
    'onboarded': true,
    'memberships': [
      {
        'membershipId': 'm1',
        'role': 'OWNER',
        'business': {'id': 'biz', 'brandName': 'Maison'},
      },
    ],
  };

  SessionController sessionWith(List<http.Request> log, Map<String, Object> routes) {
    final client = MockClient((request) async {
      log.add(request);
      final body = routes[request.url.path];
      return http.Response.bytes(
        utf8.encode(jsonEncode(body ?? {'message': 'x'})),
        body == null ? 404 : 200,
      );
    });
    final session = SessionController(
      api: ApiClient(baseUrl: 'http://api.test', accessToken: () => 'token', httpClient: client),
      auth: FakeAuth(),
    );
    session.applyProfileForTesting(
      Me.fromJson(me),
      loadedBranches: const [
        Branch(id: 'c1', businessId: 'biz', code: 'CN01', name: 'Quận 1'),
      ],
    );
    return session;
  }

  Widget wrap(Widget child) => MaterialApp(
    theme: AppTheme.light(),
    home: Scaffold(body: child),
  );

  group('mobileNavIndexFor', () {
    test('chọn đúng tab theo đường dẫn', () {
      expect(mobileNavIndexFor('/today'), 0);
      expect(mobileNavIndexFor('/complaints'), 1);
      expect(mobileNavIndexFor('/complaints/f1'), 1);
      expect(mobileNavIndexFor('/reviews'), 2);
      expect(mobileNavIndexFor('/dashboard'), -1);
    });
  });

  testWidgets('cờ google_review_inbox tắt thì ẩn tab Đánh giá', (tester) async {
    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(
          bottomNavigationBar: MobileNavBar(
            location: '/today',
            onSelect: (_) {},
            hiddenPaths: const {'/reviews'},
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Hôm nay'), findsOneWidget);
    expect(find.text('Khiếu nại'), findsOneWidget);
    expect(find.text('Đánh giá'), findsNothing);
  });

  group('PushDeviceRegistrar', () {
    test('mã cài đặt là UUID v4 và ổn định theo từng lần sinh', () {
      final first = PushDeviceRegistrar.newInstallId();
      final second = PushDeviceRegistrar.newInstallId();

      expect(first, matches(RegExp(r'^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$')));
      expect(first, isNot(second));
    });

    test('đăng ký sau khi đăng nhập phải lấy lại token FCM đã có', () async {
      // Token FCM được lấy lúc mở app, khi người dùng chưa đăng nhập, nên lần gọi
      // API đầu tiên thất bại. Nếu đăng ký sau đăng nhập mà không hỏi lại token
      // thì push_devices.push_token sẽ rỗng vĩnh viễn và không có thông báo nào tới.
      SharedPreferences.setMockInitialValues({});
      final api = _RecordingPushDeviceApi();
      final registrar = PushDeviceRegistrar(api);
      registrar.tokenProvider = () async => 'fcm-token-da-co';

      await registrar.registerCurrentDevice();

      expect(api.lastPushToken, 'fcm-token-da-co');
    });

    test('không có token thì vẫn đăng ký thiết bị, chỉ là chưa nhận được đẩy', () async {
      SharedPreferences.setMockInitialValues({});
      final api = _RecordingPushDeviceApi();
      final registrar = PushDeviceRegistrar(api);
      registrar.tokenProvider = () async => null;

      await registrar.registerCurrentDevice();

      expect(api.calls, 1);
      expect(api.lastPushToken, isNull);
    });
  });

  group('ReviewInbox', () {
    test('đếm số đánh giá chờ trả lời', () {
      final inbox = ReviewInbox.fromJson({
        'available': true,
        'total': 2,
        'items': [
          {'id': 'r1', 'author': 'Lan', 'rating': 2, 'content': 'Chậm', 'replied': false},
          {'id': 'r2', 'author': 'Minh', 'rating': 5, 'content': 'Ngon', 'replied': true},
        ],
      });

      expect(inbox.available, isTrue);
      expect(inbox.waitingCount, 1);
    });
  });

  group('ReviewInboxPage', () {
    testWidgets('báo chưa kết nối khi E12.1 chưa triển khai', (tester) async {
      final log = <http.Request>[];
      final session = sessionWith(log, {
        '/api/v1/reviews': {
          'success': true,
          'data': {'available': false, 'total': 0, 'items': <Object>[]},
        },
      });

      await tester.pumpWidget(wrap(ReviewInboxPage(session: session)));
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(find.textContaining('chưa được kết nối'), findsOneWidget);
    });

    testWidgets('hiển thị đánh giá và gửi trả lời', (tester) async {
      final log = <http.Request>[];
      final session = sessionWith(log, {
        '/api/v1/reviews': {
          'success': true,
          'data': {
            'available': true,
            'total': 1,
            'items': [
              {
                'id': 'r1',
                'author': 'Lan',
                'rating': 2,
                'content': 'Phục vụ chậm',
                'replied': false,
                'reviewTime': '2026-12-07T09:00:00Z',
              },
            ],
          },
        },
        '/api/v1/reviews/templates': {
          'success': true,
          'data': [
            {'id': 't1', 'content': 'Cảm ơn bạn đã góp ý, chúng tôi sẽ cải thiện.'},
          ],
        },
        '/api/v1/reviews/r1/reply': {
          'success': true,
          'data': {'id': 'r1', 'author': 'Lan', 'rating': 2, 'content': 'Phục vụ chậm', 'replied': true},
        },
      });

      await tester.pumpWidget(wrap(ReviewInboxPage(session: session)));
      await tester.pumpAndSettle();

      expect(find.text('Lan'), findsOneWidget);
      expect(find.text('Phục vụ chậm'), findsOneWidget);

      await tester.tap(find.text('Trả lời'));
      await tester.pumpAndSettle();

      await tester.enterText(find.byType(TextField), 'Cảm ơn bạn đã góp ý.');
      await tester.tap(find.text('Gửi trả lời'));
      await tester.pumpAndSettle();

      final posted = log.where((request) => request.method == 'POST').toList();
      expect(posted, hasLength(1));
      expect(posted.first.url.path, '/api/v1/reviews/r1/reply');
      expect(posted.first.body, contains('Cảm ơn bạn đã góp ý.'));
    });
  });
}
