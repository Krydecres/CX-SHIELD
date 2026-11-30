import '../../core/models/account_models.dart';
import '../d3_02_onboarding/onboarding_validators.dart';

const branchStatuses = ['ACTIVE', 'INACTIVE', 'CLOSED'];

final _branchCodePattern = RegExp(r'^[A-Za-z0-9_-]{2,32}$');

String branchStatusLabel(String? status) => switch (status?.toUpperCase()) {
      'ACTIVE' || null => 'Đang hoạt động',
      'INACTIVE' => 'Tạm ngưng',
      'CLOSED' => 'Đã đóng',
      final other => other,
    };

String? validateBranchCode(String? value) {
  final text = value?.trim() ?? '';
  if (text.isEmpty) return 'Vui lòng nhập mã chi nhánh.';
  if (!_branchCodePattern.hasMatch(text)) {
    return 'Mã chi nhánh gồm 2–32 ký tự chữ không dấu, số, dấu - hoặc _.';
  }
  return null;
}

String? validateRequiredBranchName(String? value) {
  final text = value?.trim() ?? '';
  if (text.isEmpty) return 'Vui lòng nhập tên chi nhánh.';
  if (text.length > 120) return 'Tên chi nhánh tối đa 120 ký tự.';
  return null;
}

String? validateBranchAddress(String? value) {
  if ((value?.trim().length ?? 0) > 300) return 'Địa chỉ tối đa 300 ký tự.';
  return null;
}

String? validateBranchHotline(String? value) => validatePhone(value);

String normalizeBranchCode(String value) => value.trim().toUpperCase();

String? normalizeOptionalText(String value) {
  final trimmed = value.trim();
  return trimmed.isEmpty ? null : trimmed;
}

String? normalizeOptionalHotline(String value) {
  final normalized = normalizePhone(value);
  return normalized.isEmpty ? null : normalized;
}

/// Gợi ý mã chi nhánh tiếp theo chưa trùng trong cơ sở (ví dụ CN02, CN03).
String suggestNextBranchCode(List<Branch> branches) {
  final used = branches.map((b) => b.code.trim().toUpperCase()).toSet();
  var index = branches.length + 1;
  while (true) {
    final candidate = 'CN${index.toString().padLeft(2, '0')}';
    if (!used.contains(candidate)) return candidate;
    index++;
  }
}
