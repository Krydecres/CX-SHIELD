import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/features/e36_4_platform_tickets/platform_ticket_api.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  group('SCRUM-545 E36.4 PlatformTicketApi Automation', () {
    test('TC01 access() tra ve false cho OWNER va true cho PLATFORM_ADMIN', () async {
      final nonAdminApi = PlatformTicketApi(
        ApiClient(
          baseUrl: 'http://api.test',
          accessToken: () => 'owner-jwt',
          httpClient: MockClient((req) async {
            expect(req.url.path, '/api/v1/platform/support-tickets/access');
            return http.Response.bytes(utf8.encode(jsonEncode({'data': {'platformAdmin': false}})), 200);
          }),
        ),
      );
      expect(await nonAdminApi.access(), isFalse);

      final adminApi = PlatformTicketApi(
        ApiClient(
          baseUrl: 'http://api.test',
          accessToken: () => 'admin-jwt',
          httpClient: MockClient((_) async =>
              http.Response.bytes(utf8.encode(jsonEncode({'data': {'platformAdmin': true}})), 200)),
        ),
      );
      expect(await adminApi.access(), isTrue);
    });

    test('TC02 list() va stats() parse dung du lieu ticket va SLA', () async {
      final api = PlatformTicketApi(
        ApiClient(
          baseUrl: 'http://api.test',
          accessToken: () => 'admin-jwt',
          httpClient: MockClient((req) async {
            if (req.url.path.endsWith('/stats')) {
              return http.Response.bytes(
                utf8.encode(jsonEncode({
                  'data': {'total': 12, 'open': 3, 'overdue': 1, 'responseRate': 91.5},
                })),
                200,
              );
            }
            expect(req.url.queryParameters['status'], 'OPEN');
            expect(req.url.queryParameters['severity'], 'HIGH');
            return http.Response.bytes(
              utf8.encode(jsonEncode({
                'data': [
                  {
                    'businessName': 'QA Retest Cafe',
                    'ticket': {
                      'id': 'tk-1',
                      'businessId': 'biz-1',
                      'category': 'TECHNICAL',
                      'severity': 'HIGH',
                      'status': 'OPEN',
                      'title': 'Loi QR',
                      'description': 'Khong quet duoc',
                    },
                  },
                ],
              })),
              200,
            );
          }),
        ),
      );

      final tickets = await api.list(status: 'OPEN', severity: 'HIGH');
      expect(tickets, hasLength(1));
      expect(tickets.first.businessName, 'QA Retest Cafe');
      expect(tickets.first.ticket.title, 'Loi QR');

      final stats = await api.stats();
      expect(stats.total, 12);
      expect(stats.open, 3);
      expect(stats.overdue, 1);
      expect(stats.responseRate, 91.5);
    });

    test('TC03 reply() va setStatus() gui dung payload den backend', () async {
      final seen = <String>[];
      final api = PlatformTicketApi(
        ApiClient(
          baseUrl: 'http://api.test',
          accessToken: () => 'admin-jwt',
          httpClient: MockClient((req) async {
            seen.add('${req.method} ${req.url.path}');
            final status = req.url.path.endsWith('/status') ? 'CLOSED' : 'IN_PROGRESS';
            return http.Response.bytes(
              utf8.encode(jsonEncode({
                'data': {
                  'businessName': 'QA Cafe',
                  'ticket': {
                    'id': 'tk-1',
                    'businessId': 'biz-1',
                    'category': 'TECHNICAL',
                    'severity': 'HIGH',
                    'status': status,
                    'title': 'Loi QR',
                    'description': 'Mo ta',
                  },
                },
              })),
              200,
            );
          }),
        ),
      );

      final replied = await api.reply('tk-1', 'Da tiep nhan.');
      expect(replied.ticket.status, 'IN_PROGRESS');

      final closed = await api.setStatus('tk-1', 'CLOSED');
      expect(closed.ticket.status, 'CLOSED');

      expect(seen, [
        'POST /api/v1/platform/support-tickets/tk-1/reply',
        'POST /api/v1/platform/support-tickets/tk-1/status',
      ]);
    });

    test('TC04 nem ApiException 403 khi non-admin goi list()', () async {
      final api = PlatformTicketApi(
        ApiClient(
          baseUrl: 'http://api.test',
          accessToken: () => 'owner-jwt',
          httpClient: MockClient((_) async => http.Response.bytes(
                utf8.encode(jsonEncode({
                  'code': 'PLATFORM_ADMIN_REQUIRED',
                  'message': 'Chỉ tài khoản vận hành nền tảng mới có quyền truy cập.',
                })),
                403,
              )),
        ),
      );

      expect(
        () => api.list(),
        throwsA(isA<ApiException>().having((e) => e.statusCode, 'statusCode', 403)),
      );
    });
  });
}
