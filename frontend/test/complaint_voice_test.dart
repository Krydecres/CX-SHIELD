import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/core/theme/app_theme.dart';
import 'package:cx_shield/core/widgets/voice_file_picker.dart';
import 'package:cx_shield/features/d4_04_complaints/complaint_api.dart';
import 'package:cx_shield/features/d4_04_complaints/complaint_detail_page.dart';
import 'package:cx_shield/features/d4_04_complaints/complaint_models.dart';
import 'package:cx_shield/features/d4_04_complaints/complaints_page.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class _FakeAuth extends Fake implements GoTrueClient {
  final _events = StreamController<AuthState>.broadcast();

  @override
  Stream<AuthState> get onAuthStateChange => _events.stream;
}

class _FakeComplaintApi extends ComplaintApi {
  _FakeComplaintApi(super.api, {required this.currentItem, this.items = const []});

  ComplaintItem currentItem;
  List<ComplaintItem> items;
  int attachCalls = 0;
  int removeCalls = 0;

  @override
  Future<List<ComplaintItem>> list(String branchId) async => items;

  @override
  Future<ComplaintItem> get(String branchId, String feedbackId) async => currentItem;

  @override
  Future<List<ComplaintStaff>> listStaff(String businessId) async => const [];

  @override
  Future<List<ComplaintLog>> logs(String branchId, String feedbackId) async => const [];

  @override
  Future<ComplaintItem> attachVoice(
    String branchId,
    String feedbackId, {
    required Uint8List bytes,
    required String fileName,
    required String contentType,
    int? durationSeconds,
    String? transcriptText,
  }) async {
    attachCalls++;
    currentItem = ComplaintItem(
      id: currentItem.id,
      branchId: currentItem.branchId,
      responseId: currentItem.responseId,
      starRating: currentItem.starRating,
      status: currentItem.status,
      urgentCallback: currentItem.urgentCallback,
      commentText: currentItem.commentText,
      voiceRecordUrl: '/uploads/voices/$fileName',
      voiceDurationSeconds: durationSeconds ?? 75,
      sttStatus: 'PENDING',
    );
    return currentItem;
  }

  @override
  Future<ComplaintItem> removeVoice(String branchId, String feedbackId) async {
    removeCalls++;
    currentItem = ComplaintItem(
      id: currentItem.id,
      branchId: currentItem.branchId,
      responseId: currentItem.responseId,
      starRating: currentItem.starRating,
      status: currentItem.status,
      urgentCallback: currentItem.urgentCallback,
      commentText: currentItem.commentText,
      voiceRecordUrl: null,
      voiceDurationSeconds: null,
      sttStatus: 'NONE',
    );
    return currentItem;
  }
}

SessionController _buildSession({String role = 'BRANCH_MANAGER'}) {
  final client = MockClient((_) async => http.Response.bytes(utf8.encode('[]'), 200));
  final controller = SessionController(
    api: ApiClient(baseUrl: 'http://api', accessToken: () => 'token', httpClient: client),
    auth: _FakeAuth(),
  );
  controller.me = Me.fromJson({
    'userId': 'u1',
    'onboarded': true,
    'memberships': [
      {
        'membershipId': 'm1',
        'role': role,
        'business': {'id': 'biz-1', 'brandName': 'Maison'},
      },
    ],
  });
  controller.branches = const [Branch(id: 'br-1', businessId: 'biz-1', code: 'CN01', name: 'Quận 1')];
  controller.selectedBranch = controller.branches.first;
  controller.status = SessionStatus.ready;
  return controller;
}

void main() {
  test('ComplaintItem parses voiceRecordUrl and voiceDurationSeconds', () {
    final item = ComplaintItem.fromJson({
      'id': 'f-1',
      'branchId': 'br-1',
      'responseId': 'r-1',
      'starRating': 1,
      'status': 'NEW',
      'urgentCallback': true,
      'voiceRecordUrl': '/uploads/voices/evidence.webm',
      'voiceDurationSeconds': 85,
      'sttStatus': 'COMPLETED',
    });

    expect(item.hasVoiceRecording, isTrue);
    expect(item.voiceRecordUrl, '/uploads/voices/evidence.webm');
    expect(item.voiceDurationSeconds, 85);
  });

  testWidgets('D4-05 manager can attach, download and remove CRM voice evidence', (tester) async {
    final session = _buildSession(role: 'BRANCH_MANAGER');
    final api = _FakeComplaintApi(
      session.api,
      currentItem: const ComplaintItem(
        id: 'f-1',
        branchId: 'br-1',
        responseId: 'r-1',
        starRating: 2,
        status: 'NEW',
        urgentCallback: false,
        commentText: 'Thái độ phục vụ chưa tốt',
      ),
    );
    Uri? openedUri;

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(
          body: ComplaintDetailPage(
            session: session,
            feedbackId: 'f-1',
            api: api,
            pickVoiceFile: () async => PickedVoiceFile(
              bytes: Uint8List.fromList([1, 2, 3, 4]),
              fileName: 'evidence.webm',
              contentType: 'audio/webm',
            ),
            openVoiceUrl: (uri) async {
              openedUri = uri;
              return true;
            },
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('complaint-voice-crm-section')), findsOneWidget);
    expect(find.text('Đính kèm tệp ghi âm'), findsOneWidget);

    await tester.tap(find.byKey(const Key('complaint-voice-upload-button')));
    await tester.pumpAndSettle();

    expect(api.attachCalls, 1);
    expect(find.byKey(const Key('complaint-voice-player')), findsOneWidget);
    expect(find.text('Thời lượng: 01:15'), findsOneWidget);

    await tester.ensureVisible(find.byKey(const Key('complaint-voice-download-button')));
    await tester.tap(find.byKey(const Key('complaint-voice-download-button')));
    await tester.pumpAndSettle();
    expect(openedUri?.path, endsWith('/uploads/voices/evidence.webm'));

    await tester.ensureVisible(find.byKey(const Key('complaint-voice-delete-button')));
    await tester.tap(find.byKey(const Key('complaint-voice-delete-button')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const Key('complaint-voice-delete-confirm-button')));
    await tester.pumpAndSettle();

    expect(api.removeCalls, 1);
    expect(find.byKey(const Key('complaint-voice-player')), findsNothing);
    expect(find.text('Đính kèm tệp ghi âm'), findsOneWidget);
  });

  testWidgets('D4-05 hides voice upload/remove buttons for non-manager staff', (tester) async {
    final session = _buildSession(role: 'STAFF');
    final api = _FakeComplaintApi(
      session.api,
      currentItem: const ComplaintItem(
        id: 'f-2',
        branchId: 'br-1',
        responseId: 'r-2',
        starRating: 1,
        status: 'NEW',
        urgentCallback: true,
        voiceRecordUrl: '/uploads/voices/staff-view.mp3',
        voiceDurationSeconds: 20,
      ),
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(
          body: ComplaintDetailPage(
            session: session,
            feedbackId: 'f-2',
            api: api,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('complaint-voice-player')), findsOneWidget);
    expect(find.byKey(const Key('complaint-voice-download-button')), findsOneWidget);
    expect(find.byKey(const Key('complaint-voice-upload-button')), findsNothing);
    expect(find.byKey(const Key('complaint-voice-delete-button')), findsNothing);
  });

  testWidgets('D4-04 shows voice badge and filters complaints with voice recordings', (tester) async {
    final session = _buildSession(role: 'OWNER');
    final api = _FakeComplaintApi(
      session.api,
      currentItem: const ComplaintItem(
        id: 'f-1',
        responseId: 'r-1',
        starRating: 2,
        status: 'NEW',
        urgentCallback: false,
      ),
      items: const [
        ComplaintItem(
          id: 'f-voice',
          branchId: 'br-1',
          responseId: 'r-1',
          starRating: 1,
          status: 'NEW',
          urgentCallback: true,
          tableCode: 'Bàn 01',
          voiceRecordUrl: '/uploads/voices/call.webm',
        ),
        ComplaintItem(
          id: 'f-text',
          branchId: 'br-1',
          responseId: 'r-2',
          starRating: 3,
          status: 'NEW',
          urgentCallback: false,
          tableCode: 'Bàn 02',
        ),
      ],
    );

    await tester.pumpWidget(
      MaterialApp(
        theme: AppTheme.light(),
        home: Scaffold(
          body: ComplaintsPage(session: session, api: api),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('complaint-voice-badge-f-voice')), findsOneWidget);
    expect(find.text('Bàn 01'), findsOneWidget);
    expect(find.text('Bàn 02'), findsOneWidget);

    await tester.tap(find.byKey(const Key('complaints-voice-filter-chip')));
    await tester.pumpAndSettle();

    expect(find.text('Bàn 01'), findsOneWidget);
    expect(find.text('Bàn 02'), findsNothing);
  });
}
