import 'recaptcha_service_stub.dart'
    if (dart.library.js_interop) 'recaptcha_service_web.dart' as impl;

/// Dịch vụ lấy token Google reCAPTCHA v3 trên Flutter Web.
/// Trên các nền tảng khác hoặc khi chưa cấu hình RECAPTCHA_SITE_KEY, trả về null.
class RecaptchaService {
  const RecaptchaService._();

  static const String actionSubmitFeedback = 'submit_feedback';

  static Future<String?> execute(String action) => impl.executeRecaptcha(action);
}
