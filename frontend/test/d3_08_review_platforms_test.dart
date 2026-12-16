import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/features/d3_08_review_platforms/review_platforms_page.dart';

class _FakeAuth extends GoTrueClient {
  _FakeAuth() : super(url: 'http://localhost', headers: const {}, autoRefreshToken: false);

  @override
  User? get currentUser => null;
}

void main() {
  testWidgets('SCRUM-621 & SCRUM-623: D3-08 reloads selectedBranch on switch and rejects https:// without host', (
    tester,
  ) async {
    final loadedBranchIds = <String>[];
    String? savedBranchId;

    final client = MockClient((request) async {
      final path = request.url.path;
      if (request.method == 'GET' && path.endsWith('/review-platforms')) {
        if (path.contains('br-1')) {
          loadedBranchIds.add('br-1');
          return http.Response(
            jsonEncode({
              'branchId': 'br-1',
              'platforms': [
                {
                  'id': 'rp-1',
                  'platformName': 'TripAdvisor',
                  'reviewDirectUrl': 'https://tripadvisor.com/cn01',
                  'routingWeightPercent': 100,
                  'isActive': true,
                },
              ],
            }),
            200,
          );
        }
        if (path.contains('br-2')) {
          loadedBranchIds.add('br-2');
          return http.Response(
            jsonEncode({
              'branchId': 'br-2',
              'platforms': [],
            }),
            200,
          );
        }
      }
      if (request.method == 'PUT' && path.endsWith('/review-platforms')) {
        savedBranchId = path.contains('br-2') ? 'br-2' : 'br-1';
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
    const branch1 = Branch(
      id: 'br-1',
      businessId: 'biz-1',
      name: 'QA Chi nhanh 1',
      code: 'cn01',
      address: 'Q1',
      status: 'ACTIVE',
    );
    const branch2 = Branch(
      id: 'br-2',
      businessId: 'biz-1',
      name: 'QA Chi nhanh 2',
      code: 'cn02',
      address: 'Q3',
      status: 'ACTIVE',
    );
    session.branches = [branch1, branch2];
    session.selectedBranch = branch1;
    session.status = SessionStatus.ready;

    await tester.pumpWidget(
      MaterialApp(
        home: ReviewPlatformsPage(session: session),
      ),
    );
    await tester.pumpAndSettle();

    expect(loadedBranchIds, contains('br-1'));
    expect(find.textContaining('QA Chi nhanh 1'), findsOneWidget);
    expect(find.text('https://tripadvisor.com/cn01'), findsOneWidget);

    // Đổi chi nhánh ở thanh trên cùng -> D3-08 phải tải dữ liệu CN02.
    session.selectBranch(branch2);
    await tester.pumpAndSettle();

    expect(loadedBranchIds.last, 'br-2');
    expect(find.textContaining('QA Chi nhanh 2'), findsOneWidget);
    expect(find.text('https://tripadvisor.com/cn01'), findsNothing);

    // SCRUM-623: nhập URL chỉ có "https://" (thiếu host) phải báo lỗi validate, không gọi PUT.
    final firstUrlField = find.byType(TextField).first;
    await tester.enterText(firstUrlField, 'https://');
    await tester.ensureVisible(find.text('Lưu cấu hình'));
    await tester.tap(find.text('Lưu cấu hình'));
    await tester.pumpAndSettle();

    expect(savedBranchId, isNull);
    expect(find.textContaining('có tên miền'), findsOneWidget);

    // Nhập URL hợp lệ -> lưu đúng vào br-2
    await tester.enterText(firstUrlField, 'https://maps.google.com/cn02');
    await tester.ensureVisible(find.text('Lưu cấu hình'));
    await tester.tap(find.text('Lưu cấu hình'));
    await tester.pumpAndSettle();

    expect(savedBranchId, 'br-2');
  });
}
