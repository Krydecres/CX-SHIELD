import 'dart:js_interop';
import 'package:cx_shield/core/config/app_config.dart';

@JS('cxShieldRecaptcha.execute')
external JSPromise<JSString> _jsExecuteRecaptcha(JSString siteKey, JSString action);

Future<String?> executeRecaptcha(String action) async {
  const siteKey = AppConfig.recaptchaSiteKey;
  if (siteKey.isEmpty) {
    return null;
  }
  final jsToken = await _jsExecuteRecaptcha(siteKey.toJS, action.toJS)
      .toDart
      .timeout(const Duration(seconds: 10));
  final token = jsToken.toDart;
  return token.isEmpty ? null : token;
}
