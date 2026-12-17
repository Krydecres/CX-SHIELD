import 'dart:async';
import 'dart:typed_data';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d4_10_retention_campaigns/retention_api.dart';
import 'package:cx_shield/features/d4_10_retention_campaigns/retention_campaigns_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final _events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => _events.stream;
}

class _FakeRetentionApi extends RetentionApi {
  _FakeRetentionApi() : super(ApiClient(baseUrl: 'http://localhost:8080'));

  final List<RetentionCampaign> _store = [
    const RetentionCampaign(
      id: 'camp-1',
      businessId: 'biz-1',
      name: 'Chúc mừng sinh nhật khách thân thiết',
      triggerType: 'BIRTHDAY',
      triggerDays: 0,
      channel: 'ZALO_OA',
      messageTemplate:
          'Chúc mừng sinh nhật {customer_name}! {brand_name} tặng bạn mã {voucher_code}.',
      rewardLabel: 'Voucher sinh nhật 20%',
      enabled: true,
      lastSentCount: 4,
      totalSentCount: 28,
    ),
    const RetentionCampaign(
      id: 'camp-2',
      businessId: 'biz-1',
      name: 'Quay lại sau 30 ngày chưa ghé',
      triggerType: 'INACTIVE_30_DAYS',
      triggerDays: 30,
      channel: 'SMS',
      messageTemplate:
          'Lâu rồi chưa gặp {customer_name}, ghé {brand_name} dùng mã {voucher_code} nhé!',
      rewardLabel: 'Giảm 50.000đ',
      enabled: true,
      lastSentCount: 2,
      totalSentCount: 15,
    ),
  ];

  bool exportCalled = false;
  bool createCalled = false;

  @override
  Future<RetentionCampaignList> listCampaigns(
    String businessId, {
    String? branchId,
  }) async {
    return RetentionCampaignList(
      items: List.of(_store),
      activeCount: _store.where((e) => e.enabled).length,
      totalSentCount: _store.fold(0, (sum, e) => sum + e.totalSentCount),
      canManage: true,
    );
  }

  @override
  Future<RetentionCampaign> createCampaign(
    String businessId,
    Map<String, dynamic> body,
  ) async {
    createCalled = true;
    final created = RetentionCampaign(
      id: 'camp-${_store.length + 1}',
      businessId: businessId,
      name: body['name'] as String,
      triggerType: body['triggerType'] as String,
      triggerDays: body['triggerDays'] as int,
      channel: body['channel'] as String,
      messageTemplate: body['messageTemplate'] as String,
      rewardLabel: body['rewardLabel'] as String?,
      enabled: body['enabled'] as bool? ?? true,
      lastSentCount: 0,
      totalSentCount: 0,
    );
    _store.add(created);
    return created;
  }

  @override
  Future<ExecuteCampaignResult> executeCampaign(
    String businessId,
    String campaignId, {
    required bool dryRun,
  }) async {
    return ExecuteCampaignResult(
      campaignId: campaignId,
      campaignName: 'Chúc mừng sinh nhật khách thân thiết',
      triggerType: 'BIRTHDAY',
      channel: 'ZALO_OA',
      dryRun: dryRun,
      matchedCount: 1,
      sentCount: dryRun ? 0 : 1,
      recipients: const [
        EligibleCustomerPreview(
          customerId: 'cust-1',
          customerName: 'Nguyễn Minh Anh',
          customerPhone: '0905111222',
          segment: 'PROMOTERS',
          matchReason: 'Sinh nhật hôm nay',
          voucherCode: 'BDAY-2026',
          renderedMessage:
              'Chúc mừng sinh nhật Nguyễn Minh Anh! Highland Coffee Q1 tặng bạn mã BDAY-2026.',
        ),
      ],
    );
  }

  @override
  Future<Uint8List> exportExcel(String businessId, {String? branchId}) async {
    exportCalled = true;
    return Uint8List.fromList([80, 75, 3, 4, 1, 2, 3, 4]);
  }
}

void main() {
  testWidgets(
    'SCRUM-304 (E9.3): D4-10 renders retention campaigns, previews recipients, creates campaign, and exports Excel',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 1600);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.reset);

      final session = SessionController(
        api: ApiClient(baseUrl: 'http://localhost:8080', accessToken: () => 'token'),
        auth: _FakeAuth(),
      );
      session.me = const Me(
        userId: 'u1',
        email: 'owner@example.com',
        fullName: 'Chủ cơ sở',
        onboarded: true,
        memberships: [
          Membership(
            id: 'mem-1',
            role: 'OWNER',
            business: Business(
              id: 'biz-1',
              brandName: 'Highland Coffee',
              displayName: 'Highland Coffee Q1',
              industry: 'FNB',
              phone: '0901234567',
              primaryColor: '#1E40AF',
            ),
          ),
        ],
      );

      final fakeApi = _FakeRetentionApi();
      String? savedFilename;

      await tester.pumpWidget(
        MaterialApp(
          theme: AppTheme.light(),
          home: Scaffold(
            body: RetentionCampaignsPage(
              session: session,
              api: fakeApi,
              onSaveExcel: (bytes, filename) async {
                savedFilename = filename;
                return bytes.isNotEmpty;
              },
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.text('Chúc mừng sinh nhật khách thân thiết'), findsOneWidget);
      expect(find.text('Quay lại sau 30 ngày chưa ghé'), findsOneWidget);

      // Preview recipients (dry-run)
      await tester.tap(find.byKey(const Key('retention_preview_camp-1')));
      await tester.pumpAndSettle();
      expect(find.byKey(const Key('retention_preview_panel')), findsOneWidget);
      expect(find.textContaining('Nguyễn Minh Anh'), findsWidgets);

      // Export Excel
      await tester.tap(find.byKey(const Key('retention_export_excel_btn')));
      await tester.pumpAndSettle();
      expect(fakeApi.exportCalled, isTrue);
      expect(savedFilename, 'retention-campaigns.xlsx');

      // Create new campaign
      await tester.tap(find.byKey(const Key('retention_create_btn')));
      await tester.pumpAndSettle();
      await tester.enterText(
        find.byKey(const Key('retention_name_field')),
        'Nhắc voucher VIP sắp hết hạn',
      );
      await tester.tap(find.byKey(const Key('retention_dialog_save_btn')));
      await tester.pumpAndSettle();

      expect(fakeApi.createCalled, isTrue);
      expect(find.text('Nhắc voucher VIP sắp hết hạn'), findsOneWidget);
    },
  );
}
