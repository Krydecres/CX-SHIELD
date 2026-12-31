import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:google_fonts/google_fonts.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import 'app/router.dart';
import 'core/api/api_client.dart';
import 'core/auth/backend_auth.dart';
import 'core/config/app_config.dart';
import 'core/session/session_controller.dart';
import 'core/theme/app_theme.dart';
import 'core/theme/theme_controller.dart';
import 'features/e35_1_mobile_app/push_device_api.dart';
import 'features/e35_1_mobile_app/push_device_registrar.dart';
import 'features/e35_2_push_notifications/push_messaging.dart';
import 'screens/m1_01_rating_screen.dart';
import 'screens/member_card_screen.dart';
import 'screens/complaint_tracking_screen.dart';
import 'screens/customer_portal_screen.dart';

/// Trích xuất mã QR từ URL (nếu là luồng khách hàng quét mã).
/// Chỉ nhận qua tham số ?qr= hoặc đường dẫn /s/{mã}.
/// Tuyệt đối KHÔNG nhận ?code= vì Supabase dùng cho luồng xác thực OAuth / email / đặt lại mật khẩu.
String? extractQrCode(Uri uri) {
  if (uri.queryParameters.containsKey('qr')) {
    final val = uri.queryParameters['qr']?.trim();
    if (val != null && val.isNotEmpty) return val;
  }
  if (uri.pathSegments.length >= 2 && uri.pathSegments.first == 's') {
    final val = uri.pathSegments[1].trim();
    if (val.isNotEmpty) return val;
  }
  return null;
}

/// SCRUM-549: nhận diện lần tải lại trang tại màn voucher (`#/voucher?...`).
/// Cần thiết vì luồng QR dùng `?qr=` chạy [SurveyStandaloneApp] — sau F5 tại
/// màn voucher, query `?qr=` vẫn còn nên nếu không nhận diện route voucher,
/// app sẽ mở lại màn đánh giá và mất voucher. Khi đúng route này, main()
/// phải vào full app để GoRouter khôi phục voucher từ query parameter.
bool isVoucherRestoreRoute(Uri uri) {
  final fragment = uri.fragment;
  if (fragment.isEmpty) return false;
  final fragUri = Uri.tryParse(fragment);
  return fragUri != null && fragUri.path == '/voucher';
}

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();

  final memberCardToken = extractMemberCardToken(Uri.base);
  if (memberCardToken != null) {
    runApp(MemberCardStandaloneApp(token: memberCardToken));
    return;
  }
  // SCRUM-299: liên kết theo dõi khiếu nại là trang công khai, mở được không cần đăng nhập.
  final complaintToken = extractComplaintTrackingToken(Uri.base);
  if (complaintToken != null) {
    runApp(ComplaintTrackingStandaloneApp(token: complaintToken));
    return;
  }
  final customerPortalUri = _customerPortalUri(Uri.base);
  if (customerPortalUri != null) {
    runApp(
      CustomerPortalStandaloneApp(
        token: customerPortalUri.queryParameters['token'] ?? '',
      ),
    );
    return;
  }

  // Kiểm tra luồng khảo sát QR của khách hàng (E1.1 - không cần đăng nhập hay cấu hình Supabase)
  String qrCode = 'MC-B04';
  bool hasQrParam = false;
  try {
    final uri = Uri.base;
    final detectedQr = extractQrCode(uri);
    if (detectedQr != null) {
      qrCode = detectedQr;
      hasQrParam = true;
    }
  } catch (_) {}

  // Nếu không có cấu hình Supabase (hoặc có param QR), chạy thẳng luồng khảo sát khách hàng M1
  // SCRUM-549: ngoại trừ lần tải lại tại route /voucher — khi đó vào full app để
  // GoRouter khôi phục voucher từ query, thay vì mở lại màn đánh giá standalone.
  var hasVoucherRoute = false;
  try {
    hasVoucherRoute = isVoucherRestoreRoute(Uri.base);
  } catch (_) {}
  if (!hasVoucherRoute && (!AppConfig.isConfigured || hasQrParam)) {
    runApp(SurveyStandaloneApp(qrCode: qrCode, refCode: extractRefCode(Uri.base)));
    return;
  }
  if (hasVoucherRoute && !AppConfig.isConfigured) {
    runApp(const _MissingConfigApp());
    return;
  }

  AppTheme.fontStyle = (style) => GoogleFonts.beVietnamPro(textStyle: style);
  await Supabase.initialize(
    url: AppConfig.supabaseUrl,
    publishableKey: AppConfig.supabasePublishableKey,
  );
  final theme = await ThemeController.load();
  // Phiên email/mật khẩu do backend cấp được lưu ở máy; khôi phục trước khi dựng app.
  await BackendAuth.instance.restore();
  final session = SessionController(api: ApiClient());
  // E35.1: bản Android/iOS tự đăng ký thiết bị sau khi đăng nhập; web và desktop bỏ qua.
  // E35.2: token FCM được lấy lúc mở app (chưa đăng nhập) nên phải đọc lại khi đăng ký.
  final pushDevices = PushDeviceRegistrar(PushDeviceApi(session.api));
  pushDevices.tokenProvider = () async => PushMessaging.currentToken;
  session.pushDevices = pushDevices;
  runApp(CxShieldApp(session: session, theme: theme));
}

/// Mã giới thiệu trong link chia sẻ `/s/{mã QR}?ref={mã}` (E25.1), dạng đường dẫn hoặc dạng `#/s/...`.
String? extractRefCode(Uri uri) {
  final ref = (uri.queryParameters['ref'] ?? Uri.tryParse(uri.fragment)?.queryParameters['ref'])?.trim();
  return ref == null || ref.isEmpty ? null : ref;
}

String? extractMemberCardToken(Uri uri) {
  final route = Uri.tryParse(uri.fragment);
  if (route == null || route.path != '/member-card') return null;
  final token = route.queryParameters['token']?.trim();
  return token == null || token.isEmpty ? null : token;
}

String? extractComplaintTrackingToken(Uri uri) {
  final fragment = uri.fragment;
  if (fragment.isEmpty) return null;
  final route = Uri.tryParse(fragment);
  if (route == null || route.path != '/complaint-tracking') return null;
  final token = route.queryParameters['token']?.trim();
  return token == null || token.isEmpty ? null : token;
}

Uri? _customerPortalUri(Uri uri) {
  if (uri.path == '/customer-portal') return uri;
  if (uri.fragment.isEmpty) return null;
  final fragmentUri = Uri.tryParse(uri.fragment);
  return fragmentUri?.path == '/customer-portal' ? fragmentUri : null;
}

/// Ứng dụng độc lập dành cho khách hàng quét mã QR (E1.1: hiển thị tức thì dưới 1 giây, không cần login)
class SurveyStandaloneApp extends StatelessWidget {
  final String qrCode;
  final String? refCode;

  const SurveyStandaloneApp({super.key, required this.qrCode, this.refCode});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Khảo sát trải nghiệm',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        useMaterial3: true,
        colorScheme: ColorScheme.fromSeed(
          seedColor: const Color(0xFF2C1810),
          primary: const Color(0xFF2C1810),
        ),
        scaffoldBackgroundColor: const Color(0xFFF9FAFB),
      ),
      home: M101RatingScreen(qrCode: qrCode, refCode: refCode),
    );
  }
}

class CxShieldApp extends StatefulWidget {
  const CxShieldApp({super.key, required this.session, required this.theme});

  final SessionController session;
  final ThemeController theme;

  @override
  State<CxShieldApp> createState() => _CxShieldAppState();
}

class _CxShieldAppState extends State<CxShieldApp> {
  late final _router = createRouter(widget.session);

  @override
  void initState() {
    super.initState();
    // E35.2 / X6-01: nhận thông báo đẩy và mở đúng hồ sơ khi bấm vào banner.
    // Chỉ Android/iOS; web bỏ qua nên không cần cấu hình Firebase khi build web.
    PushMessaging.start(
      openLink: (path) async => _router.go(path),
      onToken: (token) async => widget.session.pushDevices?.updateToken(token),
    );
  }

  @override
  Widget build(BuildContext context) {
    return ThemeScope(
      controller: widget.theme,
      child: ListenableBuilder(
        listenable: widget.theme,
        builder: (context, _) => MaterialApp.router(
          title: 'Review Funnel · CX-SHIELD',
          debugShowCheckedModeBanner: false,
          theme: AppTheme.light(),
          darkTheme: AppTheme.dark(),
          themeMode: widget.theme.mode,
          routerConfig: _router,
          locale: const Locale('vi'),
          supportedLocales: const [Locale('vi'), Locale('en')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
        ),
      ),
    );
  }
}

class _MissingConfigApp extends StatelessWidget {
  const _MissingConfigApp();

  @override
  Widget build(BuildContext context) {
    return const MaterialApp(
      debugShowCheckedModeBanner: false,
      home: Scaffold(
        body: Center(
          child: Text(
            'Thiếu cấu hình Supabase.\nChạy: flutter run -d chrome --web-port 3000 --dart-define-from-file=config/app.json',
            textAlign: TextAlign.center,
          ),
        ),
      ),
    );
  }
}
