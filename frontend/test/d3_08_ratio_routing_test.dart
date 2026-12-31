import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/features/d3_08_review_platforms/review_platforms_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends GoTrueClient {
  _FakeAuth() : super(url: 'http://localhost', headers: const {}, autoRefreshToken: false);

  @override
  User? get currentUser => null;
}

void main() {
  testWidgets('SCRUM-302 (E21.2): D3-08 renders ratio bar, applies 60/40 and equal presets, shows actual distribution', (
    tester,
  ) async {
    List<dynamic>? savedPlatforms;

    final client = MockClient((request) async {
      final path = request.url.path;
      if (request.method == 'GET' && path.endsWith('/review-platforms')) {
        return http.Response(
          jsonEncode({
            'branchId': 'br-1',
            'platforms': [
              {
                'id': 'rp-google',
                'platformName': 'GOOGLE',
                'reviewDirectUrl': 'https://g.page/r/cn01',
                'routingWeightPercent': 100,
                'isActive': true,
              },
              {
                'id': 'rp-trip',
                'platformName': 'TripAdvisor',
                'reviewDirectUrl': 'https://tripadvisor.com/cn01',
                'routingWeightPercent': 0,
                'isActive': false,
              },
            ],
          }),
          200,
        );
      }
      if (request.method == 'GET' && path.endsWith('/review-platforms/distribution')) {
        return http.Response(
          jsonEncode({
            'branchId': 'br-1',
            'totalAssigned': 100,
            'totalRedirectClicks': 82,
            'items': [
              {
                'platformId': 'rp-google',
                'platformName': 'Google Maps',
                'isActive': true,
                'configuredWeightPercent': 60,
                'assignedCount': 60,
                'redirectClickedCount': 50,
                'actualSharePercent': 60.0,
              },
              {
                'platformId': 'rp-trip',
                'platformName': 'TripAdvisor',
                'isActive': true,
                'configuredWeightPercent': 40,
                'assignedCount': 40,
                'redirectClickedCount': 32,
                'actualSharePercent': 40.0,
              },
            ],
          }),
          200,
        );
      }
      if (request.method == 'PUT' && path.endsWith('/review-platforms')) {
        final decoded = jsonDecode(request.body) as Map<String, dynamic>;
        savedPlatforms = decoded['platforms'] as List<dynamic>;
        return http.Response(request.body, 200);
      }
      return http.Response('{}', 200);
    });

    final auth = _FakeAuth();
    addTearDown(auth.stopAutoRefresh);
    final session = SessionController(
      api: ApiClient(baseUrl: 'http://api', accessToken: () => 'token', httpClient: client),
      auth: auth,
    );
    const branch = Branch(
      id: 'br-1',
      businessId: 'biz-1',
      name: 'Chi nhánh Q1',
      code: 'cn01',
      address: 'Q1',
      status: 'ACTIVE',
    );
    session.branches = const [branch];
    session.selectedBranch = branch;
    session.status = SessionStatus.ready;

    await tester.pumpWidget(
      MaterialApp(
        home: ReviewPlatformsPage(session: session),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('platform-ratio-bar')), findsOneWidget);
    expect(find.byKey(const Key('platform-distribution-card')), findsOneWidget);
    expect(find.textContaining('Tổng lượt phân luồng: 100'), findsOneWidget);

    // Bấm mẫu chiến dịch 60/40 -> Google Maps 60%, TripAdvisor 40%
    await tester.tap(find.byKey(const Key('platform-preset-60-40')));
    await tester.pumpAndSettle();

    expect(find.text('Google Maps: 60%'), findsOneWidget);
    expect(find.text('TripAdvisor: 40%'), findsOneWidget);

    // Bấm Chia đều % -> 50% / 50%
    await tester.tap(find.byKey(const Key('platform-preset-equal')));
    await tester.pumpAndSettle();
    expect(find.text('Google Maps: 50%'), findsOneWidget);
    expect(find.text('TripAdvisor: 50%'), findsOneWidget);

    // Chuyển lại 60/40 rồi lưu cấu hình
    await tester.tap(find.byKey(const Key('platform-preset-60-40')));
    await tester.pumpAndSettle();

    await tester.ensureVisible(find.text('Lưu cấu hình'));
    await tester.tap(find.text('Lưu cấu hình'));
    await tester.pumpAndSettle();

    expect(savedPlatforms, isNotNull);
    final googleSaved = savedPlatforms!.firstWhere((p) => p['platformName'] == 'Google Maps');
    final tripSaved = savedPlatforms!.firstWhere((p) => p['platformName'] == 'TripAdvisor');
    expect(googleSaved['routingWeightPercent'], 60.0);
    expect(tripSaved['routingWeightPercent'], 40.0);
  });
}
