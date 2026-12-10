import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/features/e33_2_onboarding_checklist/checklist_api.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  group('SCRUM-510 (E33.2 qa-wb) — ChecklistStep, ChecklistData & ChecklistApi', () {
    test('TC-WB-510-08a: parses ChecklistStep/ChecklistData and computes done getter', () {
      final data = ChecklistData.fromJson({
        'total': 2,
        'completed': 2,
        'percent': 100,
        'steps': [
          {
            'id': 's-1',
            'stepCode': 'place',
            'title': 'Liên kết Google Place ID',
            'screenCode': 'D3-05',
            'targetPath': '/funnel/google-place',
            'targetLabel': 'Lưu Place ID',
            'position': 1,
            'required': true,
            'completed': true,
            'completedAt': '2026-12-10T10:00:00Z',
          },
          {
            'id': 's-2',
            'stepCode': 'qr',
            'title': 'Tạo mã QR khảo sát',
            'position': 2,
            'required': false,
            'completed': false,
            'skippedAt': '2026-12-10T10:05:00Z',
          },
        ],
      });

      expect(data.total, 2);
      expect(data.percent, 100);
      expect(data.steps[0].done, isTrue);
      expect(data.steps[0].targetPath, '/funnel/google-place');
      expect(data.steps[1].done, isTrue);
      expect(data.steps[1].completed, isFalse);
    });

    test('TC-WB-510-08b: ChecklistApi calls get/mark/reset with businessId query param', () async {
      final called = <String>[];
      final client = ApiClient(
        baseUrl: 'http://localhost:8080',
        accessToken: () => 'test-token',
        httpClient: MockClient((request) async {
          called.add('${request.method} ${request.url.path}?${request.url.query}');
          return http.Response(
            jsonEncode({
              'success': true,
              'data': {'steps': [], 'total': 0, 'completed': 0, 'percent': 0},
            }),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }),
      );

      final api = ChecklistApi(client);
      await api.get('biz-1');
      await api.mark('biz-1', 'step-1', skipped: true);
      await api.reset('biz-1');

      expect(called, [
        'GET /api/v1/onboarding-checklist?businessId=biz-1',
        'POST /api/v1/onboarding-checklist/step-1?businessId=biz-1',
        'POST /api/v1/onboarding-checklist/reset?businessId=biz-1',
      ]);
    });
  });
}
