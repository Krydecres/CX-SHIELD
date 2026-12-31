import 'package:flutter/material.dart';
import 'package:url_launcher/url_launcher.dart';

import '../core/models/rate_result_model.dart';
import '../core/models/survey_init_model.dart';
import '../core/widgets/reward_offer_card.dart';
import 'm1_01_rating_screen.dart';
import 'm2_03_referral_screen.dart';
import 'm2_02_voucher_screen.dart';

/// Màn hình M1-06: Màn cảm ơn (Kết thúc khảo sát)
/// User story 3: [E1.3] Phân luồng Khách Chưa Hài lòng tới Form Góp ý Nội bộ
/// Hiển thị quà tri ân đã được cấp sau khi khảo sát hoàn tất.
class M106ThankYouScreen extends StatelessWidget {
  final SurveyInitModel surveyData;
  final RateResultModel? rateResult;
  final String? complaintTrackingLink;

  const M106ThankYouScreen({
    super.key,
    required this.surveyData,
    this.rateResult,
    this.complaintTrackingLink,
  });

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) {
          Navigator.of(context).pushAndRemoveUntil(
            MaterialPageRoute(
              builder: (_) => M101RatingScreen(qrCode: surveyData.qrCode),
            ),
            (route) => false,
          );
        }
      },
      child: Scaffold(
        backgroundColor: const Color(0xFFF9FAFB),
        body: SafeArea(
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 480),
              child: SingleChildScrollView(
                padding: const EdgeInsets.symmetric(
                  horizontal: 24,
                  vertical: 32,
                ),
                child: Column(
                  mainAxisAlignment: MainAxisAlignment.center,
                  crossAxisAlignment: CrossAxisAlignment.center,
                  children: [
                    // Icon thành công & tri ân
                    Container(
                      width: 80,
                      height: 80,
                      decoration: const BoxDecoration(
                        color: Color(0xFFECFDF5),
                        shape: BoxShape.circle,
                      ),
                      child: const Center(
                        child: Icon(
                          Icons.check_circle_rounded,
                          size: 52,
                          color: Color(0xFF059669),
                        ),
                      ),
                    ),
                    const SizedBox(height: 20),

                    // Tên thương hiệu
                    Text(
                      surveyData.businessName,
                      textAlign: TextAlign.center,
                      style: const TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.w600,
                        color: Color(0xFF4B5563),
                      ),
                    ),
                    const SizedBox(height: 6),

                    // Tiêu đề cảm ơn
                    Text(
                      (surveyData.thankYouMessage != null &&
                              surveyData.thankYouMessage!.trim().isNotEmpty)
                          ? surveyData.thankYouMessage!.trim()
                          : 'Cảm ơn bạn đã góp ý!',
                      textAlign: TextAlign.center,
                      style: const TextStyle(
                        fontSize: 24,
                        fontWeight: FontWeight.w700,
                        color: Color(0xFF111827),
                        letterSpacing: -0.5,
                      ),
                    ),
                    const SizedBox(height: 12),

                    // Nội dung ghi nhận
                    const Text(
                      'Phản ánh của bạn đã được chuyển thẳng tới Quản lý cơ sở để khắc phục ngay. Mọi đóng góp đều là động lực để chúng tôi phục vụ bạn tốt hơn.',
                      textAlign: TextAlign.center,
                      style: TextStyle(
                        fontSize: 14,
                        color: Color(0xFF4B5563),
                        height: 1.5,
                      ),
                    ),
                    const SizedBox(height: 32),

                    if (rateResult?.rewardAward != null)
                      RewardOfferCard(
                        offer: rateResult!.rewardAward!,
                        onViewVoucher: () => Navigator.of(context).push(
                          MaterialPageRoute(
                            builder: (_) => M202VoucherScreen(
                              offer: rateResult!.rewardAward!,
                            ),
                          ),
                        ),
                      ),

                    if (complaintTrackingLink != null &&
                        complaintTrackingLink!.isNotEmpty) ...[
                      const SizedBox(height: 16),
                      SizedBox(
                        width: double.infinity,
                        child: FilledButton.icon(
                          onPressed: () => launchUrl(
                            Uri.parse(complaintTrackingLink!),
                            mode: LaunchMode.externalApplication,
                          ),
                          icon: const Icon(Icons.track_changes),
                          label: const Text('Theo dõi tiến độ khiếu nại'),
                        ),
                      ),
                    ],

                    const SizedBox(height: 16),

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
                                sessionId: surveyData.sessionId,
                                businessName: surveyData.businessName,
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

                    const SizedBox(height: 16),

                    // Nút hoàn tất / quay về
                    TextButton.icon(
                      onPressed: () {
                        Navigator.of(context).pushAndRemoveUntil(
                          MaterialPageRoute(
                            builder: (_) =>
                                M101RatingScreen(qrCode: surveyData.qrCode),
                          ),
                          (route) => false,
                        );
                      },
                      icon: const Icon(Icons.refresh_rounded, size: 18),
                      label: const Text(
                        'Hoàn tất khảo sát',
                        style: TextStyle(
                          fontSize: 14,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ),

                    const SizedBox(height: 20),
                    const Text(
                      'CX-SHIELD • Review Funnel',
                      style: TextStyle(fontSize: 11, color: Color(0xFF9CA3AF)),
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
