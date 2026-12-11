/// Một chính sách mật khẩu duy nhất cho toàn ứng dụng (D6-01 · SCRUM-587).
///
/// Trước đây form đổi mật khẩu yêu cầu 10 ký tự có chữ hoa và chữ số, còn hộp thoại
/// khôi phục qua SMS chỉ yêu cầu 8 ký tự — người dùng có thể hạ cấp mật khẩu qua
/// đường khôi phục. Backend cũng dùng đúng chính sách này (`PasswordPolicyRules`).
const int kPasswordMinLength = 10;
const int kPasswordMaxLength = 72;

/// Câu mô tả ngắn dùng cho subtitle/hint của form.
const String kPasswordPolicyHint = 'Tối thiểu 10 ký tự, có chữ hoa và chữ số.';

String? validateNewPasswordStrong(String? value) {
  final text = value ?? '';
  if (text.length < kPasswordMinLength) {
    return 'Mật khẩu mới cần tối thiểu $kPasswordMinLength ký tự.';
  }
  if (text.length > kPasswordMaxLength) {
    return 'Mật khẩu mới không được vượt quá $kPasswordMaxLength ký tự.';
  }
  if (!RegExp(r'[A-Z]').hasMatch(text)) return 'Mật khẩu mới cần có ít nhất 1 chữ hoa.';
  if (!RegExp(r'[0-9]').hasMatch(text)) return 'Mật khẩu mới cần có ít nhất 1 chữ số.';
  return null;
}
