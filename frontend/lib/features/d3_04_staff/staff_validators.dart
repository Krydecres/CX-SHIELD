final _emailPattern = RegExp(r'^[^@\s]+@[^@\s]+\.[^@\s]+$');

String? validateStaffEmail(String? value) {
  final text = value?.trim() ?? '';
  if (text.isEmpty) return 'Vui lòng nhập email của tài khoản đã đăng ký.';
  if (text.length > 255) return 'Email tối đa 255 ký tự.';
  if (!_emailPattern.hasMatch(text)) return 'Email không đúng định dạng.';
  return null;
}

String? validateStaffCode(String? value) {
  final text = value?.trim() ?? '';
  if (text.length > 50) return 'Mã nhân sự tối đa 50 ký tự.';
  return null;
}

String? validateBranchSelection({
  required String role,
  required String status,
  required List<String> branchIds,
}) {
  if (role == 'OWNER' || status != 'ACTIVE') return null;
  if (branchIds.isEmpty) return 'Vui lòng chọn ít nhất một chi nhánh phụ trách.';
  return null;
}
