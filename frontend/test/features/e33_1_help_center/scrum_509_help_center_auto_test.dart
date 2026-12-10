import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/features/e33_1_help_center/help_center_api.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  group('SCRUM-509 (E33.1 qa-auto) — HelpCenterApi end-to-end flow', () {
    test('TC-AUTO-509-04: search, categories, detail, create and 404 error handling', () async {
      final client = ApiClient(
        baseUrl: 'http://localhost:8080/api/v1',
        accessToken: () => 'test-token',
        httpClient: MockClient((request) async {
          final path = request.url.path;
          if (request.method == 'GET' && path.endsWith('/public/help/articles')) {
            return http.Response(
              jsonEncode({
                'success': true,
                'data': [
                  {
                    'id': 'a-1',
                    'slug': 'dat-qr-tai-ban',
                    'title': 'Cách đặt QR tại bàn',
                    'category': 'Khởi tạo',
                    'industry': 'F&B',
                    'screenCode': 'D3-09',
                    'videoUrl': 'https://youtu.be/qr60s',
                    'videoTitle': 'Video 60 giây',
                  },
                ],
              }),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          if (request.method == 'GET' && path.endsWith('/public/help/categories')) {
            return http.Response(
              jsonEncode({'success': true, 'data': ['Khởi tạo', 'Tích hợp']}),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          if (request.method == 'GET' && path.endsWith('/public/help/articles/dat-qr-tai-ban')) {
            return http.Response(
              jsonEncode({
                'success': true,
                'data': {
                  'id': 'a-1',
                  'slug': 'dat-qr-tai-ban',
                  'title': 'Cách đặt QR tại bàn',
                  'category': 'Khởi tạo',
                  'bodyMarkdown': '## Bước 1: In QR',
                },
              }),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          if (request.method == 'GET' && path.endsWith('/public/help/articles/missing-slug')) {
            return http.Response(
              jsonEncode({'code': 'ARTICLE_NOT_FOUND', 'message': 'Không tìm thấy bài viết.'}),
              404,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          if (request.method == 'POST' && path.endsWith('/help/articles')) {
            final req = jsonDecode(request.body) as Map<String, dynamic>;
            return http.Response(
              jsonEncode({
                'success': true,
                'data': {
                  'id': 'a-2',
                  'slug': 'huong-dan-moi',
                  'title': req['title'],
                  'category': req['category'],
                  'published': true,
                },
              }),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          return http.Response('{}', 404);
        }),
      );

      final api = HelpCenterApi(client);

      final list = await api.search(query: 'QR', industry: 'F&B', screenCode: 'D3-09');
      expect(list, hasLength(1));
      expect(list.first.videoTitle, 'Video 60 giây');

      final categories = await api.categories();
      expect(categories, ['Khởi tạo', 'Tích hợp']);

      final detail = await api.detail('dat-qr-tai-ban');
      expect(detail.bodyMarkdown, contains('In QR'));

      final created = await api.create({'title': 'Hướng dẫn mới', 'category': 'Vận hành', 'published': true});
      expect(created.id, 'a-2');
      expect(created.title, 'Hướng dẫn mới');

      await expectLater(api.detail('missing-slug'), throwsA(isA<ApiException>()));
    });
  });
}
