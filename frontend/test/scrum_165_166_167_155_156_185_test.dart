import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/models/rate_result_model.dart';
import 'package:cx_shield/core/models/survey_init_model.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d4_04_complaints/complaint_detail_page.dart';
import 'package:cx_shield/features/d6_01_rewards/reward_models.dart';
import 'package:cx_shield/features/e19_1_fraud_protection/fraud_protection_page.dart';
import 'package:cx_shield/features/e35_1_mobile_app/review_inbox_page.dart';
import 'package:cx_shield/screens/m1_02_google_review_screen.dart';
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

http.Response _json(Object body) => http.Response.bytes(
      utf8.encode(jsonEncode(body)),
      200,
      headers: {'content-type': 'application/json; charset=utf-8'},
    );

Widget _wrap(Widget child) => MaterialApp(theme: AppTheme.light(), home: Scaffold(body: child));

void _bigViewport(WidgetTester tester) {
  tester.view.physicalSize = const Size(1400, 2200);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(() => tester.view.resetPhysicalSize());
}

void main() {
  group('SCRUM-185 (E30.1) chỉ dẫn nhanh đánh giá Google trên M1-02', () {
    testWidgets('nút Chỉ dẫn mở bottom sheet 5 bước', (tester) async {
      _bigViewport(tester);
      await tester.pumpWidget(
        MaterialApp(
          home: M102GoogleReviewScreen(
            surveyData: const SurveyInitModel(
              sessionId: 'session-123',
              qrCode: 'MC-B04',
              businessName: 'Maison Coffee',
              branchName: 'Chi nhánh Quận 1',
              branchAddress: '123 Đồng Khởi, Q1',
              tableOrAreaCode: 'Bàn 04',
              logoUrl: null,
              primaryColor: '#1E3A8A',
              hotline: '02838221122',
            ),
            rateResult: const RateResultModel(
              responseId: 'resp-1',
              sessionId: 'session-123',
              starRating: 5,
              sentimentGroup: 'POSITIVE',
              targetScreen: 'M1-02',
              allowUrgentCall: false,
              message: 'Cảm ơn bạn đã chấm 5 sao!',
              hotline: '02838221122',
              suggestedKeywords: ['Ngon'],
              publicReviewEnabled: true,
              reviewDirectUrl: 'https://search.google.com/local/writereview?placeid=ChIJ123',
              placeName: 'Maison Coffee',
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final button = find.byKey(const Key('google-review-guide-button'));
      expect(button, findsOneWidget);
      await tester.ensureVisible(button);
      await tester.tap(button);
      await tester.pumpAndSettle();

      expect(find.text('Chỉ dẫn nhanh thao tác đánh giá trên Google Maps'), findsOneWidget);
      expect(find.textContaining('Bấm nút "Đăng Đánh Giá Lên Google Maps"'), findsOneWidget);
      expect(find.textContaining('Chọn số sao đánh giá (4–5 sao nếu hài lòng'), findsOneWidget);
      expect(find.textContaining('Bấm Gửi/Đăng để hoàn tất'), findsOneWidget);
      expect(find.textContaining('Đánh giá phải tự nguyện và trung thực'), findsOneWidget);
    });
  });

  group('SCRUM-165 (E18.2) SLA/escalate/logs trên D4-05', () {
    Map<String, dynamic> itemJson({required bool overdue, required String priority, required String status}) => {
          'id': 'fb-1',
          'branchId': 'br-1',
          'responseId': 'resp-1',
          'starRating': 2,
          'urgentCallback': false,
          'status': status,
          'submittedAt': '2026-11-06T03:00:00Z',
          'commentText': 'Phục vụ chậm',
          'overdue': overdue,
          'slaDueAt': '2026-11-07T03:00:00Z',
          'slaHours': 24,
          'ticket': {
            'id': 'tk-1',
            'status': status,
            'priority': priority,
          },
        };

    testWidgets('hiển thị badge quá SLA + nhật ký, bấm Escalate gọi API và cập nhật ưu tiên', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      final client = MockClient((request) async {
        log.add(request);
        final path = request.url.path;
        if (path.endsWith('/staff')) return _json([]);
        if (path.endsWith('/logs')) {
          return _json([
            {
              'id': 'log-1',
              'actorUserId': 'u-2',
              'actorName': 'Lan Anh',
              'action': 'ESCALATED priority HIGH',
              'createdAt': '2026-11-08T04:00:00Z',
            },
            {
              'id': 'log-2',
              'actorUserId': null,
              'actorName': null,
              'action': 'CREATED',
              'createdAt': '2026-11-06T03:00:00Z',
            },
          ]);
        }
        if (path.endsWith('/escalate')) {
          return _json(itemJson(overdue: false, priority: 'HIGH', status: 'IN_PROGRESS'));
        }
        return _json(itemJson(overdue: true, priority: 'NORMAL', status: 'NEW'));
      });

      await tester.pumpWidget(_wrap(ComplaintDetailPage(session: _session(client), feedbackId: 'fb-1')));
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(find.textContaining('Quá SLA'), findsOneWidget);
      expect(find.text('Nhật ký tiến độ xử lý'), findsOneWidget);
      expect(find.text('Lan Anh'), findsOneWidget);
      expect(find.text('ESCALATED priority HIGH'), findsOneWidget);
      expect(find.text('Hệ thống'), findsOneWidget);

      final escalate = find.byKey(const Key('complaint-escalate-button'));
      expect(escalate, findsOneWidget);
      await tester.ensureVisible(escalate);
      await tester.tap(escalate);
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(log.any((r) => r.method == 'POST' && r.url.path.endsWith('/escalate')), isTrue);
      expect(find.textContaining('Đã leo thang xử lý'), findsOneWidget);
      expect(find.textContaining('Quá SLA'), findsNothing);
    });
  });

  group('SCRUM-167 (E19.2) giới hạn tần suất nhận voucher theo SĐT', () {
    test('Reward.fromJson đọc maxClaimsPerPhone/claimWindowDays, thiếu thì mặc định 1/30', () {
      final reward = Reward.fromJson({
        'id': 'r1',
        'businessId': 'b1',
        'name': 'Giảm 10%',
        'type': 'DISCOUNT_PERCENT',
        'value': 10,
        'pointsCost': 0,
        'maxClaimsPerPhone': 3,
        'claimWindowDays': 7,
      });
      expect(reward.maxClaimsPerPhone, 3);
      expect(reward.claimWindowDays, 7);

      final fallback = Reward.fromJson({
        'id': 'r2',
        'businessId': 'b1',
        'name': 'Tặng trà',
        'type': 'FREE_ITEM',
        'value': 1,
        'pointsCost': 0,
      });
      expect(fallback.maxClaimsPerPhone, 1);
      expect(fallback.claimWindowDays, 30);
    });

    test('RewardInput.toJson gửi kèm giới hạn tần suất', () {
      const input = RewardInput(
        name: 'Giảm 10%',
        type: 'DISCOUNT_PERCENT',
        value: 10,
        maxClaimsPerPhone: 2,
        claimWindowDays: 14,
      );
      final json = input.toJson();
      expect(json['maxClaimsPerPhone'], 2);
      expect(json['claimWindowDays'], 14);
    });
  });

  group('SCRUM-166 (E19.1) trang Chống gian lận', () {
    MockClient fraudClient(List<http.Request> log) => MockClient((request) async {
          log.add(request);
          final path = request.url.path;
          if (path.endsWith('/rate-limit') && request.method == 'GET') {
            return _json({
              'success': true,
              'data': {'businessId': 'b-1', 'publicRequestsPerMinute': 60, 'feedbackRequestsPerMinute': 45},
            });
          }
          if (path.endsWith('/rate-limit') && request.method == 'PUT') {
            final body = jsonDecode(request.body) as Map<String, dynamic>;
            return _json({'success': true, 'data': {'businessId': 'b-1', ...body}});
          }
          if (path.endsWith('/blocked-ips') && request.method == 'GET') {
            return _json({
              'success': true,
              'data': [
                {'id': 'ip-1', 'businessId': 'b-1', 'ipAddress': '198.51.100.7', 'reason': 'Spam', 'blockedUntil': null},
              ],
            });
          }
          if (path.endsWith('/blocked-ips') && request.method == 'POST') {
            final body = jsonDecode(request.body) as Map<String, dynamic>;
            return _json({
              'success': true,
              'data': {'id': 'ip-2', 'businessId': 'b-1', 'ipAddress': body['ipAddress'], 'reason': body['reason'], 'blockedUntil': null},
            });
          }
          return _json({'success': true, 'data': {}});
        });

    testWidgets('OWNER cấu hình rate-limit và chặn IP mới', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      await tester.pumpWidget(_wrap(FraudProtectionPage(session: _session(fraudClient(log), role: 'OWNER'))));
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(find.byKey(const Key('fraud-public-limit-field')), findsOneWidget);
      expect(find.text('60'), findsOneWidget);
      expect(find.text('45'), findsOneWidget);
      expect(find.text('198.51.100.7'), findsOneWidget);

      await tester.enterText(find.byKey(const Key('fraud-block-ip-field')), '203.0.113.99');
      final blockButton = find.byKey(const Key('fraud-block-button'));
      await tester.ensureVisible(blockButton);
      await tester.tap(blockButton);
      await tester.pumpAndSettle();

      expect(log.any((r) => r.method == 'POST' && r.url.path.endsWith('/blocked-ips') && r.body.contains('203.0.113.99')), isTrue);
      expect(find.text('203.0.113.99'), findsOneWidget);
      expect(find.textContaining('Đã chặn IP 203.0.113.99'), findsOneWidget);
    });

    testWidgets('thành viên không phải OWNER/ADMIN chỉ thấy cảnh báo quyền', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      await tester.pumpWidget(_wrap(FraudProtectionPage(session: _session(fraudClient(log), role: 'STAFF'))));
      await tester.pumpAndSettle();

      expect(find.textContaining('Chỉ Chủ cơ sở (OWNER) hoặc Quản trị viên (ADMIN)'), findsOneWidget);
      expect(find.byKey(const Key('fraud-public-limit-field')), findsNothing);
      expect(find.byKey(const Key('fraud-block-button')), findsNothing);
    });
  });

  group('SCRUM-155/156 (E12.1–E12.2) đồng bộ + mẫu trả lời + trạng thái đồng bộ', () {
    testWidgets('hiển thị QUEUED_LOCAL, bấm Đồng bộ gọi API, mở quản lý mẫu và thêm mẫu', (tester) async {
      _bigViewport(tester);
      final log = <http.Request>[];
      final client = MockClient((request) async {
        log.add(request);
        final path = request.url.path;
        if (path.endsWith('/reviews/sync')) {
          return _json({
            'success': true,
            'data': {'branchId': 'br-1', 'mode': 'GOOGLE_API', 'imported': 5, 'skipped': 0, 'total': 5},
          });
        }
        if (path.endsWith('/reviews/templates') && request.method == 'POST') {
          final body = jsonDecode(request.body) as Map<String, dynamic>;
          return _json({
            'success': true,
            'data': {'id': 't-2', 'content': body['content']},
          });
        }
        if (path.endsWith('/reviews/templates')) {
          return _json({
            'success': true,
            'data': [
              {'id': 't-1', 'content': 'Cảm ơn bạn đã góp ý!'},
            ],
          });
        }
        return _json({
          'success': true,
          'data': {
            'available': true,
            'total': 1,
            'items': [
              {
                'id': 'r1',
                'author': 'Lan',
                'rating': 5,
                'content': 'Ngon lắm',
                'replied': true,
                'replyContent': 'Cảm ơn bạn!',
                'replySyncStatus': 'QUEUED_LOCAL',
                'reviewTime': '2026-12-07T09:00:00Z',
              },
            ],
          },
        });
      });

      await tester.pumpWidget(_wrap(ReviewInboxPage(session: _session(client))));
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(find.text('Đã lưu cục bộ · chờ đồng bộ lên Google'), findsOneWidget);

      final syncButton = find.byKey(const Key('review-sync-button'));
      expect(syncButton, findsOneWidget);
      await tester.ensureVisible(syncButton);
      await tester.tap(syncButton);
      await tester.pumpAndSettle();

      expect(log.any((r) => r.method == 'POST' && r.url.path.contains('/reviews/sync')), isTrue);
      expect(find.textContaining('Đã đồng bộ đánh giá'), findsOneWidget);
      // SCRUM-605: backend không còn trả mode LOCAL_SAMPLE/dữ liệu mẫu bịa sẵn.
      expect(find.textContaining('LOCAL_SAMPLE'), findsNothing);

      final templatesButton = find.byKey(const Key('review-templates-button'));
      await tester.ensureVisible(templatesButton);
      await tester.tap(templatesButton);
      await tester.pumpAndSettle();

      expect(find.text('Quản lý mẫu trả lời'), findsWidgets);
      expect(find.text('Cảm ơn bạn đã góp ý!'), findsOneWidget);

      await tester.enterText(find.byKey(const Key('review-template-content-field')), 'Mẫu xin lỗi mới');
      await tester.tap(find.byKey(const Key('review-template-save-button')));
      await tester.pumpAndSettle();

      expect(log.any((r) => r.method == 'POST' && r.url.path.endsWith('/reviews/templates')), isTrue);
      expect(find.text('Mẫu xin lỗi mới'), findsOneWidget);
    });
  });
}
