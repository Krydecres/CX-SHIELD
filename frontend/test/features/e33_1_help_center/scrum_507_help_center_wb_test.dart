import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/features/e33_1_help_center/help_center_api.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  group('SCRUM-507 (E33.1 qa-wb) — HelpArticle & HelpCenterApi', () {
    test('TC-WB-507-08a: parses HelpArticle JSON with all fields and safe defaults', () {
      final full = HelpArticle.fromJson({
        'id': 'art-1',
        'slug': 'dat-qr-tai-ban',
        'title': 'Đặt QR tại bàn',
        'category': 'Khởi tạo',
        'bodyMarkdown': '## Bước 1',
        'content': 'Nội dung',
        'industry': 'F&B',
        'screenCode': 'D3-09',
        'published': true,
        'videoUrl': 'https://youtu.be/abc',
        'videoTitle': 'Video 60s',
      });
      expect(full.slug, 'dat-qr-tai-ban');
      expect(full.bodyMarkdown, '## Bước 1');
      expect(full.screenCode, 'D3-09');
      expect(full.videoUrl, 'https://youtu.be/abc');

      final minimal = HelpArticle.fromJson({
        'id': 'art-2',
        'slug': 'co-ban',
        'title': 'Cơ bản',
      });
      expect(minimal.category, 'Chung');
      expect(minimal.published, isTrue);
      expect(minimal.videoUrl, isNull);
    });

    test('TC-WB-507-08b: HelpCenterApi builds query params and unwraps ApiResponse.data', () async {
      late Uri capturedUri;
      final client = ApiClient(
        baseUrl: 'http://localhost:8080/api/v1',
        accessToken: () => 'test-token',
        httpClient: MockClient((request) async {
          capturedUri = request.url;
          if (request.url.path.endsWith('/public/help/categories')) {
            return http.Response(
              jsonEncode({'success': true, 'data': ['Khởi tạo', 'Tích hợp']}),
              200,
              headers: {'content-type': 'application/json; charset=utf-8'},
            );
          }
          return http.Response(
            jsonEncode({
              'success': true,
              'data': [
                {
                  'id': 'art-1',
                  'slug': 'place-id',
                  'title': 'Lấy Google Place ID',
                  'category': 'Tích hợp',
                  'industry': 'Nha khoa',
                  'screenCode': 'D3-05',
                },
              ],
            }),
            200,
            headers: {'content-type': 'application/json; charset=utf-8'},
          );
        }),
      );

      final api = HelpCenterApi(client);
      final articles = await api.search(
        query: 'Place',
        category: 'Tích hợp',
        industry: 'Nha khoa',
        screenCode: 'D3-05',
      );
      expect(capturedUri.queryParameters['query'], 'Place');
      expect(capturedUri.queryParameters['industry'], 'Nha khoa');
      expect(capturedUri.queryParameters['screenCode'], 'D3-05');
      expect(articles, hasLength(1));
      expect(articles.first.title, 'Lấy Google Place ID');

      final cats = await api.categories();
      expect(cats, ['Khởi tạo', 'Tích hợp']);
    });
  });
}
