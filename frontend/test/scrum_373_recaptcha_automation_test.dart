import 'dart:convert';

import 'package:cx_shield/core/services/survey_api_service.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

/// SCRUM-373: [E19.3] Kiểm thử tự động (qa-auto) truyền recaptchaToken trên Frontend.
/// Story cha: SCRUM-168 | Task code: SCRUM-279.
void main() {
  test('TC-03: Automation SurveyApiService gửi kèm recaptchaToken khi có và bỏ qua khi null', () async {
    final payloads = <Map<String, dynamic>>[];
    final api = SurveyApiService(
      client: MockClient((req) async {
        payloads.add(jsonDecode(req.body) as Map<String, dynamic>);
        return http.Response(jsonEncode({'success': true, 'data': {'feedbackId': 'fb-1'}}), 200);
      }),
    );

    await api.submitFeedback(
      responseId: 'r-1',
      commentText: 'Góp ý có token',
      consentToContact: false,
      recaptchaToken: 'v3-token-abc',
    );
    await api.submitFeedback(
      responseId: 'r-2',
      commentText: 'Góp ý không token',
      consentToContact: false,
    );

    expect(payloads[0]['recaptchaToken'], 'v3-token-abc');
    expect(payloads[1].containsKey('recaptchaToken'), isFalse);
  });
}
