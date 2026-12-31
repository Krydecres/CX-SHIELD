import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/features/d2_10_review_widget/review_widget_api.dart';

void main() {
  test('loads widgets from the authenticated business endpoint', () async {
    final client = MockClient((request) async {
      expect(request.method, 'GET');
      expect(request.url.path, '/api/v1/businesses/business-1/review-widgets');
      expect(request.headers['Authorization'], 'Bearer test-token');
      return http.Response(jsonEncode({
        'data': [
          {'id': 'widget-1', 'businessId': 'business-1', 'branchId': null, 'layout': 'GRID', 'minRating': 4, 'embedToken': List.filled(43, 'a').join()},
        ],
      }), 200, headers: {'content-type': 'application/json'});
    });
    final api = ReviewWidgetApi(ApiClient(httpClient: client, baseUrl: 'https://api.example', accessToken: () => 'test-token'));

    final widgets = await api.load('business-1');

    expect(widgets, hasLength(1));
    expect(widgets.single.layout, 'GRID');
    expect(widgets.single.branchId, isNull);
    expect(widgets.single.embedToken, hasLength(43));
  });

  test('creates a widget with the selected branch, layout, and rating threshold', () async {
    final client = MockClient((request) async {
      expect(request.method, 'POST');
      expect(request.url.path, '/api/v1/businesses/business-1/review-widgets');
      expect(request.headers['Authorization'], 'Bearer test-token');
      final body = jsonDecode(request.body) as Map<String, dynamic>;
      expect(body, {'branchId': 'branch-1', 'layout': 'CAROUSEL', 'minRating': 5});
      return http.Response(jsonEncode({
        'data': {'id': 'widget-2', 'businessId': 'business-1', 'branchId': 'branch-1', 'layout': 'CAROUSEL', 'minRating': 5, 'embedToken': List.filled(43, 'b').join()},
      }), 200, headers: {'content-type': 'application/json'});
    });
    final api = ReviewWidgetApi(ApiClient(
      httpClient: client,
      baseUrl: 'https://api.example',
      accessToken: () => 'test-token',
    ));

    final widget = await api.create('business-1', branchId: 'branch-1', layout: 'CAROUSEL', minRating: 5);

    expect(widget.branchId, 'branch-1');
    expect(widget.minRating, 5);
  });
}
