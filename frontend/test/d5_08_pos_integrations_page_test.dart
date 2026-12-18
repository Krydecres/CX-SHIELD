import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d5_08_pos_integrations/pos_integrations_page.dart';
import 'package:cx_shield/features/d5_08_pos_integrations/pos_models.dart';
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

http.Response _json(Object body, [int status = 200]) => http.Response.bytes(
      utf8.encode(jsonEncode(body)),
      status,
      headers: {'content-type': 'application/json; charset=utf-8'},
    );

Widget _wrap(Widget child) => MaterialApp(theme: AppTheme.light(), home: Scaffold(body: child));

void _bigViewport(WidgetTester tester) {
  tester.view.physicalSize = const Size(1400, 2600);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(() => tester.view.resetPhysicalSize());
}

const _base = '/api/v1/businesses/b-1/branches/br-1/pos-integrations';

final _providers = [
  {
    'code': 'KIOTVIET',
    'label': 'KiotViet',
    'supportsApi': true,
    'defaultMapping': {'items': 'Notifications[*].Data[*]', 'invoiceCode': 'Code', 'amount': 'TotalPayment'},
  },
  {
    'code': 'OTHER',
    'label': 'Khác (định dạng chuẩn)',
    'supportsApi': false,
    'defaultMapping': {'items': '', 'invoiceCode': 'invoice_code', 'amount': 'amount'},
  },
];

Map<String, dynamic> _integration({
  String id = 'pos-1',
  String provider = 'KIOTVIET',
  bool supportsApi = true,
  String status = 'CONNECTED',
  String? lastError,
}) =>
    {
      'id': id,
      'branchId': 'br-1',
      'provider': provider,
      'providerLabel': provider == 'KIOTVIET' ? 'KiotViet' : 'Khác (định dạng chuẩn)',
      'supportsApi': supportsApi,
      'connectionName': 'Quầy chính',
      'clientId': supportsApi ? 'cid-123' : null,
      'hasClientSecret': supportsApi,
      'externalAccount': supportsApi ? 'phodemo' : null,
      'externalBranchId': null,
      'webhookUrl': 'http://localhost:8080/api/v1/public/pos/webhooks/{mã-webhook}',
      'inboundTokenPrefix': 'cxpos_AbCdEfGh',
      'webhookRegistered': false,
      'fieldMapping': {'invoiceCode': 'Code', 'amount': 'TotalPayment'},
      'status': status,
      'lastError': lastError,
      'lastConnectedAt': '2026-12-17T02:00:00Z',
      'lastSyncedAt': null,
      'transactionCount': 2,
    };

void main() {
  group('SCRUM-284 (E10.1) D5-08 Kết nối POS', () {
    testWidgets('OWNER xem kết nối, đồng bộ KiotViet và xem hoá đơn', (tester) async {
      _bigViewport(tester);
      final requests = <http.Request>[];
      final client = MockClient((request) async {
        requests.add(request);
        final path = request.url.path;
        if (path == '/api/v1/pos/providers') return _json(_providers);
        if (path == _base && request.method == 'GET') return _json([_integration()]);
        if (path == '$_base/pos-1/sync') {
          return _json({'received': 3, 'saved': 2, 'skipped': 1, 'messages': ['Hoá đơn HD3: đã huỷ.'], 'syncedAt': null});
        }
        if (path == '$_base/pos-1/transactions') {
          return _json([
            {
              'id': 't-1',
              'invoiceCode': 'HD000101',
              'tableCode': 'B12',
              'paidAt': '2026-12-17T02:15:00Z',
              'amount': 250000,
              'customerPhone': '0912345678',
              'customerName': 'Anh Minh',
              'source': 'SYNC',
            },
          ]);
        }
        return _json({}, 404);
      });

      await tester.pumpWidget(_wrap(PosIntegrationsPage(session: _session(client))));
      await tester.pumpAndSettle();

      expect(find.text('Quầy chính · KiotViet'), findsOneWidget);
      expect(find.textContaining('Gian hàng: phodemo'), findsOneWidget);
      expect(find.byKey(const Key('pos-sync-pos-1')), findsOneWidget);

      await tester.tap(find.byKey(const Key('pos-sync-pos-1')));
      await tester.pumpAndSettle();

      expect(find.textContaining('nhận 3, lưu 2, bỏ qua 1'), findsOneWidget);
      expect(find.text('HD000101'), findsOneWidget);
      expect(find.text('250.000đ'), findsOneWidget);
      expect(find.text('Đồng bộ API'), findsOneWidget);
      expect(requests.where((r) => r.url.path == '$_base/pos-1/sync' && r.method == 'POST'), hasLength(1));
    });

    testWidgets('Tạo kết nối POS khác: gửi ánh xạ mặc định và hiện URL webhook một lần', (tester) async {
      _bigViewport(tester);
      Map<String, dynamic>? createdBody;
      var created = false;
      final client = MockClient((request) async {
        final path = request.url.path;
        if (path == '/api/v1/pos/providers') return _json(_providers);
        if (path == _base && request.method == 'GET') {
          return _json(created ? [_integration(provider: 'OTHER', supportsApi: false, status: 'PENDING')] : []);
        }
        if (path == _base && request.method == 'POST') {
          createdBody = jsonDecode(request.body) as Map<String, dynamic>;
          created = true;
          return _json({
            'integration': _integration(provider: 'OTHER', supportsApi: false, status: 'PENDING'),
            'inboundToken': 'cxpos_secret-token',
            'webhookUrl': 'http://localhost:8080/api/v1/public/pos/webhooks/cxpos_secret-token',
          }, 201);
        }
        return _json({}, 404);
      });

      await tester.pumpWidget(_wrap(PosIntegrationsPage(session: _session(client))));
      await tester.pumpAndSettle();
      expect(find.text('Chưa có kết nối POS'), findsOneWidget);

      await tester.tap(find.byKey(const Key('pos-add-button')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('pos-provider-field')));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Khác (định dạng chuẩn)').last);
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('pos-client-id-field')), findsNothing);
      await tester.enterText(find.byKey(const Key('pos-name-field')), 'Máy POS quầy bar');
      await tester.tap(find.byKey(const Key('pos-save-button')));
      await tester.pumpAndSettle();

      expect(createdBody!['provider'], 'OTHER');
      expect(createdBody!['connectionName'], 'Máy POS quầy bar');
      expect((createdBody!['fieldMapping'] as Map)['invoiceCode'], 'invoice_code');
      expect(createdBody!['clientSecret'], isNull);
      expect(find.byKey(const Key('pos-webhook-url')), findsOneWidget);
      expect(find.textContaining('cxpos_secret-token'), findsOneWidget);
    });

    testWidgets('KiotViet bắt buộc tên gian hàng, Client ID, Client Secret', (tester) async {
      _bigViewport(tester);
      var posted = false;
      final client = MockClient((request) async {
        if (request.url.path == '/api/v1/pos/providers') return _json(_providers);
        if (request.url.path == _base && request.method == 'GET') return _json([]);
        if (request.method == 'POST') posted = true;
        return _json({}, 404);
      });

      await tester.pumpWidget(_wrap(PosIntegrationsPage(session: _session(client))));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('pos-add-button')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('pos-save-button')));
      await tester.pumpAndSettle();

      expect(find.text('Nhập tên gian hàng KiotViet.'), findsOneWidget);
      expect(find.text('Nhập Client ID.'), findsOneWidget);
      expect(find.text('Nhập Client Secret.'), findsOneWidget);
      expect(posted, isFalse);
    });

    testWidgets('Lỗi kết nối hiển thị trên thẻ và lỗi API hiện thông báo', (tester) async {
      _bigViewport(tester);
      final client = MockClient((request) async {
        final path = request.url.path;
        if (path == '/api/v1/pos/providers') return _json(_providers);
        if (path == _base) return _json([_integration(status: 'ERROR', lastError: 'KiotViet từ chối Client ID.')]);
        if (path == '$_base/pos-1/test-connection') {
          return _json({'code': 'KIOTVIET_ERROR', 'message': 'Không kết nối được KiotViet.'}, 502);
        }
        return _json({}, 404);
      });

      await tester.pumpWidget(_wrap(PosIntegrationsPage(session: _session(client))));
      await tester.pumpAndSettle();
      expect(find.text('KiotViet từ chối Client ID.'), findsOneWidget);

      await tester.tap(find.byKey(const Key('pos-test-pos-1')));
      await tester.pumpAndSettle();
      expect(find.text('Không kết nối được KiotViet.'), findsOneWidget);
    });

    testWidgets('Thu ngân chỉ thấy cảnh báo quyền, không gọi API', (tester) async {
      _bigViewport(tester);
      var calls = 0;
      final client = MockClient((request) async {
        calls++;
        return _json([]);
      });

      await tester.pumpWidget(_wrap(PosIntegrationsPage(session: _session(client, role: 'CASHIER'))));
      await tester.pumpAndSettle();

      expect(find.textContaining('Chỉ Chủ cơ sở hoặc Quản lý chi nhánh'), findsOneWidget);
      expect(calls, 0);
    });

    test('PosIntegration đọc JSON và PosIntegrationInput ghi JSON', () {
      final item = PosIntegration.fromJson(_integration());
      expect(item.supportsApi, isTrue);
      expect(item.transactionCount, 2);
      expect(item.lastConnectedAt, isNotNull);
      const input = PosIntegrationInput(
        provider: 'KIOTVIET',
        connectionName: 'A',
        clientId: 'c',
        clientSecret: 's',
        externalAccount: 'shop',
        fieldMapping: {'amount': 'TotalPayment'},
        enabled: false,
      );
      expect(input.toJson()['enabled'], isFalse);
      expect(input.toJson()['externalAccount'], 'shop');
    });
  });

  group('SCRUM-285 (E10.2) QR trên bill & Zalo ZNS', () {
    Map<String, dynamic> survey({String mode = 'BILL_QR', bool zns = false}) => {
          'surveyMode': mode,
          'delayMinutes': 5,
          'smsFallback': true,
          'messageTemplate': '{brand} mời bạn đánh giá: {link}',
          'billUrlPattern': 'https://app.test/s/abcd2345.{MÃ_HOÁ_ĐƠN}',
          'sampleInvoiceCode': 'HD000101',
          'sampleUrl': 'https://app.test/s/abcd2345.HD000101',
          'znsConfigured': zns,
          'smsConfigured': false,
        };

    testWidgets('mở cấu hình: hiện mẫu đường dẫn và QR, chọn ZNS rồi lưu', (tester) async {
      _bigViewport(tester);
      Map<String, dynamic>? saved;
      final client = MockClient((request) async {
        final path = request.url.path;
        if (path == '/api/v1/pos/providers') return _json(_providers);
        if (path == _base && request.method == 'GET') return _json([_integration()]);
        if (path == '$_base/pos-1/survey-settings' && request.method == 'GET') return _json(survey());
        if (path == '$_base/pos-1/survey-settings' && request.method == 'PUT') {
          saved = jsonDecode(request.body) as Map<String, dynamic>;
          return _json(survey(mode: saved!['surveyMode'] as String));
        }
        return _json({}, 404);
      });

      await tester.pumpWidget(_wrap(PosIntegrationsPage(session: _session(client))));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const Key('pos-survey-pos-1')));
      await tester.pumpAndSettle();

      expect(find.textContaining('abcd2345.{MÃ_HOÁ_ĐƠN}'), findsOneWidget);
      expect(find.byKey(const Key('pos-survey-qr')), findsOneWidget);
      expect(find.byKey(const Key('pos-survey-template')), findsNothing);

      await tester.tap(find.byKey(const Key('pos-survey-mode')));
      await tester.pumpAndSettle();
      await tester.tap(find.text('In QR trên bill và gửi Zalo ZNS').last);
      await tester.pumpAndSettle();
      expect(find.textContaining('chưa có khoá Zalo ZNS và SMS'), findsOneWidget);
      await tester.enterText(find.byKey(const Key('pos-survey-delay')), '15');
      await tester.tap(find.byKey(const Key('pos-survey-save')));
      await tester.pumpAndSettle();

      expect(saved!['surveyMode'], 'BOTH');
      expect(saved!['delayMinutes'], 15);
      expect(saved!['smsFallback'], true);
      expect(find.text('Đã lưu cấu hình khảo sát.'), findsOneWidget);
    });

    test('nhãn trạng thái khảo sát của hoá đơn', () {
      expect(posSurveyStatusLabel(null, null), '—');
      expect(posSurveyStatusLabel('SCHEDULED', 'ZALO'), 'Chờ gửi tin (ZNS)');
      expect(posSurveyStatusLabel('FAILED', 'SMS'), 'Gửi tin lỗi (SMS)');
      expect(posSurveyStatusLabel('RATED', 'ZALO'), 'Khách đã đánh giá');
      final t = PosTransaction.fromJson({
        'id': 't',
        'invoiceCode': 'HD1',
        'amount': 1,
        'source': 'SYNC',
        'surveyStatus': 'SENT',
        'surveyChannel': 'ZALO',
      });
      expect(t.surveyStatus, 'SENT');
    });
  });
}
