import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/features/e33_3_support_tickets/ticket_api.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  group('SCRUM-515 (E33.3 qa-auto) — TicketApi end-to-end flow', () {
    test('TC-AUTO-515-04: create, list, detail, reply, setStatus, stats and 404 handling', () async {
      String status = 'OPEN';
      final client = ApiClient(
        baseUrl: 'http://localhost:8080',
        accessToken: () => 'test-token',
        httpClient: MockClient((request) async {
          final path = request.url.path;
          if (path.endsWith('/missing-id')) {
            return http.Response(
              jsonEncode({'code': 'TICKET_NOT_FOUND', 'message': 'Không tìm thấy yêu cầu hỗ trợ.'}),
              404,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          if (request.method == 'POST' && path.endsWith('/support-tickets')) {
            return http.Response(
              jsonEncode({
                'success': true,
                'data': {
                  'id': 't-100',
                  'title': 'Lỗi QR',
                  'description': 'Mô tả lỗi',
                  'status': status,
                  'severity': 'URGENT',
                  'ticketType': 'TECHNICAL',
                  'slaDueAt': '2026-12-10T12:00:00Z',
                  'attachmentUrls': ['https://cdn.example.com/1.png'],
                },
              }),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          if (request.method == 'GET' && path.endsWith('/support-tickets')) {
            return http.Response(
              jsonEncode({
                'success': true,
                'data': [
                  {'id': 't-100', 'title': 'Lỗi QR', 'status': status, 'severity': 'URGENT', 'ticketType': 'TECHNICAL'},
                ],
              }),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          if (request.method == 'POST' && path.endsWith('/reply')) {
            status = 'IN_PROGRESS';
            return http.Response(
              jsonEncode({'success': true, 'data': {'id': 't-100', 'title': 'Lỗi QR', 'status': status}}),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          if (request.method == 'POST' && path.endsWith('/status')) {
            status = 'RESOLVED';
            return http.Response(
              jsonEncode({'success': true, 'data': {'id': 't-100', 'title': 'Lỗi QR', 'status': status}}),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          if (request.method == 'GET' && path.endsWith('/stats')) {
            return http.Response(
              jsonEncode({'success': true, 'data': {'total': 1, 'open': 0, 'overdue': 0, 'responseRate': 100.0}}),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          if (request.method == 'GET' && path.endsWith('/t-100')) {
            return http.Response(
              jsonEncode({
                'success': true,
                'data': {
                  'ticket': {'id': 't-100', 'title': 'Lỗi QR', 'status': status},
                  'messages': [
                    {'id': 'm-1', 'content': 'Xin hỗ trợ', 'senderType': 'CUSTOMER', 'sentAt': '2026-12-10T10:10:00Z'},
                  ],
                },
              }),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          return http.Response('{}', 404);
        }),
      );

      final api = TicketApi(client);
      final created = await api.create('biz-1', {
        'title': 'Lỗi QR',
        'description': 'Mô tả lỗi',
        'severity': 'URGENT',
        'ticketType': 'TECHNICAL',
      });
      expect(created.id, 't-100');

      final list = await api.list('biz-1', status: 'OPEN');
      expect(list, hasLength(1));

      final replied = await api.reply('biz-1', 't-100', 'Xin hỗ trợ');
      expect(replied.status, 'IN_PROGRESS');

      final detail = await api.detail('biz-1', 't-100');
      expect(detail.messages, hasLength(1));

      final resolved = await api.setStatus('biz-1', 't-100', 'RESOLVED');
      expect(resolved.status, 'RESOLVED');

      final stats = await api.stats('biz-1');
      expect(stats.total, 1);

      await expectLater(api.detail('biz-1', 'missing-id'), throwsA(isA<ApiException>()));
    });
  });
}
