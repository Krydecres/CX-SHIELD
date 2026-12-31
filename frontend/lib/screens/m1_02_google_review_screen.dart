import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:url_launcher/url_launcher.dart';

import '../core/models/ab_variant_model.dart';
import '../core/models/rate_result_model.dart';
import '../core/models/survey_init_model.dart';
import '../core/services/survey_api_service.dart';
import '../core/widgets/reward_offer_card.dart';
import 'm1_01_rating_screen.dart';
import 'm1_06_thank_you_screen.dart';
import 'm2_02_voucher_screen.dart';
import 'm2_03_referral_screen.dart';

/// Màn hình M1-02: Phân luồng khách hài lòng (4-5 sao) sang Google Maps + Câu gợi ý tự copy
/// User story 2 [E1.2] & [E4.3]: Áp dụng từ khóa SEO động, tự copy gợi ý, mở Google Maps, ghi nhận redirect_clicked_at
class M102GoogleReviewScreen extends StatefulWidget {
  final SurveyInitModel surveyData;
  final RateResultModel rateResult;
  final SurveyApiService? apiService;

  /// Phiên bản A/B của lượt khảo sát này (D6-09), null khi không có thử nghiệm.
  final AbVariantModel? variant;

  const M102GoogleReviewScreen({
    super.key,
    required this.surveyData,
    required this.rateResult,
    this.apiService,
    this.variant,
  });

  @override
  State<M102GoogleReviewScreen> createState() => _M102GoogleReviewScreenState();
}

class _M102GoogleReviewScreenState extends State<M102GoogleReviewScreen> {
  bool _isCopied = false;
  late final List<String> _availableKeywords;
  final Set<String> _selectedKeywords = {};
  late final SurveyApiService _apiService =
      widget.apiService ?? SurveyApiService();

  @override
  void initState() {
    super.initState();
    // Lấy từ khóa động từ RateResult (cấu hình D3-07) hoặc fallback bộ từ khóa chuẩn ngành
    if (widget.rateResult.suggestedKeywords.isNotEmpty) {
      _availableKeywords = List.from(widget.rateResult.suggestedKeywords);
    } else {
      _availableKeywords = [
        'Cà phê đậm đà ngon',
        'Không gian ấm cúng, view đẹp',
        'Nhân viên nhiệt tình, chu đáo',
        'Phục vụ nhanh chóng',
      ];
    }

    // Chọn sẵn 2 từ khóa đầu tiên làm gợi ý mặc định
    for (int i = 0; i < 2 && i < _availableKeywords.length; i++) {
      _selectedKeywords.add(_availableKeywords[i]);
    }
  }

  /// Sinh câu gợi ý tích cực dựa trên bộ từ khóa đã chọn
  String get _suggestedReview {
    final brand = widget.surveyData.businessName;
    if (_selectedKeywords.isEmpty) {
      return 'Trải nghiệm tại $brand rất hài lòng! Dịch vụ chu đáo, chất lượng vượt mong đợi.';
    }
    final joined = _selectedKeywords.join(', ');
    return 'Trải nghiệm tại $brand rất tuyệt vời! Điểm cộng lớn: $joined. Sẽ quay lại ủng hộ!';
  }

  /// Copy câu gợi ý vào bộ nhớ tạm
  void _copyToClipboard() {
    Clipboard.setData(ClipboardData(text: _suggestedReview));
    setState(() => _isCopied = true);
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(
        content: Text('Đã sao chép câu gợi ý vào bộ nhớ tạm!'),
        duration: Duration(seconds: 2),
        backgroundColor: Color(0xFF059669),
      ),
    );
  }

  /// SCRUM-611 (E30.1): cơ sở có cấu hình liên kết/Place ID kênh đánh giá hay không.
  /// Thiếu thì không gọi API redirect và không mở link giả — khách bỏ qua sang màn cảm ơn.
  bool get _hasGoogleMapsLink {
    final url = widget.rateResult.reviewDirectUrl?.trim();
    return url != null && url.isNotEmpty;
  }

  /// SCRUM-622 (E21.1): hiển thị đúng tên kênh khách được phân luồng tới (TripAdvisor, Fanpage...).
  String get _platformLabel {
    final raw = widget.rateResult.platformName?.trim();
    if (raw == null || raw.isEmpty || raw.toUpperCase() == 'GOOGLE') {
      return 'Google Maps';
    }
    return raw;
  }

  void _goToThankYou() {
    Navigator.of(context).pushReplacement(
      MaterialPageRoute<void>(
        builder: (_) => M106ThankYouScreen(
          surveyData: widget.surveyData,
          rateResult: widget.rateResult,
        ),
      ),
    );
  }

  /// Mở trang viết đánh giá Google Maps của cơ sở
  /// Tiêu chí hoàn thành:
  /// 1. Tự động copy gợi ý vào clipboard
  /// 2. Ghi nhận lượt bấm chuyển sang Google (redirect_clicked_at)
  /// 3. Mở link Google Maps tạo từ Place ID (không chọn sẵn sao, không điền sẵn chữ)
  Future<void> _openGoogleReview() async {
    // SCRUM-611: chưa cấu hình Google Maps thì dừng ngay — không copy, không gọi
    // POST /surveys/google-redirect, không mở Place ID giả.
    if (!_hasGoogleMapsLink) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text('Cơ sở chưa cấu hình liên kết đánh giá $_platformLabel'),
        ),
      );
      return;
    }

    // 1. Tự động copy câu gợi ý
    await Clipboard.setData(ClipboardData(text: _suggestedReview));
    if (mounted) setState(() => _isCopied = true);

    // 2. Ghi nhận lượt bấm chuyển sang Google (redirect_clicked_at)
    unawaited(_apiService.recordAbEvent(widget.variant, 'GOOGLE_CLICKED'));
    String targetUrl = widget.rateResult.reviewDirectUrl ?? '';
    try {
      final serverUrl = await _apiService.recordGoogleRedirect(
        responseId: widget.rateResult.responseId,
      );
      if (serverUrl.isNotEmpty) {
        targetUrl = serverUrl;
      }
    } catch (_) {
      // Fallback nếu lỗi kết nối
    }

    if (!mounted) return;

    // 3. Thông báo phản hồi trực quan
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(
          'Đã sao chép nhận xét! Đang mở trang đánh giá của ${widget.surveyData.businessName}...',
        ),
        backgroundColor: const Color(0xFF047857),
        duration: const Duration(seconds: 3),
      ),
    );

    // 4. Mở liên kết đánh giá chính thức
    final uri = Uri.parse(targetUrl);
    try {
      await launchUrl(uri, mode: LaunchMode.externalApplication);
    } catch (_) {
      await launchUrl(uri);
    }
  }

  /// SCRUM-185 (E30.1): Chỉ dẫn nhanh thao tác đánh giá trên Google Maps theo từng bước.
  /// Cùng nội dung với bài viết help-center "chi-dan-nhanh-thao-tac-danh-gia-google"
  /// (migration n6_e30_1); mở dạng bottom sheet để dùng được ngay cả khi chưa đăng nhập.
  void _showQuickGuide() {
    final platform = _platformLabel;
    final steps = [
      'Bấm nút "Đăng Đánh Giá Lên $platform" — câu gợi ý sẽ tự được sao chép.',
      '$platform mở đúng trang của cơ sở; đăng nhập tài khoản nếu được hỏi.',
      'Chọn số sao đánh giá (4–5 sao nếu hài lòng với trải nghiệm).',
      'Dán câu gợi ý đã sao chép vào ô viết đánh giá và chỉnh sửa thêm trải nghiệm thật.',
      'Bấm Gửi/Đăng để hoàn tất, rồi quay lại màn hình này để nhận ưu đãi.',
    ];
    showModalBottomSheet<void>(
      context: context,
      showDragHandle: true,
      // SCRUM-610 (E30.1): cho phép sheet cuộn trong tối đa 85% chiều cao màn hình
      // để không tràn RenderFlex trên viewport di động nhỏ (360x640, 430x932).
      isScrollControlled: true,
      builder: (sheetContext) => SafeArea(
        child: ConstrainedBox(
          constraints: BoxConstraints(
            maxHeight: MediaQuery.of(sheetContext).size.height * 0.85,
          ),
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(24, 8, 24, 24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
              Text(
                'Chỉ dẫn nhanh thao tác đánh giá trên $platform',
                style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w700),
              ),
              const SizedBox(height: 14),
              for (var i = 0; i < steps.length; i++)
                Padding(
                  padding: const EdgeInsets.only(bottom: 12),
                  child: Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      CircleAvatar(
                        radius: 12,
                        child: Text('${i + 1}', style: const TextStyle(fontSize: 12)),
                      ),
                      const SizedBox(width: 10),
                      Expanded(child: Text(steps[i], style: const TextStyle(height: 1.4))),
                    ],
                  ),
                ),
              const Text(
                'Lưu ý: Đánh giá phải tự nguyện và trung thực theo chính sách của Google.',
                style: TextStyle(fontSize: 12, color: Color(0xFF6B7280)),
              ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  void _handleBack() {
    if (Navigator.of(context).canPop()) {
      Navigator.of(context).pop();
    } else {
      Navigator.of(context).pushReplacement(
        MaterialPageRoute(
          builder: (_) => M101RatingScreen(qrCode: widget.surveyData.qrCode),
        ),
      );
    }
  }

  /// D6-09: vị trí nút theo phiên bản A/B, mặc định cuối trang.
  String get _buttonPosition => widget.variant?.buttonPosition ?? 'BOTTOM';

  /// Chữ trên nút theo phiên bản A/B chỉ dùng khi khách được dẫn sang Google.
  String get _ctaLabel {
    final cta = widget.variant?.ctaText.trim() ?? '';
    return cta.isNotEmpty && _platformLabel == 'Google Maps' ? cta : 'Đăng Đánh Giá Lên $_platformLabel';
  }

  Widget _openButton() => SizedBox(
      width: double.infinity,
      height: 52,
      child: ElevatedButton.icon(
        key: const Key('google-review-open-button'),
        style: ElevatedButton.styleFrom(
          backgroundColor: const Color(0xFF1E3A8A),
          foregroundColor: Colors.white,
          elevation: 2,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(16),
          ),
        ),
        onPressed: _openGoogleReview,
        icon: const Icon(Icons.rate_review_rounded, size: 20),
        label: Text(
          _ctaLabel,
          style: const TextStyle(
            fontSize: 15,
            fontWeight: FontWeight.w700,
          ),
        ),
      ),
    );

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) {
          _handleBack();
        }
      },
      child: Scaffold(
        backgroundColor: const Color(0xFFF9FAFB),
        appBar: AppBar(
          title: Text(
            'M1-02: Đánh giá $_platformLabel',
            style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w600),
          ),
          centerTitle: true,
          backgroundColor: Colors.white,
          elevation: 0.5,
          leading: IconButton(
            icon: const Icon(Icons.arrow_back),
            onPressed: _handleBack,
            tooltip: 'Trở lại khảo sát',
          ),
        ),
        bottomNavigationBar: _hasGoogleMapsLink && _buttonPosition == 'STICKY_BOTTOM'
            ? SafeArea(child: Padding(padding: const EdgeInsets.fromLTRB(24, 8, 24, 12), child: _openButton()))
            : null,
        body: SafeArea(
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 480),
              child: SingleChildScrollView(
                padding: const EdgeInsets.all(24),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.center,
                  children: [
                    // Icon chúc mừng
                    Container(
                      width: 70,
                      height: 70,
                      decoration: const BoxDecoration(
                        color: Color(0xFFECFDF5),
                        shape: BoxShape.circle,
                      ),
                      child: const Center(
                        child: Text('🎉', style: TextStyle(fontSize: 34)),
                      ),
                    ),
                    const SizedBox(height: 16),

                    // Tiêu đề & Cảm ơn
                    Text(
                      widget.rateResult.starRating == 5
                          ? 'Cảm ơn bạn đã chấm 5 sao!'
                          : (widget.rateResult.message.isNotEmpty
                                ? widget.rateResult.message
                                : 'Cảm ơn bạn đã hài lòng!'),
                      textAlign: TextAlign.center,
                      style: const TextStyle(
                        fontSize: 20,
                        fontWeight: FontWeight.bold,
                        color: Color(0xFF111827),
                      ),
                    ),
                    const SizedBox(height: 8),
                    Text(
                      'Đánh giá của bạn trên $_platformLabel giúp ${widget.surveyData.businessName} lan tỏa dịch vụ tốt hơn!',
                      textAlign: TextAlign.center,
                      style: const TextStyle(
                        fontSize: 14,
                        color: Color(0xFF4B5563),
                        height: 1.4,
                      ),
                    ),
                    const SizedBox(height: 12),

                    if (_hasGoogleMapsLink && _buttonPosition == 'TOP') ...[
                      _openButton(),
                      const SizedBox(height: 12),
                    ],

                    // SCRUM-185 (E30.1): Chỉ dẫn nhanh thao tác đánh giá Google ngay trong luồng khách.
                    OutlinedButton.icon(
                      key: const Key('google-review-guide-button'),
                      onPressed: _showQuickGuide,
                      icon: const Icon(Icons.help_outline, size: 18),
                      label: const Text('Chỉ dẫn nhanh thao tác đánh giá'),
                    ),
                    const SizedBox(height: 20),

                    // E4.3: Chọn từ khóa gợi ý SEO
                    const Align(
                      alignment: Alignment.centerLeft,
                      child: Text(
                        'Chạm chọn từ khóa bạn ấn tượng nhất:',
                        style: TextStyle(
                          fontWeight: FontWeight.w600,
                          fontSize: 13,
                          color: Color(0xFF374151),
                        ),
                      ),
                    ),
                    const SizedBox(height: 10),
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: [
                        for (final kw in _availableKeywords)
                          FilterChip(
                            label: Text(
                              kw,
                              style: const TextStyle(fontSize: 12),
                            ),
                            selected: _selectedKeywords.contains(kw),
                            onSelected: (selected) {
                              setState(() {
                                if (selected) {
                                  _selectedKeywords.add(kw);
                                } else {
                                  _selectedKeywords.remove(kw);
                                }
                              });
                            },
                            selectedColor: const Color(0xFF1E3A8A)
                                .withValues(alpha: 0.15),
                            checkmarkColor: const Color(0xFF1E3A8A),
                          ),
                      ],
                    ),
                    const SizedBox(height: 20),

                    // Box gợi ý câu đánh giá tự động copy
                    InkWell(
                      onTap: _copyToClipboard,
                      borderRadius: BorderRadius.circular(16),
                      child: Container(
                        padding: const EdgeInsets.all(16),
                        decoration: BoxDecoration(
                          color: Colors.white,
                          borderRadius: BorderRadius.circular(16),
                          border: Border.all(color: const Color(0xFFE5E7EB)),
                          boxShadow: [
                            BoxShadow(
                              color: Colors.black.withValues(alpha: 0.03),
                              blurRadius: 8,
                              offset: const Offset(0, 2),
                            ),
                          ],
                        ),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              children: [
                                const Icon(
                                  Icons.auto_awesome,
                                  color: Color(0xFFD97706),
                                  size: 18,
                                ),
                                const SizedBox(width: 6),
                                const Expanded(
                                  child: Text(
                                    'Gợi ý nhận xét (bấm để sao chép):',
                                    style: TextStyle(
                                      fontSize: 13,
                                      fontWeight: FontWeight.w600,
                                      color: Color(0xFF374151),
                                    ),
                                  ),
                                ),
                                IconButton(
                                  icon: Icon(
                                    _isCopied
                                        ? Icons.check_circle_rounded
                                        : Icons.copy_rounded,
                                    color: _isCopied
                                        ? const Color(0xFF059669)
                                        : const Color(0xFF1E3A8A),
                                    size: 20,
                                  ),
                                  onPressed: _copyToClipboard,
                                  tooltip: 'Sao chép gợi ý',
                                ),
                              ],
                            ),
                            const SizedBox(height: 8),
                            Text(
                              _suggestedReview,
                              style: const TextStyle(
                                fontSize: 14,
                                color: Color(0xFF374151),
                                fontStyle: FontStyle.italic,
                                height: 1.4,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(height: 24),

                    // Nút mở Google Maps — SCRUM-611: chưa cấu hình thì hiện thông báo
                    // rõ ràng và cho khách bỏ qua sang màn cảm ơn/nhận ưu đãi.
                    if (_hasGoogleMapsLink) ...[
                      if (_buttonPosition == 'BOTTOM') _openButton(),
                    ]
                    else ...[
                      Text(
                        'Cơ sở chưa cấu hình liên kết đánh giá $_platformLabel',
                        key: const Key('google-maps-not-configured-message'),
                        textAlign: TextAlign.center,
                        style: const TextStyle(fontSize: 14, color: Color(0xFF6B7280)),
                      ),
                      const SizedBox(height: 12),
                      SizedBox(
                        width: double.infinity,
                        height: 52,
                        child: OutlinedButton.icon(
                          key: const Key('google-review-skip-button'),
                          style: OutlinedButton.styleFrom(
                            foregroundColor: const Color(0xFF1E3A8A),
                            side: const BorderSide(color: Color(0xFF1E3A8A)),
                            shape: RoundedRectangleBorder(
                              borderRadius: BorderRadius.circular(16),
                            ),
                          ),
                          onPressed: _goToThankYou,
                          icon: const Icon(Icons.card_giftcard, size: 20),
                          label: const Text(
                            'Bỏ qua — Nhận ưu đãi tri ân',
                            style: TextStyle(
                              fontSize: 15,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                        ),
                      ),
                    ],
                    const SizedBox(height: 12),

                    // Huy hiệu tuân thủ chính sách Google Review
                    const Row(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        Icon(
                          Icons.verified_user_outlined,
                          size: 14,
                          color: Color(0xFF6B7280),
                        ),
                        SizedBox(width: 4),
                        Flexible(
                          child: Text(
                            'Tuân thủ chính sách Google: Đánh giá tự nguyện, không can thiệp số sao.',
                            textAlign: TextAlign.center,
                            style: TextStyle(
                              fontSize: 11,
                              color: Color(0xFF6B7280),
                            ),
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 12),

                    // Nút giới thiệu bạn bè (M2-03 - E25.1)
                    SizedBox(
                      width: double.infinity,
                      height: 46,
                      child: OutlinedButton.icon(
                        style: OutlinedButton.styleFrom(
                          foregroundColor: const Color(0xFF1E3A8A),
                          side: const BorderSide(color: Color(0xFF1E3A8A)),
                          shape: RoundedRectangleBorder(
                            borderRadius: BorderRadius.circular(14),
                          ),
                        ),
                        onPressed: () {
                          Navigator.of(context).push(
                            MaterialPageRoute(
                              builder: (_) => M203ReferralScreen(
                                sessionId: widget.surveyData.sessionId,
                                businessName: widget.surveyData.businessName,
                                apiService: _apiService,
                              ),
                            ),
                          );
                        },
                        icon: const Icon(Icons.share_rounded, size: 18),
                        label: const Text(
                          'Giới thiệu bạn bè (M2-03)',
                          style: TextStyle(
                            fontSize: 14,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(height: 12),

                    if (widget.rateResult.rewardAward != null) ...[
                      RewardOfferCard(
                        offer: widget.rateResult.rewardAward!,
                        onViewVoucher: () => Navigator.of(context).push(
                          MaterialPageRoute(
                            builder: (_) => M202VoucherScreen(
                              offer: widget.rateResult.rewardAward!,
                            ),
                          ),
                        ),
                      ),
                      const SizedBox(height: 16),
                    ],

                    // Nút quay lại khảo sát (đã fix BUG-SCRUM-189-01 an toàn)
                    TextButton(
                      onPressed: _handleBack,
                      child: const Text('← Trở lại khảo sát'),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
