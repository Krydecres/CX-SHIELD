import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d5_03_ai_feedback/ai_feedback_models.dart';
import 'package:cx_shield/features/d5_03_ai_feedback/ai_feedback_page.dart';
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

const _base = '/api/v1/businesses/b-1/ai';

void main() {
  late List<http.Request> requests;
  late bool configured;
  late bool analyzed;

  MockClient client() => MockClient((request) async {
        requests.add(request);
        final path = request.url.path;
        if (path == '$_base/feedback-topics') {
          return _json({
            'negativeCount': 5,
            'labeledCount': analyzed ? 5 : 2,
            'unlabeledCount': analyzed ? 0 : 3,
            'aiConfigured': configured,
            'aiModel': 'claude-opus-5-5',
            'topics': [
              {'id': 't-1', 'name': 'Phục vụ chậm', 'active': true, 'count': 4, 'oneStar': 1, 'share': 80.0, 'previousCount': 2, 'change': 100.0},
              {'id': 't-2', 'name': 'Vệ sinh', 'active': true, 'count': 1, 'oneStar': 0, 'share': 20.0, 'previousCount': 0, 'change': null},
            ],
          });
        }
        if (path == '$_base/topics' && request.method == 'GET') {
          return _json([
            {'id': 't-1', 'name': 'Phục vụ chậm', 'active': true},
            {'id': 't-2', 'name': 'Vệ sinh', 'active': true},
          ]);
        }
        if (path == '$_base/feedback-topics/feedbacks' && request.method == 'GET') {
          return _json([
            {
              'id': 'f-1',
              'text': 'Chờ món 40 phút',
              'starRating': 1,
              'branchName': 'Q1',
              'submittedAt': '2026-12-16T03:00:00Z',
              'topics': [
                {'id': 't-1', 'name': 'Phục vụ chậm', 'source': 'AI', 'confidence': 0.9},
              ],
            },
          ]);
        }
        if (path == '$_base/feedback-topics/feedbacks/f-1') return http.Response('', 204);
        if (path == '$_base/feedback-topics/analyze') {
          if (!configured) {
            return _json({'code': 'AI_NOT_CONFIGURED', 'message': 'Chưa cấu hình khoá AI (ANTHROPIC_API_KEY)'}, 503);
          }
          analyzed = true;
          return _json({'analyzed': 3, 'labeled': 3, 'remaining': 0, 'model': 'claude-opus-5-5'});
        }
        if (path == '$_base/root-cause-reports' && request.method == 'GET') {
          return _json([
            {
              'id': 'r-1',
              'period': '2026-11',
              'summary': 'Ca tối thiếu bếp.',
              'confidence': 'MEDIUM',
              'details': {
                'complaintCount': 12,
                'rootCauses': [
                  {'topic': 'Phục vụ chậm', 'cause': 'Thiếu bếp ca tối', 'evidenceCount': 8, 'recommendation': 'Thêm bếp phụ'},
                ],
              },
              'createdAt': '2026-12-01T03:00:00Z',
            },
          ]);
        }
        if (path == '$_base/root-cause-reports' && request.method == 'POST') {
          return _json({'id': 'r-2', 'period': request.url.queryParameters['month'], 'summary': 'x', 'confidence': 'LOW', 'details': {}}, 201);
        }
        return _json({'message': 'not found'}, 404);
      });

  setUp(() {
    requests = [];
    configured = true;
    analyzed = false;
  });

  testWidgets('hiện chủ đề nổi bật, báo cáo tháng và phân tích bằng AI', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(AiFeedbackPage(session: _session(client()))));
    await tester.pumpAndSettle();

    expect(find.textContaining('4 (80%) ▲100%'), findsOneWidget);
    expect(find.text('Phục vụ chậm · AI'), findsOneWidget);
    expect(find.textContaining('Tháng 2026-11 · 12 khiếu nại · Tin cậy trung bình'), findsOneWidget);
    expect(find.textContaining('Thiếu bếp ca tối (8 khiếu nại)'), findsOneWidget);

    await tester.tap(find.byKey(const Key('ai-analyze')));
    await tester.pumpAndSettle();
    expect(find.text('AI đã phân tích 3 góp ý, gán chủ đề cho 3.'), findsOneWidget);
  });

  testWidgets('chưa có khoá AI: hiện cảnh báo và lỗi rõ khi bấm phân tích', (tester) async {
    configured = false;
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(AiFeedbackPage(session: _session(client()))));
    await tester.pumpAndSettle();

    expect(find.textContaining('chưa có khoá AI'), findsOneWidget);
    await tester.tap(find.byKey(const Key('ai-analyze')));
    await tester.pumpAndSettle();
    expect(find.textContaining('Chưa cấu hình khoá AI'), findsOneWidget);
  });

  testWidgets('sửa chủ đề góp ý và lập báo cáo theo tháng nhập', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(AiFeedbackPage(session: _session(client()))));
    await tester.pumpAndSettle();

    await tester.tap(find.byTooltip('Sửa chủ đề'));
    await tester.pumpAndSettle();
    await tester.tap(find.widgetWithText(CheckboxListTile, 'Vệ sinh'));
    await tester.tap(find.text('Lưu chủ đề'));
    await tester.pumpAndSettle();
    final put = requests.firstWhere((r) => r.url.path.endsWith('/feedbacks/f-1'));
    expect((jsonDecode(put.body) as Map)['topicIds'], ['t-1', 't-2']);

    await tester.enterText(find.byKey(const Key('ai-month')), '2026-10');
    await tester.tap(find.byKey(const Key('ai-report')));
    await tester.pumpAndSettle();
    expect(requests.last.method == 'GET' || requests.any((r) => r.url.queryParameters['month'] == '2026-10'), true);
    expect(find.text('Đã lập báo cáo nguyên nhân gốc rễ tháng 2026-10.'), findsOneWidget);
  });

  testWidgets('thu ngân không dùng được và không gọi API', (tester) async {
    _bigViewport(tester);
    await tester.pumpWidget(_wrap(AiFeedbackPage(session: _session(client(), role: 'CASHIER'))));
    await tester.pumpAndSettle();

    expect(find.textContaining('Chỉ Chủ cơ sở hoặc Quản lý chi nhánh'), findsOneWidget);
    expect(requests, isEmpty);
  });

  test('tháng trước và nhãn tin cậy', () {
    expect(previousMonth(DateTime(2026, 1, 15)), '2025-12');
    expect(confidenceLabel('LOW'), 'Tin cậy thấp (ít dữ liệu)');
  });
}
