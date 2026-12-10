import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/features/e33_3_support_tickets/ticket_api.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  group('SCRUM-513 (E33.3 qa-wb) — Ticket models & TicketApi', () {
    test('TC-WB-513-08a: parses Ticket/Detail/Stats and evaluates overdue getter', () {
      final pastDue = DateTime.now().toUtc().subtract(const Duration(hours: 2)).toIso8601String();
      final openOverdue = Ticket.fromJson({
        'id': 't-1',
        'title': 'Lỗi QR',
        'description': 'Không tải được',
        'status': 'OPEN',
        'severity': 'URGENT',
        'ticketType': 'TECHNICAL',
        'slaDueAt': pastDue,
        'attachmentUrls': ['https://cdn.example.com/1.png'],
      });
      expect(openOverdue.overdue, isTrue);
      expect(openOverdue.attachmentUrls, ['https://cdn.example.com/1.png']);

      final resolvedPastDue = Ticket.fromJson({
        'id': 't-2',
        'title': 'Đã xong',
        'status': 'RESOLVED',
        'slaDueAt': pastDue,
      });
      expect(resolvedPastDue.overdue, isFalse);

      final stats = TicketStatsData.fromJson({'total': 5, 'open': 2, 'overdue': 1, 'responseRate': 80.5});
      expect(stats.total, 5);
      expect(stats.responseRate, 80.5);
    });

    test('TC-WB-513-08b: TicketApi unwraps ApiResponse and passes businessId/status params', () async {
      final called = <String>[];
      final client = ApiClient(
        baseUrl: 'http://localhost:8080',
        accessToken: () => 'test-token',
        httpClient: MockClient((request) async {
          called.add('${request.method} ${request.url.path}?${request.url.query}');
          if (request.url.path.endsWith('/stats')) {
            return http.Response(
              jsonEncode({'success': true, 'data': {'total': 1, 'open': 1, 'overdue': 0, 'responseRate': 0}}),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          return http.Response(
            jsonEncode({'success': true, 'data': []}),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }),
      );

      final api = TicketApi(client);
      await api.list('biz-1', status: 'OPEN');
      await api.stats('biz-1');

      expect(called, [
        'GET /api/v1/support-tickets?businessId=biz-1&status=OPEN',
        'GET /api/v1/support-tickets/stats?businessId=biz-1',
      ]);
    });
  });
}
