import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/features/e33_2_onboarding_checklist/checklist_api.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  group('SCRUM-512 (E33.2 qa-auto) — ChecklistApi end-to-end flow', () {
    test('TC-AUTO-512-04: get, mark complete/skip, reset and 404 error handling', () async {
      int completedCount = 0;
      final client = ApiClient(
        baseUrl: 'http://localhost:8080',
        accessToken: () => 'test-token',
        httpClient: MockClient((request) async {
          final biz = request.url.queryParameters['businessId'];
          if (biz == 'unknown-biz') {
            return http.Response(
              jsonEncode({'code': 'BUSINESS_NOT_FOUND', 'message': 'Không tìm thấy cơ sở.'}),
              404,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          if (request.method == 'POST' && request.url.path.endsWith('/reset')) {
            completedCount = 0;
          } else if (request.method == 'POST') {
            completedCount++;
          }
          return http.Response(
            jsonEncode({
              'success': true,
              'data': {
                'total': 9,
                'completed': completedCount,
                'percent': (completedCount * 100 / 9).round(),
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
                    'completed': completedCount > 0,
                  },
                ],
              },
            }),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }),
      );

      final api = ChecklistApi(client);
      final init = await api.get('biz-1');
      expect(init.total, 9);
      expect(init.completed, 0);
      expect(init.steps.first.targetLabel, 'Lưu Place ID');

      final afterMark = await api.mark('biz-1', 's-1', skipped: false);
      expect(afterMark.completed, 1);

      final afterSkip = await api.mark('biz-1', 's-2', skipped: true);
      expect(afterSkip.completed, 2);

      final afterReset = await api.reset('biz-1');
      expect(afterReset.completed, 0);

      await expectLater(api.get('unknown-biz'), throwsA(isA<ApiException>()));
    });
  });
}
