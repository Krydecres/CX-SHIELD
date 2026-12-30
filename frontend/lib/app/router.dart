import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../core/models/reward_offer_model.dart';
import '../core/session/session_controller.dart';
import '../features/e33_1_help_center/help_center_page.dart';
import '../features/e33_2_onboarding_checklist/checklist_page.dart';
import '../features/e33_3_support_tickets/ticket_page.dart';
import '../features/e35_2_push_notifications/notification_inbox_page.dart';
import '../features/e36_1_platform_tenants/tenant_page.dart';
import '../features/e36_2_saas_metrics/saas_metrics_page.dart';
import '../features/e36_3_flags_support_access/flags_support_page.dart';
import '../features/e36_4_platform_tickets/platform_ticket_page.dart';
import '../features/e35_1_mobile_app/mobile_today_page.dart';
import '../features/e19_1_fraud_protection/fraud_protection_page.dart';
import '../features/e35_1_mobile_app/review_inbox_page.dart';
import '../features/d3_00_admin_shell/admin_menu.dart';
import '../features/d3_00_admin_shell/admin_shell.dart';
import '../features/d3_00_admin_shell/coming_soon_page.dart';
import '../features/d3_01_auth/auth_page.dart';
import '../features/d3_02_onboarding/onboarding_page.dart';
import '../features/d3_03_branches/branches_page.dart';
import '../features/d3_04_staff/staff_page.dart';
import '../features/d3_05_google_place/google_place_page.dart';
import '../features/d3_00_admin_shell/system_settings_page.dart';
import '../features/d3_06_brand_settings/brand_settings_page.dart';
import '../features/d3_07_funnel_settings/funnel_settings_page.dart';
import '../features/d3_08_review_platforms/review_platforms_page.dart';
import '../features/d2_10_review_widget/review_widget_page.dart';
import '../features/d3_09_qr_studio/d3_09_qr_studio_page.dart';
import '../features/d6_01_account_security/account_security_page.dart';
import '../features/d6_01_account_security/mfa_verify_page.dart';
import '../features/d6_01_account_security/security_api.dart';
import '../features/d3_10_qr_management/qr_management_page.dart';
import '../features/d3_11_print_nfc/d3_11_print_nfc_page.dart';
import '../features/w2_09_public_reputation/public_reputation_page.dart';
import '../features/d2_11_social_review_image/social_review_image_page.dart';
import '../features/d4_01_alert_channels/alert_channels_page.dart';
import '../features/d4_04_complaints/complaint_detail_page.dart';
import '../features/d4_04_complaints/complaints_page.dart';
import '../features/d4_06_crisis_alerts/crisis_alerts_page.dart';
import '../features/d4_08_auto_reply_rules/auto_reply_rules_page.dart';
import '../features/d4_09_customer_segments/customer_segments_page.dart';
import '../features/d4_10_retention_campaigns/retention_campaigns_page.dart';
import '../features/e24_2_privacy_retention/privacy_retention_page.dart';
import '../features/d5_01_dashboard/dashboard_page.dart';
import '../features/d5_07_referral_analytics/referral_analytics_page.dart';
import '../features/d5_02_branch_comparison/branch_comparison_page.dart';
import '../features/d5_03_ai_feedback/ai_feedback_page.dart';
import '../features/d5_04_ai_digest/ai_digest_page.dart';
import '../features/d5_05_kpi/kpi_page.dart';
import '../features/d5_06_returning_customers/returning_customers_page.dart';
import '../features/d5_10_billing/billing_models.dart';
import '../features/d5_10_billing/checkout_page.dart';
import '../features/d5_10_billing/payment_result_page.dart';
import '../features/d5_10_billing/pricing_page.dart';
import '../features/d5_10_billing/subscription_page.dart';
import '../features/d5_14_audit_logs/audit_logs_page.dart';
import '../features/d6_01_rewards/rewards_page.dart';
import '../features/d6_07_survey_builder/m6_01_multi_survey_page.dart';
import '../features/d6_07_survey_builder/survey_builder_page.dart';
import '../features/d6_08_nps_analytics/m6_01_nps_survey_page.dart';
import '../features/d6_08_nps_analytics/nps_analytics_page.dart';
import '../features/d6_01_rewards/loyalty_page.dart';
import '../features/d6_01_rewards/loyalty_tiers_page.dart';
import '../features/d5_08_pos_integrations/pos_integrations_page.dart';
import '../features/x4_03_urgent_alerts/urgent_alerts_page.dart';
import '../features/d5_09_shift_report/shift_report_page.dart';
import '../features/d5_13_api_keys/api_keys_page.dart';
import '../features/d6_09_ab_tests/ab_tests_page.dart';
import '../screens/m1_01_rating_screen.dart';
import '../screens/m2_01_reward_screen.dart';
import '../screens/m2_02_voucher_screen.dart';
import '../screens/m2_04_referral_landing_screen.dart';
import '../screens/m2_08_cashier_screen.dart';
import '../screens/member_card_screen.dart';
import '../screens/complaint_tracking_screen.dart';
import '../screens/customer_portal_screen.dart';
import 'splash_page.dart';

const _splash = '/';
const _login = '/login';
const _onboarding = '/onboarding';
const _dashboard = '/dashboard';
const _branchComparison = '/reports/branch-comparison';
const _aiFeedback = '/reports/ai-feedback';
const _aiDigest = '/reports/ai-digest';
const _branches = '/branches';
const _staff = '/staff';
const _googlePlace = '/funnel/google-place';
const _reviewPlatforms = '/funnel/review-platforms';
const _brandSettings = '/brand-settings';
const _printMaterials = '/print-materials';
const _funnelKeywords = '/funnel/keywords';
const _alertChannels = '/alerts/channels';
const _complaints = '/complaints';
const _reviews = '/reviews';
const _socialReviewImage = '/reviews/social-image';
const _reviewWidgets = '/reviews/widgets';
const _autoReplyRules = '/reviews/auto-reply';
const _notifications = '/notifications';
const _today = '/today';
const _crisisAlerts = '/alerts/crisis';
const _urgentAlerts = '/alerts/urgent';
const _rewards = '/promotions';
const _cashier = '/cashier';
const _billingPlans = '/billing/plans';
const _billingSubscription = '/billing/subscription';
const _auditLogs = '/audit-logs';
const _apiKeys = '/api-keys';
const _posIntegrations = '/pos-integrations';
const _shiftReport = '/reports/shifts';
const _kpi = '/reports/kpi';
const _security = '/settings/security';
const _privacy = '/settings/privacy';
const _fraud = '/fraud';
const _mfa = '/mfa';
const _helpCenter = '/help';
const _checklist = '/setup/checklist';
const _supportTickets = '/support/tickets';
const _platformTickets = '/platform/support-tickets';
const _platformTenants = '/platform/tenants';
const _platformSaas = '/platform/saas-metrics';
const _platformFlags = '/platform/flags';
const _billingCheckout = '$_billingPlans/checkout';
const _billingResult = '$_billingPlans/result';

/// Các mục menu đã có màn thật; mục còn lại hiện trang "Sắp ra mắt".
const _builtPages = {
  _dashboard,
  '/settings',
  _branchComparison,
  _aiFeedback,
  _aiDigest,
  _today,
  _reviews,
  _socialReviewImage,
  _reviewWidgets,
  _autoReplyRules,
  _notifications,
  _branches,
  _staff,
  _googlePlace,
  _reviewPlatforms,
  '/funnel/ab-tests',
  _brandSettings,
  _funnelKeywords,
  _printMaterials,
  _alertChannels,
  _complaints,
  _crisisAlerts,
  _urgentAlerts,
  _rewards,
  _cashier,
  '/customers/retention',
  _privacy,
  _billingPlans,
  _billingSubscription,
  _auditLogs,
  _apiKeys,
  _posIntegrations,
  _shiftReport,
  _kpi,
  _security,
  _fraud,
  _helpCenter,
  _checklist,
  '/survey-builder',
  '/nps-analytics',
  _supportTickets,
  _platformTickets,
  _platformTenants,
  _platformSaas,
  _platformFlags,
  '/customers/segments',
  '/reports/referrals',
  '/reports/returning-detractors',
};

/// Điều hướng theo trạng thái phiên:
/// chưa đăng nhập → D3-01; đăng nhập nhưng chưa có cơ sở → D3-02; đã có cơ sở → khung admin (mặc định D5-01).
String? sessionRedirect(
  SessionStatus status,
  bool onboarded,
  Uri uri, {
  bool hasProfile = false,
  Map<String, bool> features = const {},
  String? role,
}) {
  final path = uri.path;

  // Luồng khách hàng quét mã QR (E1.1 - không cần đăng nhập) và M2-01 Nhận ưu đãi (E9.1), M2-03 Giới thiệu (E25.1)
  if (path == '/survey' ||
      path.startsWith('/s/') ||
      path.startsWith('/survey-form/') ||
      path.startsWith('/nps-survey/') ||
      path == '/reward' ||
      path == '/voucher' ||
      path == '/referral' ||
      path.startsWith('/referral/') ||
      path.startsWith('/reputation/') ||
      path.startsWith('/r/') ||
      path == '/member-card' ||
      path == '/complaint-tracking' ||
      path == '/customer-portal') {
    return null;
  }

  switch (status) {
    case SessionStatus.loadingProfile when hasProfile:
      // Đang làm mới hồ sơ đã có (ví dụ sau khi onboarding): giữ nguyên trang hiện tại.
      return null;
    // VNPAY chuyển trình duyệt về làm app tải lại: giữ trang kết quả trong lúc khôi phục phiên.
    case SessionStatus.initializing when path == _billingResult:
    case SessionStatus.loadingProfile when path == _billingResult:
      return null;
    case SessionStatus.initializing:
    case SessionStatus.loadingProfile:
    case SessionStatus.profileError:
      if (path == _splash) return null;
      // Tải lại trang giữa chừng: nhớ trang đang mở để quay lại sau khi khôi phục phiên.
      return menuItemFor(path) == null || path == _dashboard
          ? _splash
          : Uri(path: _splash, queryParameters: {'from': uri.toString()}).toString();
    case SessionStatus.mfaRequired:
      return path == _mfa ? null : _mfa;
    case SessionStatus.signedOut:
      return path == _login ? null : _login;
    case SessionStatus.ready:
      if (!onboarded) return path == _onboarding ? null : _onboarding;
      // Vừa hoàn tất bước 1 onboarding → bước 2 là D3-05.
      if (path == _onboarding) return '$_googlePlace?step=onboarding';
      if (path == _splash || path == _login || path == _mfa) {
        final from = Uri.tryParse(uri.queryParameters['from'] ?? '');
        final canReturn = from != null && !from.hasAuthority && menuItemFor(from.path) != null;
        return canReturn && roleCanOpen(role, from.path) ? from.toString() : homePathFor(role);
      }
      if (!roleCanOpen(role, path)) return homePathFor(role);
      // D6-12: cờ tính năng tắt thì chặn cả đường dẫn trực tiếp, không chỉ ẩn menu.
      if (path == _reviews && features['google_review_inbox'] == false) {
        return _dashboard;
      }
      return null;
  }
}

GoRouter createRouter(SessionController session) {
  return GoRouter(
    initialLocation: _splash,
    refreshListenable: session,
    redirect: (context, state) => sessionRedirect(
      session.status,
      session.isOnboarded,
      state.uri,
      hasProfile: session.me != null,
      features: session.features,
      role: session.membership?.role,
    ),
    routes: [
      GoRoute(
        path: '/survey',
        builder: (context, state) {
          final qr = state.uri.queryParameters['qr'] ?? 'MC-B04';
          final ref = state.uri.queryParameters['ref'];
          return M101RatingScreen(qrCode: qr, refCode: ref);
        },
      ),
      GoRoute(
        path: '/s/:code',
        builder: (context, state) {
          final qr = state.pathParameters['code'] ?? 'MC-B04';
          final ref = state.uri.queryParameters['ref'];
          return M101RatingScreen(qrCode: qr, refCode: ref);
        },
      ),
      GoRoute(
        path: '/survey-form/:templateId',
        builder: (context, state) => M601MultiSurveyPage(
          templateId: state.pathParameters['templateId']!,
        ),
      ),
      GoRoute(
        path: '/nps-survey/:businessId',
        builder: (context, state) => M601NpsSurveyPage(
          businessId: state.pathParameters['businessId']!,
          branchId: state.uri.queryParameters['branchId'],
        ),
      ),
      GoRoute(
        path: '/reward',
        builder: (context, state) {
          final businessId = state.uri.queryParameters['businessId'] ?? '';
          return M201RewardScreen(businessId: businessId);
        },
      ),
      GoRoute(
        path: '/voucher',
        builder: (context, state) {
          // SCRUM-549: khôi phục voucher từ query sau F5/reload (URL được đồng bộ
          // bằng history.replaceState khi màn voucher hiển thị).
          final q = state.uri.queryParameters;
          final code = q['voucherCode'] ?? '';
          if (code.trim().isEmpty) return const M202VoucherScreen();
          return M202VoucherScreen(
            offer: RewardOffer(
              rewardId: q['rewardId'] ?? '',
              name: q['name'] ?? '',
              type: q['type'] ?? '',
              value: int.tryParse(q['value'] ?? '') ?? 0,
              voucherCode: code,
              conditions: q['conditions'],
              expiresAt: q['expiresAt'],
            ),
          );
        },
      ),
      GoRoute(
        path: '/r/:code',
        builder: (context, state) => M204ReferralLandingScreen(
          referralCode: state.pathParameters['code'] ?? '',
        ),
      ),
      GoRoute(
        path: '/referral/:code',
        builder: (context, state) => M204ReferralLandingScreen(
          referralCode: state.pathParameters['code'] ?? '',
        ),
      ),
      GoRoute(
        path: '/referral',
        builder: (context, state) => M204ReferralLandingScreen(
          referralCode: state.uri.queryParameters['code'] ?? '',
        ),
      ),
      GoRoute(
        path: '/reputation/:slug',
        builder: (context, state) => PublicReputationPage(
          slug: state.pathParameters['slug'] ?? '',
        ),
      ),
      GoRoute(
        path: '/member-card',
        builder: (context, state) =>
            MemberCardScreen(token: state.uri.queryParameters['token'] ?? ''),
      ),
      GoRoute(
        path: '/complaint-tracking',
        builder: (context, state) => ComplaintTrackingScreen(
          token: state.uri.queryParameters['token'] ?? '',
        ),
      ),
      GoRoute(
        path: '/customer-portal',
        builder: (context, state) => CustomerPortalScreen(
          token: state.uri.queryParameters['token'] ?? '',
        ),
      ),
      GoRoute(
        path: _splash,
        builder: (context, state) => SplashPage(session: session),
      ),
      GoRoute(
        path: _login,
        builder: (context, state) =>
            AuthPage(session: session, securityApi: SecurityApi(session.api)),
      ),
      GoRoute(
        path: _mfa,
        builder: (context, state) => MfaVerifyPage(session: session),
      ),
      GoRoute(
        path: _onboarding,
        builder: (context, state) => OnboardingPage(session: session),
      ),
      ShellRoute(
        builder: (context, state, child) => AdminShell(
          session: session,
          location: state.uri.path,
          child: child,
        ),
        routes: [
          GoRoute(
            path: _dashboard,
            // E35.1: trên điện thoại, màn mặc định sau đăng nhập là M6-02 (trang chủ trong ngày).
            builder: (context, state) =>
                MediaQuery.sizeOf(context).width < AdminShell.phoneWidth
                ? MobileTodayPage(session: session)
                : DashboardPage(session: session),
          ),
          GoRoute(
            path: _aiDigest,
            builder: (context, state) => AiDigestPage(session: session),
          ),
          GoRoute(
            path: _aiFeedback,
            builder: (context, state) => AiFeedbackPage(session: session),
          ),
          GoRoute(
            path: _branchComparison,
            builder: (context, state) => BranchComparisonPage(session: session),
          ),
          GoRoute(
            path: _branches,
            builder: (context, state) => BranchesPage(session: session),
          ),
          GoRoute(
            path: _staff,
            builder: (context, state) => StaffPage(session: session),
          ),
          GoRoute(
            path: _googlePlace,
            builder: (context, state) => GooglePlacePage(
              session: session,
              isOnboardingStep:
                  state.uri.queryParameters['step'] == 'onboarding',
            ),
          ),
          GoRoute(
            path: _funnelKeywords,
            builder: (context, state) => FunnelSettingsPage(session: session),
          ),
          GoRoute(
            path: _reviewPlatforms,
            builder: (context, state) => ReviewPlatformsPage(session: session),
          ),
          GoRoute(
            path: '/funnel/ab-tests',
            builder: (context, state) => AbTestsPage(session: session),
          ),
          GoRoute(
            path: _printMaterials,
            builder: (context, state) {
              if (state.uri.queryParameters['view'] == 'export' ||
                  state.uri.queryParameters['tab'] == 'export') {
                return D311PrintNfcPage(session: session);
              }
              return D309QrStudioPage(session: session);
            },
          ),
          GoRoute(
            path: '/qr-management',
            builder: (context, state) {
              return D310QrManagementPage(session: session);
            },
          ),
          GoRoute(
            path: '/print-nfc',
            builder: (context, state) => D311PrintNfcPage(session: session),
          ),
          GoRoute(
            path: _alertChannels,
            builder: (context, state) => AlertChannelsPage(session: session),
          ),
          GoRoute(
            path: _today,
            builder: (context, state) => MobileTodayPage(session: session),
          ),
          GoRoute(
            path: _complaints,
            builder: (context, state) => ComplaintsPage(session: session),
          ),
          GoRoute(
            path: _notifications,
            builder: (context, state) =>
                NotificationInboxPage(session: session),
          ),
          GoRoute(
            path: _reviews,
            builder: (context, state) => ReviewInboxPage(session: session),
          ),
          GoRoute(
            path: _socialReviewImage,
            builder: (context, state) => SocialReviewImagePage(session: session),
          ),
          GoRoute(
            path: _reviewWidgets,
            builder: (context, state) => ReviewWidgetPage(session: session),
          ),
          GoRoute(
            path: _autoReplyRules,
            builder: (context, state) => AutoReplyRulesPage(session: session),
          ),
          GoRoute(
            path: '/complaints/:feedbackId',
            builder: (context, state) => ComplaintDetailPage(
              session: session,
              feedbackId: state.pathParameters['feedbackId']!,
            ),
          ),
          GoRoute(
            path: _urgentAlerts,
            builder: (context, state) => UrgentAlertsPage(session: session),
          ),
          GoRoute(
            path: _crisisAlerts,
            builder: (context, state) => CrisisAlertsPage(session: session),
          ),
          GoRoute(
            path: _rewards,
            builder: (context, state) => RewardsPage(session: session),
          ),
          GoRoute(
            path: '/members',
            builder: (context, state) => LoyaltyPage(session: session),
          ),
          GoRoute(
            path: '/members/tiers',
            builder: (context, state) => LoyaltyTiersPage(session: session),
          ),
          GoRoute(
            path: _cashier,
            builder: (context, state) => M208CashierScreen(session: session),
          ),
          GoRoute(
            path: '/customers/segments',
            builder: (context, state) => CustomerSegmentsPage(session: session),
          ),
          GoRoute(
            path: '/customers/retention',
            builder: (context, state) =>
                RetentionCampaignsPage(session: session),
          ),
          GoRoute(
            path: '/reports/referrals',
            builder: (context, state) => ReferralAnalyticsPage(session: session),
          ),
          GoRoute(
            path: '/reports/returning-detractors',
            builder: (context, state) => ReturningCustomersPage(session: session),
          ),
          GoRoute(
            path: _brandSettings,
            builder: (context, state) => BrandSettingsPage(session: session),
          ),
          GoRoute(
            path: _apiKeys,
            builder: (context, state) => ApiKeysPage(session: session),
          ),
          GoRoute(
            path: _kpi,
            builder: (context, state) => KpiPage(session: session),
          ),
          GoRoute(
            path: _shiftReport,
            builder: (context, state) => ShiftReportPage(session: session),
          ),
          GoRoute(
            path: _posIntegrations,
            builder: (context, state) => PosIntegrationsPage(session: session),
          ),
          GoRoute(
            path: _helpCenter,
            builder: (context, state) => HelpCenterPage(session: session),
          ),
          GoRoute(
            path: _checklist,
            builder: (context, state) => ChecklistPage(session: session),
          ),
          GoRoute(
            path: '/survey-builder',
            builder: (context, state) => SurveyBuilderPage(session: session),
          ),
          GoRoute(
            path: '/nps-analytics',
            builder: (context, state) => NpsAnalyticsPage(session: session),
          ),
          GoRoute(
            path: _supportTickets,
            builder: (context, state) => TicketPage(session: session),
          ),
          GoRoute(
            path: _platformTickets,
            builder: (context, state) => PlatformTicketPage(session: session),
          ),
          GoRoute(
            path: _platformTenants,
            builder: (context, state) => PlatformTenantPage(session: session),
          ),
          GoRoute(
            path: _platformSaas,
            builder: (context, state) => SaasMetricsPage(session: session),
          ),
          GoRoute(
            path: _platformFlags,
            builder: (context, state) => PlatformFlagsPage(session: session),
          ),
          GoRoute(
            path: _billingPlans,
            builder: (context, state) => PricingPage(session: session),
          ),
          GoRoute(
            path: _billingSubscription,
            builder: (context, state) => SubscriptionPage(session: session),
          ),
          GoRoute(
            path: _auditLogs,
            builder: (context, state) => AuditLogsPage(session: session),
          ),
          GoRoute(
            path: '/settings',
            builder: (context, state) => SystemSettingsPage(session: session),
          ),
          GoRoute(
            path: _security,
            builder: (context, state) => AccountSecurityPage(session: session),
          ),
          GoRoute(
            path: _privacy,
            builder: (context, state) => PrivacyRetentionPage(session: session),
          ),
          GoRoute(
            path: _fraud,
            builder: (context, state) => FraudProtectionPage(session: session),
          ),
          GoRoute(
            path: _billingCheckout,
            builder: (context, state) => CheckoutPage(
              session: session,
              planId: state.uri.queryParameters['planId'],
              cycle: BillingCycle.fromApi(state.uri.queryParameters['cycle']),
            ),
          ),
          GoRoute(
            path: _billingResult,
            builder: (context, state) => PaymentResultPage(
              session: session,
              transactionCode: state.uri.queryParameters['code'],
            ),
          ),
          for (final item in adminMenu.where(
            (i) => !_builtPages.contains(i.path),
          ))
            GoRoute(
              path: item.path,
              builder: (context, state) => ComingSoonPage(item: item),
            ),
        ],
      ),
    ],
    errorBuilder: (context, state) =>
        const Scaffold(body: Center(child: Text('Không tìm thấy trang.'))),
  );
}
