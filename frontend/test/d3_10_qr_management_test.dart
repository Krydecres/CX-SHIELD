import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/features/d3_10_qr_management/qr_management_api.dart';
import 'package:cx_shield/features/d3_10_qr_management/qr_management_models.dart';
import 'package:cx_shield/features/d3_10_qr_management/qr_management_page.dart';

class _FakeQrManagementApi extends QrManagementApi {
  _FakeQrManagementApi() : super(ApiClient());

  bool shouldFailLoad = false;
  int regenerateCount = 0;
  int statusToggleCount = 0;

  final List<QrManagementItem> items = [
    const QrManagementItem(
      id: '1',
      branchId: 'b0eebc99-9c0b-4ef8-bb6d-6bb9bd380a22',
      code: 'MC-B04',
      type: 'TABLE',
      name: 'Bàn 04',
      status: 'ACTIVE',
      targetUrl: 'https://cxshield.vn/survey?qr=MC-B04',
    ),
    const QrManagementItem(
      id: '2',
      branchId: 'b0eebc99-9c0b-4ef8-bb6d-6bb9bd380a22',
      code: 'MC-KHU01',
      type: 'AREA',
      name: 'Khu VIP',
      status: 'ACTIVE',
      targetUrl: 'https://cxshield.vn/survey?qr=MC-KHU01',
    ),
  ];

  @override
  Future<List<QrManagementItem>> getQrCodes({
    String? branchId,
    String? type,
    String? status,
    String? keyword,
  }) async {
    if (shouldFailLoad) {
      throw Exception('Lỗi tải danh sách QR');
    }
    return items.where((e) {
      if (type != null && type != 'ALL' && e.type != type) return false;
      if (status != null && status != 'ALL' && e.status != status) return false;
      return true;
    }).toList();
  }

  @override
  Future<QrManagementItem> createQrCode({
    required String branchId,
    required String type,
    required String name,
    String? code,
    String? membershipId,
    String? shiftId,
  }) async {
    final resolvedCode = (code != null && code.trim().isNotEmpty) ? code.trim() : 'MC-NEW01';
    final created = QrManagementItem(
      id: '${items.length + 1}',
      branchId: branchId,
      code: resolvedCode,
      type: type,
      name: name,
      status: 'ACTIVE',
      targetUrl: 'https://cxshield.vn/survey?qr=$resolvedCode',
      membershipId: membershipId,
      shiftId: shiftId,
    );
    items.add(created);
    return created;
  }

  @override
  Future<QrManagementItem> updateStatus({required String id, required String status}) async {
    statusToggleCount++;
    final idx = items.indexWhere((e) => e.id == id);
    final old = items[idx];
    final updated = QrManagementItem(
      id: old.id,
      branchId: old.branchId,
      code: old.code,
      type: old.type,
      name: old.name,
      status: status,
      targetUrl: old.targetUrl,
    );
    items[idx] = updated;
    return updated;
  }

  @override
  Future<QrManagementItem> regenerateQrCode(String id) async {
    regenerateCount++;
    return items.first;
  }
}

void main() {
  testWidgets('D3-10 renders list, filters, creates QR, and handles error/retry', (tester) async {
    final auth = GoTrueClient(url: 'http://localhost', headers: {});
    final session = SessionController(
      api: ApiClient(),
      auth: auth,
    );
    final fakeApi = _FakeQrManagementApi();

    await tester.pumpWidget(
      MaterialApp(
        home: D310QrManagementPage(session: session, api: fakeApi),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Quản lý mã QR (D3-10)'), findsOneWidget);
    expect(find.text('Bàn 04 (MC-B04)'), findsOneWidget);
    expect(find.text('Khu VIP (MC-KHU01)'), findsOneWidget);

    // Open Create Dialog & test validation
    await tester.tap(find.text('Tạo mã QR'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Tạo QR'));
    await tester.pumpAndSettle();
    expect(find.text('Vui lòng nhập tên đối tượng'), findsOneWidget);

    // Fill name & submit
    await tester.enterText(
      find.descendant(of: find.byType(AlertDialog), matching: find.byType(TextField)).first,
      'Bàn 05',
    );
    await tester.tap(find.text('Tạo QR'));
    await tester.pumpAndSettle();
    expect(find.text('Bàn 05 (MC-NEW01)'), findsOneWidget);

    // Test error + retry
    fakeApi.shouldFailLoad = true;
    await tester.tap(find.byIcon(Icons.search));
    await tester.pumpAndSettle();
    expect(find.text('Thử lại'), findsOneWidget);

    fakeApi.shouldFailLoad = false;
    await tester.tap(find.text('Thử lại'));
    await tester.pumpAndSettle();
    expect(find.text('Bàn 04 (MC-B04)'), findsOneWidget);

    auth.stopAutoRefresh();
    auth.dispose();
  });
}
