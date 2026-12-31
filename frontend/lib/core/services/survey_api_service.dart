import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:http_parser/http_parser.dart';

import '../constants/api_constants.dart';
import '../models/ab_variant_model.dart';
import '../models/feedback_response_model.dart';
import '../models/rate_result_model.dart';
import '../models/referral_model.dart';
import '../models/survey_init_model.dart';

class SurveyApiService {
  final http.Client _client;

  SurveyApiService({http.Client? client}) : _client = client ?? http.Client();

  /// Quét mã QR nhận diện cơ sở và tạo survey_session (< 1s)
  /// [refCode]: mã giới thiệu trong link chia sẻ, để thống kê giới thiệu đếm được lượt này.
  Future<SurveyInitModel> initSurvey(String qrCode, {String? refCode}) async {
    final sanitizedCode = qrCode.trim().isEmpty ? 'MC-B04' : qrCode.trim();
    final ref = refCode?.trim() ?? '';
    final query = ref.isEmpty ? '' : '?ref=${Uri.encodeQueryComponent(ref)}';
    final url = Uri.parse('${ApiConstants.surveyQrEndpoint}/$sanitizedCode$query');

    final response = await _client
        .get(url, headers: {'Accept': 'application/json'})
        .timeout(ApiConstants.timeout);

    if (response.statusCode == 200) {
      final decoded = json.decode(utf8.decode(response.bodyBytes));
      if (decoded['success'] == true && decoded['data'] != null) {
        return SurveyInitModel.fromJson(
          decoded['data'] as Map<String, dynamic>,
        );
      }
    }
    throw Exception('Không thể khởi tạo khảo sát: HTTP ${response.statusCode}');
  }

  /// Phiên bản A/B đang chạy cho lượt khảo sát này; null khi cơ sở không có thử nghiệm.
  Future<AbVariantModel?> assignAbVariant(SurveyInitModel survey) async {
    final businessId = survey.businessId;
    if (businessId == null || businessId.isEmpty) return null;
    final url = Uri.parse('${ApiConstants.baseUrl}/public/ab-tests/$businessId/assign').replace(
      queryParameters: {'visitorKey': survey.sessionId, 'branchId': ?survey.branchId},
    );
    final response = await _client.post(url, headers: {'Accept': 'application/json'}).timeout(ApiConstants.timeout);
    if (response.statusCode != 200) return null;
    final decoded = json.decode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>;
    final variant = decoded['assignedVariant'];
    return variant is Map<String, dynamic> ? AbVariantModel.fromJson(variant) : null;
  }

  /// Ghi nhận SURVEY_COMPLETED hoặc GOOGLE_CLICKED; lỗi đo lường không được làm gián đoạn khách.
  Future<void> recordAbEvent(AbVariantModel? variant, String eventType) async {
    if (variant == null) return;
    try {
      await _client
          .post(Uri.parse('${ApiConstants.baseUrl}/public/ab-tests/variants/${variant.id}/event?eventType=$eventType'))
          .timeout(ApiConstants.timeout);
    } catch (_) {}
  }

  /// Gửi đánh giá 1 - 5 sao và nhận phân luồng cảm xúc
  Future<RateResultModel> submitRating({
    required String sessionId,
    required int starRating,
  }) async {
    final url = Uri.parse(ApiConstants.surveyRateEndpoint);
    final body = json.encode({
      'sessionId': sessionId.isNotEmpty
          ? sessionId
          : '00000000-0000-0000-0000-000000000000',
      'starRating': starRating,
    });

    final response = await _client
        .post(
          url,
          headers: {
            'Content-Type': 'application/json',
            'Accept': 'application/json',
          },
          body: body,
        )
        .timeout(ApiConstants.timeout);

    if (response.statusCode == 200) {
      final decoded = json.decode(utf8.decode(response.bodyBytes));
      if (decoded['success'] == true && decoded['data'] != null) {
        return RateResultModel.fromJson(
          decoded['data'] as Map<String, dynamic>,
        );
      }
    }
    throw Exception('Gửi đánh giá thất bại: HTTP ${response.statusCode}');
  }

  /// E1.3: Lấy danh sách chủ đề góp ý gợi ý (Feedback Topics)
  Future<List<Map<String, dynamic>>> getFeedbackTopics({String? sessionId}) async {
    final query = sessionId == null || sessionId.isEmpty ? '' : '?sessionId=$sessionId';
    final url = Uri.parse('${ApiConstants.feedbackEndpoint}/topics$query');
    final response = await _client
        .get(url, headers: {'Accept': 'application/json'})
        .timeout(ApiConstants.timeout);

    if (response.statusCode == 200) {
      final decoded = json.decode(utf8.decode(response.bodyBytes));
      if (decoded['success'] == true && decoded['data'] is List) {
        return (decoded['data'] as List)
            .map((e) => Map<String, dynamic>.from(e as Map))
            .toList();
      }
    }
    throw Exception('Không thể lấy chủ đề góp ý: HTTP ${response.statusCode}');
  }

  /// SCRUM-601: Upload file ghi âm góp ý (Blob từ MediaRecorder) lên Spring Boot backend
  /// `POST /api/v1/feedbacks/voice-upload` (multipart field `file`), nhận `voiceRecordUrl`
  /// dạng `/uploads/voices/{uuid}.{ext}` để gửi kèm khi submit feedback.
  Future<String> uploadVoiceRecording({
    required List<int> bytes,
    required String fileName,
    String? mimeType,
  }) async {
    final request = http.MultipartRequest(
      'POST',
      Uri.parse('${ApiConstants.feedbackEndpoint}/voice-upload'),
    );
    final cleanMime =
        mimeType?.split(';').first.trim().toLowerCase();
    request.files.add(
      http.MultipartFile.fromBytes(
        'file',
        bytes,
        filename: fileName,
        contentType: (cleanMime == null || cleanMime.isEmpty)
            ? null
            : MediaType.parse(cleanMime),
      ),
    );

    final streamed = await _client.send(request).timeout(ApiConstants.timeout);
    final bodyBytes = await streamed.stream.toBytes();
    dynamic decoded;
    try {
      decoded = json.decode(utf8.decode(bodyBytes));
    } catch (_) {
      decoded = null;
    }

    if (streamed.statusCode == 200 && decoded is Map<String, dynamic>) {
      final data = decoded['data'];
      final url = (data is Map<String, dynamic>
              ? data['voiceRecordUrl']
              : decoded['voiceRecordUrl'])
          ?.toString();
      if (url != null && url.isNotEmpty) {
        return url;
      }
    }

    final message = decoded is Map<String, dynamic>
        ? decoded['message']?.toString()
        : null;
    throw Exception(
      message != null && message.isNotEmpty
          ? message
          : 'Tải file ghi âm thất bại (mã ${streamed.statusCode}). Vui lòng thử lại.',
    );
  }

  /// E1.3: Gửi form góp ý riêng nội bộ tới quản lý
  Future<FeedbackResponseModel> submitFeedback({
    required String responseId,
    required String commentText,
    String? customerPhone,
    required bool consentToContact,
    bool isUrgentCallback = false,
    String? transcriptText,
    String? voiceRecordUrl,
    String? sttStatus,
    int? voiceDurationSeconds,
    List<String>? topicIds,
    String? recaptchaToken,
  }) async {
    final url = Uri.parse(ApiConstants.feedbackEndpoint);
    final body = json.encode({
      'responseId': responseId.isNotEmpty
          ? responseId
          : '00000000-0000-0000-0000-000000000000',
      'commentText': commentText,
      'customerPhone':
          (customerPhone != null && customerPhone.trim().isNotEmpty)
          ? customerPhone.trim()
          : null,
      'consentToContact': consentToContact,
      'isUrgentCallback': isUrgentCallback,
      if (transcriptText != null && transcriptText.trim().isNotEmpty)
        'transcriptText': transcriptText.trim(),
      if (voiceRecordUrl != null && voiceRecordUrl.trim().isNotEmpty)
        'voiceRecordUrl': voiceRecordUrl.trim(),
      if (sttStatus != null && sttStatus.trim().isNotEmpty)
        'sttStatus': sttStatus.trim().toUpperCase(),
      if (voiceDurationSeconds != null)
        'voiceDurationSeconds': voiceDurationSeconds,
      if (topicIds != null && topicIds.isNotEmpty) 'topicIds': topicIds,
      if (recaptchaToken != null && recaptchaToken.isNotEmpty)
        'recaptchaToken': recaptchaToken,
    });

    try {
      final response = await _client
          .post(
            url,
            headers: {
              'Content-Type': 'application/json',
              'Accept': 'application/json',
            },
            body: body,
          )
          .timeout(ApiConstants.timeout);

      if (response.statusCode == 200) {
        final decoded = json.decode(utf8.decode(response.bodyBytes));
        if (decoded is Map<String, dynamic> &&
            decoded['success'] == true &&
            decoded['data'] != null) {
          return FeedbackResponseModel.fromJson(
            decoded['data'] as Map<String, dynamic>,
          );
        }

        final msg = decoded is Map<String, dynamic>
            ? decoded['message']?.toString()
            : null;
        throw Exception(
          msg != null && msg.isNotEmpty
              ? msg
              : 'Gửi góp ý thất bại. Vui lòng thử lại.',
        );
      }

      String? serverMessage;
      try {
        final decoded = json.decode(utf8.decode(response.bodyBytes));
        if (decoded is Map<String, dynamic>) {
          serverMessage = decoded['message']?.toString();
        }
      } catch (_) {}

      throw Exception(
        serverMessage != null && serverMessage.isNotEmpty
            ? serverMessage
            : 'Gửi góp ý thất bại (mã ${response.statusCode}). Vui lòng thử lại.',
      );
    } on Exception {
      rethrow;
    } catch (e) {
      throw Exception(
        'Không thể kết nối máy chủ. Vui lòng kiểm tra mạng và thử lại.',
      );
    }
  }

  Future<FeedbackResponseModel> requestUrgentCallback({
    required String responseId,
    required String customerPhone,
  }) async {
    final response = await _client
        .post(
          Uri.parse('${ApiConstants.feedbackEndpoint}/urgent-callback'),
          headers: {
            'Content-Type': 'application/json',
            'Accept': 'application/json',
          },
          body: json.encode({
            'responseId': responseId,
            'customerPhone': customerPhone.trim(),
          }),
        )
        .timeout(ApiConstants.timeout);

    final decoded = json.decode(utf8.decode(response.bodyBytes));
    if (response.statusCode == 200 &&
        decoded is Map<String, dynamic> &&
        decoded['success'] == true &&
        decoded['data'] is Map<String, dynamic>) {
      return FeedbackResponseModel.fromJson(
        decoded['data'] as Map<String, dynamic>,
      );
    }

    final message = decoded is Map<String, dynamic>
        ? decoded['message']?.toString()
        : null;
    throw Exception(
      message != null && message.isNotEmpty
          ? message
          : 'Không thể gửi yêu cầu gọi lại (mã ${response.statusCode}). Vui lòng thử lại.',
    );
  }

  /// E1.2: Ghi nhận chuyển hướng khách 4-5 sao sang Google Maps (redirect_clicked_at)
  Future<String> recordGoogleRedirect({required String responseId}) async {
    final url = Uri.parse(ApiConstants.googleRedirectEndpoint);
    final body = json.encode({
      'responseId': responseId.isNotEmpty
          ? responseId
          : '00000000-0000-0000-0000-000000000000',
    });

    final response = await _client
        .post(
          url,
          headers: {
            'Content-Type': 'application/json',
            'Accept': 'application/json',
          },
          body: body,
        )
        .timeout(ApiConstants.timeout);

    if (response.statusCode == 200) {
      final decoded = json.decode(utf8.decode(response.bodyBytes));
      if (decoded['success'] == true && decoded['data'] != null) {
        final reviewUrl = decoded['data']['reviewDirectUrl'] as String?;
        if (reviewUrl != null && reviewUrl.isNotEmpty) {
          return reviewUrl;
        }
      }
    }
    throw Exception('Không thể ghi nhận chuyển hướng Google: HTTP ${response.statusCode}');
  }

  /// E1.4: Ghi nhận chuyển hướng đánh giá công khai Google Maps (chống review gating)
  Future<String> recordPublicBypass({required String responseId}) async {
    final url = Uri.parse(ApiConstants.publicReviewBypassEndpoint);
    final body = json.encode({
      'responseId': responseId.isNotEmpty
          ? responseId
          : '00000000-0000-0000-0000-000000000000',
    });

    final response = await _client
        .post(
          url,
          headers: {
            'Content-Type': 'application/json',
            'Accept': 'application/json',
          },
          body: body,
        )
        .timeout(ApiConstants.timeout);

    if (response.statusCode == 200) {
      final decoded = json.decode(utf8.decode(response.bodyBytes));
      if (decoded['success'] == true && decoded['data'] != null) {
        final reviewUrl = decoded['data']['reviewDirectUrl'] as String?;
        if (reviewUrl != null && reviewUrl.isNotEmpty) {
          return reviewUrl;
        }
      }
    }
    throw Exception('Không thể ghi nhận chuyển hướng công khai: HTTP ${response.statusCode}');
  }

  /// E25.1: Tạo hoặc lấy link giới thiệu bạn bè sau khi hoàn thành khảo sát (M2-03)
  Future<ReferralModel> getOrCreateReferral({required String sessionId}) async {
    final url = Uri.parse(
      '${ApiConstants.baseUrl}/surveys/$sessionId/referral',
    );
    final response = await _client
        .post(
          url,
          headers: {
            'Content-Type': 'application/json',
            'Accept': 'application/json',
          },
        )
        .timeout(ApiConstants.timeout);

    final decoded = json.decode(utf8.decode(response.bodyBytes));
    if (response.statusCode == 200 &&
        decoded['success'] == true &&
        decoded['data'] != null) {
      return ReferralModel.fromJson(decoded['data'] as Map<String, dynamic>);
    }

    final message =
        decoded['message']?.toString() ?? 'Không thể tạo link giới thiệu';
    throw Exception(message);
  }
}
