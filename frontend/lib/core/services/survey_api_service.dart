import 'dart:convert';

import 'package:http/http.dart' as http;

import '../constants/api_constants.dart';
import '../models/feedback_response_model.dart';
import '../models/rate_result_model.dart';
import '../models/referral_model.dart';
import '../models/survey_init_model.dart';

class SurveyApiService {
  final http.Client _client;

  SurveyApiService({http.Client? client}) : _client = client ?? http.Client();

  /// Quét mã QR nhận diện cơ sở và tạo survey_session (< 1s)
  Future<SurveyInitModel> initSurvey(String qrCode) async {
    final sanitizedCode = qrCode.trim().isEmpty ? 'MC-B04' : qrCode.trim();
    final url = Uri.parse('${ApiConstants.surveyQrEndpoint}/$sanitizedCode');

    try {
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
    } catch (_) {
      // Fallback lập tức để đảm bảo thời gian tải dưới 1 giây ngay cả khi mạng lag
    }

    return SurveyInitModel.fallback(sanitizedCode);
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
        if (decoded['success'] == true && decoded['data'] != null) {
          return RateResultModel.fromJson(
            decoded['data'] as Map<String, dynamic>,
          );
        }
      }
    } catch (_) {
      // Local decision fallback nếu backend chưa kết nối
    }

    final isPositive = starRating >= 4;
    return RateResultModel(
      responseId: 'local-${DateTime.now().millisecondsSinceEpoch}',
      sessionId: sessionId,
      starRating: starRating,
      sentimentGroup: isPositive ? 'POSITIVE' : 'NEGATIVE',
      targetScreen: isPositive ? 'M1-02' : 'M1-04',
      allowUrgentCall: starRating == 1,
      message: isPositive
          ? 'Cảm ơn bạn đã hài lòng! Hãy chia sẻ trải nghiệm tuyệt vời lên Google Maps.'
          : (starRating == 1
                ? 'Rất tiếc vì bạn chưa hài lòng. Hãy để lại góp ý hoặc gọi trực tiếp quản lý để được hỗ trợ ngay tại bàn.'
                : 'Rất tiếc vì trải nghiệm chưa trọn vẹn. Hãy góp ý để chúng tôi cải thiện ngay nhé.'),
      hotline: '02838221122',
    );
  }

  /// E1.3: Lấy danh sách chủ đề góp ý gợi ý (Feedback Topics)
  Future<List<Map<String, dynamic>>> getFeedbackTopics() async {
    final url = Uri.parse('${ApiConstants.feedbackEndpoint}/topics');
    try {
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
    } catch (_) {
      // Fallback
    }

    return const [
      {
        'id': 'e1eebc99-9c0b-4ef8-bb6d-6bb9bd380001',
        'name': 'Món ăn / Đồ uống',
      },
      {'id': 'e1eebc99-9c0b-4ef8-bb6d-6bb9bd380002', 'name': 'Thái độ phục vụ'},
      {
        'id': 'e1eebc99-9c0b-4ef8-bb6d-6bb9bd380003',
        'name': 'Thời gian chờ món',
      },
      {
        'id': 'e1eebc99-9c0b-4ef8-bb6d-6bb9bd380004',
        'name': 'Không gian & Vệ sinh',
      },
      {
        'id': 'e1eebc99-9c0b-4ef8-bb6d-6bb9bd380005',
        'name': 'Giá cả & Hóa đơn',
      },
    ];
  }

  /// E1.3: Gửi form góp ý riêng nội bộ tới quản lý
  Future<FeedbackResponseModel> submitFeedback({
    required String responseId,
    required String commentText,
    String? customerPhone,
    required bool consentToContact,
    bool isUrgentCallback = false,
    String? transcriptText,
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
    const defaultGoogleReviewUrl =
        'https://search.google.com/local/writereview?placeid=ChIJ1234567890abcdef';
    final url = Uri.parse(ApiConstants.googleRedirectEndpoint);
    final body = json.encode({
      'responseId': responseId.isNotEmpty
          ? responseId
          : '00000000-0000-0000-0000-000000000000',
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
        if (decoded['success'] == true && decoded['data'] != null) {
          final reviewUrl = decoded['data']['reviewDirectUrl'] as String?;
          if (reviewUrl != null && reviewUrl.isNotEmpty) {
            return reviewUrl;
          }
        }
      }
    } catch (_) {
      // Fallback
    }

    return defaultGoogleReviewUrl;
  }

  /// E1.4: Ghi nhận chuyển hướng đánh giá công khai Google Maps (chống review gating)
  Future<String> recordPublicBypass({required String responseId}) async {
    const defaultGoogleReviewUrl =
        'https://search.google.com/local/writereview?placeid=ChIJ1234567890abcdef';
    final url = Uri.parse(ApiConstants.publicReviewBypassEndpoint);
    final body = json.encode({
      'responseId': responseId.isNotEmpty
          ? responseId
          : '00000000-0000-0000-0000-000000000000',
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
        if (decoded['success'] == true && decoded['data'] != null) {
          final reviewUrl = decoded['data']['reviewDirectUrl'] as String?;
          if (reviewUrl != null && reviewUrl.isNotEmpty) {
            return reviewUrl;
          }
        }
      }
    } catch (_) {
      // Fallback
    }

    return defaultGoogleReviewUrl;
  }

  /// E25.1: Tạo hoặc lấy link giới thiệu bạn bè sau khi hoàn thành khảo sát (M2-03)
  Future<ReferralModel> getOrCreateReferral({required String sessionId}) async {
    final url = Uri.parse(
      '${ApiConstants.baseUrl}/api/v1/surveys/$sessionId/referral',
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
