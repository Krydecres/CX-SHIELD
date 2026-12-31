import 'dart:async';

import 'package:flutter/material.dart';
import '../core/models/ab_variant_model.dart';
import '../core/models/rate_result_model.dart';
import '../core/models/survey_init_model.dart';
import '../core/services/survey_api_service.dart';
import 'm1_02_google_review_screen.dart';
import 'm1_04_feedback_screen.dart';
import 'm1_05_urgent_call_screen.dart';

/// Màn hình M1-01: Màn chọn sao (Khảo sát cảm xúc siêu tốc < 1s)
/// User story 1: [E1.1] Màn hình Khảo sát Cảm xúc Siêu tốc (<1s)
class M101RatingScreen extends StatefulWidget {
  final String qrCode;
  final String? refCode;
  final SurveyApiService? apiService;

  const M101RatingScreen({
    super.key,
    this.qrCode = 'MC-B04',
    this.refCode,
    this.apiService,
  });

  @override
  State<M101RatingScreen> createState() => _M101RatingScreenState();
}

class _M101RatingScreenState extends State<M101RatingScreen> {
  late final SurveyApiService _apiService;
  late SurveyInitModel _surveyData;
  late final Future<void> _initFuture;
  AbVariantModel? _variant;
  String? _loadError;
  bool _isSubmitting = false;
  int? _hoveredStar;
  int? _selectedStar;

  // Nhãn cảm xúc tương ứng từng mức sao (1-5)
  final List<Map<String, String>> _starLabels = const [
    {'label': 'Rất thất vọng', 'emoji': '😡'},
    {'label': 'Chưa hài lòng', 'emoji': '🙁'},
    {'label': 'Bình thường', 'emoji': '😐'},
    {'label': 'Hài lòng', 'emoji': '😊'},
    {'label': 'Tuyệt vời', 'emoji': '🤩'},
  ];

  @override
  void initState() {
    super.initState();
    _apiService = widget.apiService ?? SurveyApiService();
    // Khởi tạo ngay fallback để hiển thị tức thì (<1s)
    _surveyData = SurveyInitModel.fallback(widget.qrCode);
    _initFuture = _loadSurveyData();
  }

  Future<void> _loadSurveyData() async {
    try {
      final data = await _apiService.initSurvey(widget.qrCode, refCode: widget.refCode);
      if (mounted) {
        setState(() {
          _surveyData = data;
          _loadError = null;
        });
        unawaited(_loadVariant(data));
      }
    } catch (_) {
      if (mounted) {
        setState(() {
          _loadError = 'Mã QR không hợp lệ hoặc không tồn tại.';
        });
      }
    }
  }

  /// D6-09: lời mời đang thử nghiệm A/B; không có hoặc lỗi thì giữ giao diện mặc định.
  Future<void> _loadVariant(SurveyInitModel data) async {
    try {
      final variant = await _apiService.assignAbVariant(data);
      if (mounted && variant != null) setState(() => _variant = variant);
    } catch (_) {}
  }

  Future<void> _handleRating(int stars) async {
    if (_isSubmitting) return;

    setState(() {
      _selectedStar = stars;
      _isSubmitting = true;
    });

    try {
      // Khách bấm sao trước khi backend trả phiên thật: chờ lượt tải phiên xong rồi mới gửi,
      // tránh gửi mã phiên rỗng khiến đánh giá không được lưu (SCRUM-254).
      if (_surveyData.sessionId.isEmpty) {
        await _initFuture;
        if (!mounted) return;
      }

      // Gọi API ghi nhận kết quả và phân luồng cảm xúc
      final result = await _apiService.submitRating(
        sessionId: _surveyData.sessionId,
        starRating: stars,
      );
      unawaited(_apiService.recordAbEvent(_variant, 'SURVEY_COMPLETED'));

      if (!mounted) return;

      // Phân luồng điều hướng theo kết quả API (tương thích quy tắc E4.3):
      // TargetScreen M1-02 -> Google Maps
      // TargetScreen M1-04 -> Form góp ý nội bộ
      final targetScreen = result.targetScreen;
      final Widget nextScreen = targetScreen == 'M1-02' || (targetScreen.isEmpty && stars >= 4)
          ? M102GoogleReviewScreen(surveyData: _surveyData, rateResult: result, variant: _variant)
          : M104FeedbackScreen(surveyData: _surveyData, rateResult: result);

      // Chờ khách quay lại M1-01 (nút "← Trở lại khảo sát" hoặc Back) rồi mới mở khóa,
      // tránh treo vòng xoay "Đang chuyển tiếp..." khi chọn sao lần nữa (SCRUM-255).
      await Navigator.of(context).push(MaterialPageRoute<void>(builder: (_) => nextScreen));
    } catch (_) {
      // SCRUM-255: backend lỗi thì vẫn phân luồng tại chỗ theo số sao, không để khách
      // kẹt lại ở màn chọn sao mà không biết chuyện gì xảy ra.
      if (!mounted) return;
      final localResult = RateResultModel(
        responseId: '',
        sessionId: _surveyData.sessionId,
        starRating: stars,
        sentimentGroup: stars >= 4 ? 'SATISFIED' : 'UNSATISFIED',
        targetScreen: '',
        allowUrgentCall: stars <= 1,
        message: '',
        hotline: _surveyData.hotline ?? '',
      );
      final fallbackScreen = stars >= 4
          ? M102GoogleReviewScreen(surveyData: _surveyData, rateResult: localResult)
          : M104FeedbackScreen(surveyData: _surveyData, rateResult: localResult);
      await Navigator.of(context).push(MaterialPageRoute<void>(builder: (_) => fallbackScreen));
    } finally {
      if (mounted) {
        setState(() {
          _isSubmitting = false;
          _selectedStar = null;
        });
      }
    }
  }

  Color _parsePrimaryColor(String hexColor) {
    try {
      final hex = hexColor.replaceAll('#', '');
      return Color(int.parse('FF$hex', radix: 16));
    } catch (_) {
      return const Color(0xFF2C1810);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_loadError != null) {
      return Scaffold(
        backgroundColor: const Color(0xFFF9FAFB),
        body: SafeArea(
          child: Center(
            child: Padding(
              padding: const EdgeInsets.all(24),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const Icon(Icons.qr_code_2_rounded, size: 56, color: Colors.redAccent),
                  const SizedBox(height: 16),
                  Text(
                    _loadError!,
                    textAlign: TextAlign.center,
                    style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
    }
    final primaryColor = _parsePrimaryColor(_surveyData.primaryColor);
    final activeStar = _hoveredStar ?? _selectedStar ?? 0;

    return Scaffold(
      backgroundColor: const Color(0xFFF9FAFB),
      body: SafeArea(
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 480),
            child: SingleChildScrollView(
              padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 20),
              child: Column(
                mainAxisAlignment: MainAxisAlignment.center,
                crossAxisAlignment: CrossAxisAlignment.center,
                children: [
                  const SizedBox(height: 12),

                  // 1. Brand Logo / Avatar
                  Container(
                    width: 76,
                    height: 76,
                    decoration: BoxDecoration(
                      color: primaryColor.withValues(alpha: 0.08),
                      shape: BoxShape.circle,
                      border: Border.all(
                        color: primaryColor.withValues(alpha: 0.2),
                        width: 2,
                      ),
                    ),
                    child: (_surveyData.logoUrl != null && _surveyData.logoUrl!.isNotEmpty)
                        ? ClipOval(
                            child: Image.network(
                              _surveyData.logoUrl!,
                              width: 72,
                              height: 72,
                              fit: BoxFit.cover,
                              errorBuilder: (_, __, ___) => Center(
                                child: Icon(
                                  Icons.coffee_rounded,
                                  size: 38,
                                  color: primaryColor,
                                ),
                              ),
                            ),
                          )
                        : Center(
                            child: Icon(
                              Icons.coffee_rounded,
                              size: 38,
                              color: primaryColor,
                            ),
                          ),
                  ),
                  const SizedBox(height: 14),

                  // 2. Brand Name
                  Text(
                    _surveyData.businessName,
                    textAlign: TextAlign.center,
                    style: const TextStyle(
                      fontSize: 22,
                      fontWeight: FontWeight.w700,
                      color: Color(0xFF111827),
                      letterSpacing: -0.3,
                    ),
                  ),
                  const SizedBox(height: 8),

                  // 3. Branch & Table Badge (Nhận diện chi nhánh / bàn từ QR)
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 6),
                    decoration: BoxDecoration(
                      color: Colors.white,
                      borderRadius: BorderRadius.circular(20),
                      border: Border.all(color: const Color(0xFFE5E7EB)),
                      boxShadow: [
                        BoxShadow(
                          color: Colors.black.withValues(alpha: 0.03),
                          blurRadius: 4,
                          offset: const Offset(0, 2),
                        ),
                      ],
                    ),
                    child: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(Icons.location_on_rounded, size: 14, color: primaryColor),
                        const SizedBox(width: 5),
                        Flexible(
                          child: Text(
                            '${_surveyData.branchName} • ${_surveyData.tableOrAreaCode}',
                            style: const TextStyle(
                              fontSize: 12,
                              fontWeight: FontWeight.w600,
                              color: Color(0xFF4B5563),
                            ),
                            overflow: TextOverflow.ellipsis,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 36),

                  // 4. Main Survey Card (M1-01: Màn chọn sao)
                  Container(
                    width: double.infinity,
                    padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 28),
                    decoration: BoxDecoration(
                      color: Colors.white,
                      borderRadius: BorderRadius.circular(24),
                      boxShadow: [
                        BoxShadow(
                          color: Colors.black.withValues(alpha: 0.06),
                          blurRadius: 20,
                          offset: const Offset(0, 8),
                        ),
                      ],
                    ),
                    child: Column(
                      children: [
                        const Text(
                          'Trải nghiệm của bạn hôm nay thế nào?',
                          textAlign: TextAlign.center,
                          style: TextStyle(
                            fontSize: 19,
                            fontWeight: FontWeight.w700,
                            color: Color(0xFF1F2937),
                            height: 1.3,
                          ),
                        ),
                        if ((_variant?.headlineText ?? '').isNotEmpty) ...[
                          const SizedBox(height: 8),
                          Text(
                            _variant!.headlineText,
                            key: const Key('ab-headline'),
                            textAlign: TextAlign.center,
                            style: TextStyle(fontSize: 14, fontWeight: FontWeight.w600, color: primaryColor),
                          ),
                        ],
                        const SizedBox(height: 8),
                        const Text(
                          'Chạm vào số sao để đánh giá ngay (không cần đăng nhập)',
                          textAlign: TextAlign.center,
                          style: TextStyle(
                            fontSize: 13,
                            color: Color(0xFF6B7280),
                          ),
                        ),
                        const SizedBox(height: 28),

                        // Emoji & Label cảm xúc linh hoạt theo tương tác
                        AnimatedSwitcher(
                          duration: const Duration(milliseconds: 200),
                          child: activeStar > 0
                              ? Container(
                                  key: ValueKey(activeStar),
                                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
                                  decoration: BoxDecoration(
                                    color: activeStar >= 4
                                        ? const Color(0xFFECFDF5)
                                        : const Color(0xFFFEF2F2),
                                    borderRadius: BorderRadius.circular(12),
                                  ),
                                  child: Row(
                                    mainAxisSize: MainAxisSize.min,
                                    children: [
                                      Text(
                                        _starLabels[activeStar - 1]['emoji']!,
                                        style: const TextStyle(fontSize: 20),
                                      ),
                                      const SizedBox(width: 8),
                                      Text(
                                        _starLabels[activeStar - 1]['label']!,
                                        style: TextStyle(
                                          fontSize: 14,
                                          fontWeight: FontWeight.w700,
                                          color: activeStar >= 4
                                              ? const Color(0xFF065F46)
                                              : const Color(0xFF991B1B),
                                        ),
                                      ),
                                    ],
                                  ),
                                )
                              : const SizedBox(
                                  key: ValueKey(0),
                                  height: 38,
                                  child: Center(
                                    child: Text(
                                      'Chọn từ 1 đến 5 sao',
                                      style: TextStyle(
                                        fontSize: 13,
                                        fontWeight: FontWeight.w500,
                                        color: Color(0xFF9CA3AF),
                                      ),
                                    ),
                                  ),
                                ),
                        ),
                        const SizedBox(height: 20),

                        // 5 Ngôi sao lớn (1 - 5 sao)
                        Row(
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: List.generate(5, (index) {
                            final starValue = index + 1;
                            final isFilled = activeStar >= starValue;

                            return MouseRegion(
                              cursor: SystemMouseCursors.click,
                              onEnter: (_) {
                                setState(() => _hoveredStar = starValue);
                              },
                              onExit: (_) {
                                setState(() => _hoveredStar = null);
                              },
                              child: GestureDetector(
                                onTap: () => _handleRating(starValue),
                                child: Padding(
                                  padding: const EdgeInsets.symmetric(horizontal: 6),
                                  child: AnimatedScale(
                                    scale: isFilled ? 1.15 : 1.0,
                                    duration: const Duration(milliseconds: 150),
                                    child: Icon(
                                      isFilled ? Icons.star_rounded : Icons.star_outline_rounded,
                                      size: 48,
                                      color: isFilled
                                          ? const Color(0xFFF59E0B)
                                          : const Color(0xFFD1D5DB),
                                    ),
                                  ),
                                ),
                              ),
                            );
                          }),
                        ),

                        if (_isSubmitting) ...[
                          const SizedBox(height: 24),
                          const SizedBox(
                            width: 24,
                            height: 24,
                            child: CircularProgressIndicator(strokeWidth: 2.5),
                          ),
                          const SizedBox(height: 8),
                          const Text(
                            'Đang chuyển tiếp...',
                            style: TextStyle(fontSize: 12, color: Color(0xFF6B7280)),
                          ),
                        ],
                      ],
                    ),
                  ),

                  const SizedBox(height: 28),

                  // Lối đi khẩn cấp trực tiếp cho khách tại bàn (M1-05 link)
                  TextButton.icon(
                    onPressed: () {
                      Navigator.of(context).push(
                        MaterialPageRoute(
                          builder: (_) => M105UrgentCallScreen(
                            surveyData: _surveyData,
                          ),
                        ),
                      );
                    },
                    icon: const Icon(Icons.phone_in_talk_rounded, size: 16, color: Color(0xFFDC2626)),
                    label: const Text(
                      'Cần hỗ trợ gấp tại bàn? Bấm vào đây',
                      style: TextStyle(
                        fontSize: 13,
                        fontWeight: FontWeight.w600,
                        color: Color(0xFFDC2626),
                      ),
                    ),
                  ),

                  const SizedBox(height: 16),

                  // Footer thương hiệu
                  const Row(
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      Icon(Icons.shield_outlined, size: 14, color: Color(0xFF9CA3AF)),
                      SizedBox(width: 4),
                      Text(
                        'CX-SHIELD • Review Funnel',
                        style: TextStyle(
                          fontSize: 11,
                          fontWeight: FontWeight.w500,
                          color: Color(0xFF9CA3AF),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 10),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
