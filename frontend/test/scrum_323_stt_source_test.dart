import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/services/survey_api_service.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/features/d4_04_complaints/complaint_api.dart';
import 'package:cx_shield/features/d4_04_complaints/complaint_detail_page.dart';
import 'package:cx_shield/features/d4_04_complaints/complaint_models.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => events.stream;
}

class _FakeComplaintApi extends ComplaintApi {
  _FakeComplaintApi(this.item) : super(ApiClient(baseUrl: 'http://api.test', accessToken: () => 't'));

  final ComplaintItem item;

  @override
  Future<ComplaintItem> get(String branchId, String feedbackId) async => item;

  @override
  Future<List<ComplaintStaff>> listStaff(String businessId) async => const [];
}

/// SCRUM-323: [E20.2] Kiểm thử mã nguồn chuyển giọng nói thành chữ (STT) — Frontend.
/// Story cha: SCRUM-170 | Task code: SCRUM-263.
void main() {
  SessionController createSession() {
    final controller = SessionController(
      api: ApiClient(baseUrl: 'http://api.test', accessToken: () => 'mgr-jwt'),
      auth: _FakeAuth(),
    );
    controller.me = Me.fromJson({
      'userId': 'u-mgr',
      'onboarded': true,
      'memberships': [
        {
          'membershipId': 'm-1',
          'role': 'OWNER',
          'business': {'id': 'biz-1', 'brandName': 'Maison Coffee'},
        },
      ],
    });
    controller.branches = const [
      Branch(id: 'br-1', businessId: 'biz-1', code: 'CN01', name: 'Quận 1'),
    ];
    controller.selectedBranch = controller.branches.first;
    controller.status = SessionStatus.ready;
    return controller;
  }

  testWidgets('TC-06: D4-05 ComplaintDetailPage hiển thị Bản chuyển giọng nói thành chữ khi có transcriptText',
      (tester) async {
    tester.view.physicalSize = const Size(1440, 1200);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final item = ComplaintItem.fromJson({
      'id': 'fb-1',
      'branchId': 'br-1',
      'responseId': 'resp-1',
      'starRating': 2,
      'status': 'NEW',
      'urgentCallback': false,
      'commentText': 'Món ra chậm',
      'transcriptText': 'Bản chữ STT tiếng Việt đầy đủ',
      'sttStatus': 'COMPLETED',
    });

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(
          body: ComplaintDetailPage(
            session: createSession(),
            feedbackId: 'fb-1',
            api: _FakeComplaintApi(item),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Bản chuyển giọng nói thành chữ'), findsOneWidget);
    expect(find.text('Bản chữ STT tiếng Việt đầy đủ'), findsOneWidget);
  });

  testWidgets('TC-07: D4-05 ComplaintDetailPage ẩn mục Bản chuyển giọng nói thành chữ khi transcriptText null',
      (tester) async {
    tester.view.physicalSize = const Size(1440, 1200);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final item = ComplaintItem.fromJson({
      'id': 'fb-2',
      'branchId': 'br-1',
      'responseId': 'resp-2',
      'starRating': 2,
      'status': 'NEW',
      'urgentCallback': false,
      'commentText': 'Góp ý nhập tay bình thường',
      'transcriptText': null,
      'sttStatus': 'NONE',
    });

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(
          body: ComplaintDetailPage(
            session: createSession(),
            feedbackId: 'fb-2',
            api: _FakeComplaintApi(item),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.text('Bản chuyển giọng nói thành chữ'), findsNothing);
    expect(find.text('Góp ý nhập tay bình thường'), findsOneWidget);
  });

  test('TC-08: SurveyApiService.submitFeedback trim transcriptText hợp lệ và bỏ qua khi rỗng', () async {
    final sentPayloads = <Map<String, dynamic>>[];
    final client = MockClient((req) async {
      sentPayloads.add(jsonDecode(req.body) as Map<String, dynamic>);
      return http.Response(jsonEncode({'success': true, 'data': {'feedbackId': 'f1'}}), 200);
    });
    final api = SurveyApiService(client: client);

    await api.submitFeedback(
      responseId: 'r-1',
      commentText: 'Góp ý tay',
      consentToContact: false,
      transcriptText: '   ',
    );
    await api.submitFeedback(
      responseId: 'r-2',
      commentText: 'Góp ý giọng nói',
      consentToContact: false,
      transcriptText: '  Bản chữ STT  ',
    );

    expect(sentPayloads[0].containsKey('transcriptText'), isFalse);
    expect(sentPayloads[1]['transcriptText'], 'Bản chữ STT');
  });
}
