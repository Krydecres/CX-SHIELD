import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d5_04_ai_digest/ai_digest_models.dart';
import 'package:cx_shield/features/d5_04_ai_digest/ai_digest_page.dart';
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

SessionController _session(MockClient client, {String role = 'OWNER'}) {
  final session = SessionController(
    api: ApiClient(baseUrl: 'http://api.test', accessToken: () => 'jwt', httpClient: client),
    auth: _FakeAuth(),
  );
  session.status = SessionStatus.ready;
  session.me = Me(
    userId: 'u-1',
    email: 'owner@example.com',
    onboarded: true,
    memberships: [
      Membership(
        id: 'm-1',
        role: role,
        business: const Business(id: 'b-1', brandName: 'Phở Demo', displayName: 'Phở Demo'),
      ),
    ],
  );
  session.selectedBranch = const Branch(id: 'br-1', businessId: 'b-1', code: 'CN01', name: 'Chi nhánh Q1');
  return session;
}

http.Response _json(Object? body, [int status = 200]) => http.Response.bytes(
      utf8.encode(body == null ? '' : jsonEncode(body)),
      status,
      headers: {'content-type': 'application/json; charset=utf-8'},
    );

Widget _wrap(Widget child) => MaterialApp(theme: AppTheme.light(), home: Scaffold(body: child));

void _bigViewport(WidgetTester tester) {
  tester.view.physicalSize = const Size(1500, 2600);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(() => tester.view.resetPhysicalSize());
}

const _base = '/api/v1/businesses/b-1/ai/digests';

Map<String, dynamic> _digest(String id, {bool sent = false}) => {
      'id': id,
      'period': '2026-W50',
      'summary': 'Tuần tốt, hài lòng tăng.',
      'text': '📊 Bản tin tuần 07/12/2026 – 13/12/2026\nTỔNG QUAN\n• Lượt quét QR: 200',
      'sentAt': sent ? '2026-12-14T01:00:00Z' : null,
      'createdAt': '2026-12-14T01:00:00Z',
    };

void main() {
  late List<http.Request> requests;
  Map<String, dynamic>? saved;
  late bool aiConfigured;

  MockClient client() => MockClient((request) async {
        requests.add(request);
        final path = request.url.path;
        if (path == '$_base/settings' && request.method == 'GET') {
          return _json({
            'enabled': false,
            'frequency': 'WEEKLY',
            'sendDayTime': 'MON 08:00',
            'channels': ['EMAIL'],
            'sections': ['OVERVIEW', 'BRANCHES', 'COMPLAINTS', 'TOPICS', 'RECOMMENDATIONS'],
            'extraRecipients': [],
            'lastSentPeriod': null,
            'lastError': null,
            'aiConfigured': aiConfigured,
            'emailConfigured': false,
          });
        }
        if (path == '$_base/settings' && request.method == 'PUT') {
          saved = jsonDecode(request.body) as Map<String, dynamic>;
          return _json({...saved!, 'sendDayTime': saved!['sendDayTime']});
        }
        if (path == _base && request.method == 'GET') return _json([_digest('d-1')]);
        if (path == _base && request.method == 'POST') {
          if (!aiConfigured) {
            return _json({'code': 'AI_NOT_CONFIGURED', 'message': 'Chưa cấu hình khoá AI (ANTHROPIC_API_KEY)'}, 503);
          }
          final send = request.url.queryParameters['send'] == 'true';
          return _json({
            'digest': _digest('d-2', sent: send),
            'deliveries': send
                ? [
                    {'channel': 'EMAIL', 'recipient': '2 người nhận', 'sent': false, 'error': 'Chưa cấu hình máy chủ email'},
                    {'channel': 'TELEGRAM', 'recipient': 'Nhóm ***', 'sent': true, 'error': null},
                  ]
                : [],
          });
        }
        if (path == '$_base/d-1/send') {
          return _json({
            'digest': _digest('d-1', sent: true),
            'deliveries': [
              {'channel': 'EMAIL', 'recipient': 'o***@example.com', 'sent': true, 'error': null},
            ],
          });
        }
        return _json({'message': 'not found'}, 404);
      });

  setUp(() {
    requests = [];
    saved = null;
    aiConfigured = true;
  });

  testWidgets('lưu cấu hình hằng tháng, kênh Telegram và email thêm', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(AiDigestPage(session: _session(client()))));
    await tester.pumpAndSettle();

    expect(find.textContaining('MAIL_HOST'), findsOneWidget);
    await tester.tap(find.text('Tự động gửi bản tin'));
    await tester.tap(find.text('Hằng tháng'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Telegram'));
    await tester.enterText(find.byKey(const Key('digest-emails')), 'ql@example.com, kt@example.com');
    await tester.enterText(find.byKey(const Key('digest-time')), '07:30');
    await tester.tap(find.byKey(const Key('digest-save')));
    await tester.pumpAndSettle();

    expect(saved!['enabled'], true);
    expect(saved!['frequency'], 'MONTHLY');
    expect(saved!['sendDayTime'], '1 07:30');
    expect(saved!['channels'], ['EMAIL', 'TELEGRAM']);
    expect(saved!['extraRecipients'], ['ql@example.com', 'kt@example.com']);
    expect(find.text('Đã lưu cấu hình bản tin.'), findsOneWidget);
  });

  testWidgets('tạo và gửi ngay hiện kết quả từng kênh; xem nội dung bản tin', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(AiDigestPage(session: _session(client()))));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const Key('digest-send-now')));
    await tester.pumpAndSettle();
    expect(find.textContaining('Đã tạo bản tin 2026-W50. Đã gửi 1/2. EMAIL: Chưa cấu hình máy chủ email'), findsOneWidget);

    await tester.tap(find.text('2026-W50 · Tuần tốt, hài lòng tăng.'));
    await tester.pumpAndSettle();
    expect(find.textContaining('Lượt quét QR: 200'), findsOneWidget);

    await tester.tap(find.text('Gửi'));
    await tester.pumpAndSettle();
    expect(find.text('Bản tin 2026-W50: Đã gửi 1/1.'), findsOneWidget);
  });

  testWidgets('chưa có khoá AI: cảnh báo và báo lỗi khi tạo', (tester) async {
    aiConfigured = false;
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(AiDigestPage(session: _session(client()))));
    await tester.pumpAndSettle();

    expect(find.textContaining('chưa có khoá AI'), findsOneWidget);
    await tester.tap(find.byKey(const Key('digest-preview')));
    await tester.pumpAndSettle();
    expect(find.textContaining('Chưa cấu hình khoá AI'), findsOneWidget);
  });

  testWidgets('quản lý chi nhánh không xem được, không gọi API', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(AiDigestPage(session: _session(client(), role: 'BRANCH_MANAGER'))));
    await tester.pumpAndSettle();

    expect(find.textContaining('Chỉ Chủ cơ sở'), findsOneWidget);
    expect(requests, isEmpty);
  });

  test('DigestSettings tách ngày giờ', () {
    final s = DigestSettings.fromJson({'frequency': 'MONTHLY', 'sendDayTime': '15 09:00'});
    expect(s.dayAndTime, ('15', '09:00'));
    expect(describeDeliveries(const []), '');
  });
}
