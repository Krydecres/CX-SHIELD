import 'package:flutter/services.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import '../../core/api/api_client.dart';
import '../../core/validators/password_policy.dart';

/// Đổi lỗi Supabase Auth thành thông báo tiếng Việt rõ ràng (E7.1).
String authErrorMessage(Object error) {
  // Lỗi từ API đăng nhập của backend đã là tiếng Việt.
  if (error is ApiException) return error.message;
  // Google Sign-In trên Android/iOS. Mã 10: tên gói và SHA-1 của bản cài chưa khai báo trong Google Cloud.
  if (error is PlatformException) {
    if (error.code == 'network_error') return 'Không kết nối được Google. Vui lòng kiểm tra mạng và thử lại.';
    if ((error.message ?? '').contains('ApiException: 10')) {
      return 'Ứng dụng này chưa được khai báo đăng nhập Google. Vui lòng đăng nhập bằng email.';
    }
    return 'Đăng nhập Google không thành công. Vui lòng thử lại.';
  }
  if (error is AuthException) {
    switch (error.code) {
      case 'invalid_credentials':
        return 'Email hoặc mật khẩu không đúng.';
      case 'user_already_exists':
      case 'email_exists':
        return 'Email này đã được đăng ký. Vui lòng đăng nhập hoặc dùng "Quên mật khẩu?".';
      case 'email_not_confirmed':
        return 'Email chưa được xác nhận. Vui lòng mở hộp thư và bấm vào liên kết xác nhận.';
      case 'weak_password':
        return 'Mật khẩu quá yếu. Hãy dùng ít nhất 8 ký tự gồm chữ và số.';
      case 'over_email_send_rate_limit':
      case 'over_request_rate_limit':
        return 'Bạn thao tác quá nhanh. Vui lòng thử lại sau ít phút.';
      case 'validation_failed':
      case 'email_address_invalid':
        return 'Email không hợp lệ.';
      case 'signup_disabled':
        return 'Hệ thống đang tạm khoá đăng ký mới.';
      case 'provider_disabled':
        return 'Đăng nhập bằng Google chưa được bật trên hệ thống.';
    }
    if (error.message.toLowerCase().contains('invalid login credentials')) {
      return 'Email hoặc mật khẩu không đúng.';
    }
    if (error.message.toLowerCase().contains('already registered')) {
      return 'Email này đã được đăng ký. Vui lòng đăng nhập hoặc dùng "Quên mật khẩu?".';
    }
    // D6-01 / SCRUM-586: Supabase trả tiếng Anh cho mã TOTP sai hoặc đã dùng.
    final lower = error.message.toLowerCase();
    if (lower.contains('totp') || lower.contains('mfa')) {
      if (lower.contains('expired')) {
        return 'Mã xác thực đã hết hạn. Vui lòng lấy mã mới từ ứng dụng Authenticator.';
      }
      if (lower.contains('rate') || lower.contains('too many')) {
        return 'Bạn nhập sai quá nhiều lần. Vui lòng thử lại sau ít phút.';
      }
      return 'Mã xác thực không đúng. Vui lòng nhập lại 6 chữ số đang hiển thị trong ứng dụng Authenticator.';
    }
    return error.message;
  }
  return 'Không kết nối được máy chủ xác thực. Vui lòng thử lại.';
}

final _emailPattern = RegExp(r'^[^\s@]+@[^\s@]+\.[^\s@]+$');

String? validateEmail(String? value) {
  final email = value?.trim() ?? '';
  if (email.isEmpty) return 'Vui lòng nhập email.';
  if (!_emailPattern.hasMatch(email)) return 'Email không hợp lệ.';
  return null;
}

String? validatePassword(String? value, {required bool isRegister}) {
  final password = value ?? '';
  if (password.isEmpty) return 'Vui lòng nhập mật khẩu.';
  if (isRegister) {
    // Cùng chính sách mật khẩu với backend (PasswordPolicyRules): tối thiểu 10 ký tự, có chữ hoa và chữ số.
    if (password.length < kPasswordMinLength) return 'Mật khẩu tối thiểu $kPasswordMinLength ký tự.';
    if (password.length > kPasswordMaxLength) return 'Mật khẩu không được vượt quá $kPasswordMaxLength ký tự.';
    if (!RegExp(r'[A-Z]').hasMatch(password)) return 'Mật khẩu cần có ít nhất 1 chữ hoa.';
    if (!RegExp(r'[0-9]').hasMatch(password)) return 'Mật khẩu cần có ít nhất 1 chữ số.';
  }
  return null;
}
