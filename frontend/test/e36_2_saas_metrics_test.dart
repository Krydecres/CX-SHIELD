import 'dart:async';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/e36_2_saas_metrics/saas_metrics_api.dart';
import 'package:cx_shield/features/e36_2_saas_metrics/saas_metrics_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => events.stream;
}

class FakeSaasApi extends SaasMetricsApi {
  FakeSaasApi({required this.metrics, this.assignments = const [], this.dashboardError})
      : super(ApiClient());

  final SaasMetrics metrics;
  final List<ChannelAssignment> assignments;
  final ApiException? dashboardError;
  final List<({String id, String channel})> assigned = [];

  @override
  Future<SaasMetrics> dashboard({int months = 6}) async {
    if (dashboardError != null) throw dashboardError!;
    return metrics;
  }

  @override
  Future<List<ChannelAssignment>> channels() async => assignments;

  @override
  Future<ChannelAssignment> assignChannel(String businessId, String channel, {String? note}) async {
    assigned.add((id: businessId, channel: channel));
    return ChannelAssignment(
      businessId: businessId,
      name: 'Maison Coffee',
      channel: channel,
      channelLabel: channel == 'ONLINE' ? 'Online' : 'Đối tác',
      note: note,
    );
  }
}

const _metrics = SaasMetrics(
  months: 6,
  summary: SaasMetricRow(month: '2026-12-01', plan: 'TOAN_HE', channel: 'DIRECT',
      channelLabel: 'Tổng hợp', mrr: 400000, newBusinesses: 2, churned: 1, churnRate: 33.33, arpu: 200000),
  rows: [
    SaasMetricRow(month: '2026-12-01', plan: 'Cơ bản', channel: 'ONLINE',
        channelLabel: 'Online', mrr: 300000, newBusinesses: 2, churned: 1, churnRate: 33.33, arpu: 150000),
    SaasMetricRow(month: '2026-12-01', plan: 'Nâng cao', channel: 'PARTNER',
        channelLabel: 'Đối tác', mrr: 100000, newBusinesses: 1, arpu: 100000),
  ],
  byPlan: {'Cơ bản': 300000, 'Nâng cao': 100000},
  byChannel: {'ONLINE': 300000, 'PARTNER': 100000},
  channelLabels: {'DIRECT': 'Trực tiếp', 'ONLINE': 'Online', 'PARTNER': 'Đối tác'},
);

void main() {
  const me = {
    'userId': 'u1',
    'email': 'ops@example.com',
    'onboarded': true,
    'memberships': [
      {'membershipId': 'm1', 'role': 'PLATFORM_ADMIN',
       'business': {'id': 'biz', 'brandName': 'Platform'}},
    ],
  };

  SessionController session() {
    final controller = SessionController(api: ApiClient(), auth: FakeAuth());
    controller.applyProfileForTesting(Me.fromJson(me));
    return controller;
  }

  Future<void> pumpPage(WidgetTester tester, SaasMetricsApi api) async {
    tester.view.physicalSize = const Size(1200, 1400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(MaterialApp(
      theme: AppTheme.light(),
      home: Scaffold(body: SaasMetricsPage(session: session(), api: api)),
    ));
    await tester.pumpAndSettle();
  }

  testWidgets('hiện MRR, churn và tách theo gói/kênh', (tester) async {
    await pumpPage(tester, FakeSaasApi(metrics: _metrics));

    expect(find.text('₫400.000'), findsWidgets);
    expect(find.text('33.3%'), findsOneWidget);
    expect(find.text('Theo gói'), findsOneWidget);
    expect(find.text('Theo kênh bán'), findsOneWidget);
    expect(find.text('Cơ bản'), findsWidgets);
    expect(find.text('Đối tác'), findsWidgets);
    expect(find.text('12/2026'), findsWidgets);
  });

  testWidgets('SCRUM-626 thẻ breakdown hiện nhãn, không hiện mã thô', (tester) async {
    const rawMetrics = SaasMetrics(
      summary: SaasMetricRow(month: '2026-12-01', plan: 'CHUA_CO_GOI', channel: 'DIRECT',
          channelLabel: 'Trực tiếp', mrr: 50000),
      rows: [
        SaasMetricRow(month: '2026-12-01', plan: 'CHUA_CO_GOI', channel: 'DIRECT',
            channelLabel: 'Trực tiếp', mrr: 50000),
      ],
      byPlan: {'CHUA_CO_GOI': 50000},
      byChannel: {'DIRECT': 30000, 'ONLINE': 20000},
      channelLabels: {'DIRECT': 'Trực tiếp', 'ONLINE': 'Online', 'PARTNER': 'Đối tác'},
    );

    await pumpPage(tester, FakeSaasApi(metrics: rawMetrics));

    expect(find.text('CHUA_CO_GOI'), findsNothing);
    expect(find.text('DIRECT'), findsNothing);
    expect(find.text('ONLINE'), findsNothing);
    expect(find.text('Chưa có gói'), findsWidgets);
    expect(find.text('Trực tiếp'), findsWidgets);
    expect(find.text('Online'), findsWidgets);
  });

  testWidgets('đổi kênh bán gọi API và hiện thông báo', (tester) async {
    final api = FakeSaasApi(
      metrics: _metrics,
      assignments: const [
        ChannelAssignment(businessId: 'b1', name: 'Maison Coffee', channel: 'ONLINE', channelLabel: 'Online'),
      ],
    );

    await pumpPage(tester, api);
    await tester.tap(find.byType(DropdownButtonFormField<String>));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Đối tác').last);
    await tester.pumpAndSettle();

    expect(api.assigned, [(id: 'b1', channel: 'PARTNER')]);
    expect(find.textContaining('Đã gán Đối tác'), findsOneWidget);
  });

  testWidgets('lỗi tải hiện banner thử lại', (tester) async {
    final api = FakeSaasApi(
      metrics: _metrics,
      dashboardError: ApiException(statusCode: 403, code: 'FORBIDDEN', message: 'Không có quyền xem chỉ số SaaS.'),
    );

    await pumpPage(tester, api);

    expect(find.text('Không có quyền xem chỉ số SaaS.'), findsOneWidget);
    expect(find.text('Thử lại'), findsOneWidget);
  });
}
