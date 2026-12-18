import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d4_08_auto_reply_rules/auto_reply_rules_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final _events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => _events.stream;
}

void main() {
  testWidgets('SCRUM-292 (E12.3): D4-08 configures 5-star auto-reply rule, validates delay, saves and runs dry-run', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1200, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    Map<String, dynamic>? savedPayload;
    final client = MockClient((request) async {
      if (request.method == 'GET' && request.url.path.endsWith('/auto-reply-rules')) {
        return http.Response.bytes(
          utf8.encode(jsonEncode({
            'success': true,
            'data': {
              'id': 'rule-1',
              'businessId': 'biz-1',
              'branchId': 'br-1',
              'enabled': false,
              'targetRating': 5,
              'ratingOnly': true,
              'minDelayMinutes': 15,
              'maxDelayMinutes': 30,
              'templateIds': [],
            },
          })),
          200,
        );
      }
      if (request.method == 'GET' && request.url.path.endsWith('/auto-reply-rules/templates')) {
        return http.Response.bytes(
          utf8.encode(jsonEncode({
            'success': true,
            'data': [
              {'id': 'tpl-1', 'content': 'Cảm ơn bạn đã đánh giá 5 sao!', 'usage': 'THANK_YOU'},
              {'id': 'tpl-2', 'content': 'Hẹn sớm gặp lại bạn!', 'usage': 'THANK_YOU'},
            ],
          })),
          200,
        );
      }
      if (request.method == 'PUT' && request.url.path.endsWith('/auto-reply-rules')) {
        savedPayload = jsonDecode(request.body) as Map<String, dynamic>;
        return http.Response.bytes(utf8.encode(jsonEncode({'success': true, 'data': savedPayload})), 200);
      }
      if (request.method == 'POST' && request.url.path.endsWith('/auto-reply-rules/run')) {
        return http.Response.bytes(
          utf8.encode(jsonEncode({
            'success': true,
            'data': {
              'scanned': 3,
              'eligible': 1,
              'scheduled': 0,
              'replied': 1,
              'items': [
                {
                  'reviewId': 'rev-1',
                  'reviewerName': 'Khách A',
                  'chosenReply': 'Cảm ơn bạn đã đánh giá 5 sao!',
                  'delayMinutes': 22,
                  'status': 'READY_TO_SEND',
                },
              ],
            },
          })),
          200,
        );
      }
      return http.Response('{}', 404);
    });

    final session = SessionController(
      api: ApiClient(baseUrl: 'http://api', accessToken: () => 'token', httpClient: client),
      auth: _FakeAuth(),
    );
    session.me = Me.fromJson({
      'userId': 'u1',
      'onboarded': true,
      'memberships': [
        {
          'membershipId': 'm1',
          'role': 'OWNER',
          'business': {'id': 'biz-1', 'brandName': 'Maison'},
        },
      ],
    });
    session.branches = const [Branch(id: 'br-1', businessId: 'biz-1', code: 'CN01', name: 'Quận 1')];
    session.selectedBranch = session.branches.first;
    session.status = SessionStatus.ready;

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(body: AutoReplyRulesPage(session: session)),
      ),
    );
    await tester.pumpAndSettle();

    // Bật quy tắc nhưng chưa chọn mẫu -> báo lỗi
    await tester.tap(find.byKey(const Key('auto-reply-enabled-switch')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('auto-reply-save-button')));
    await tester.pumpAndSettle();
    expect(find.textContaining('chọn ít nhất 1 kịch bản mẫu'), findsOneWidget);
    expect(savedPayload, isNull);

    // Chọn 2 mẫu cảm ơn và lưu
    await tester.tap(find.byKey(const Key('auto-reply-tpl-tpl-1')));
    await tester.tap(find.byKey(const Key('auto-reply-tpl-tpl-2')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('auto-reply-save-button')));
    await tester.pumpAndSettle();

    expect(savedPayload, isNotNull);
    expect(savedPayload!['enabled'], isTrue);
    expect(savedPayload!['minDelayMinutes'], 15);
    expect(savedPayload!['maxDelayMinutes'], 30);

    // Chạy kiểm tra thử (dry-run)
    await tester.tap(find.byKey(const Key('auto-reply-dryrun-button')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('auto-reply-run-preview')), findsOneWidget);
    expect(find.textContaining('Khách A'), findsOneWidget);
  });
}
