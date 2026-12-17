// ignore_for_file: avoid_web_libraries_in_flutter, deprecated_member_use
import 'dart:html' as html;

/// SCRUM-549: giữ voucher trong localStorage + đồng bộ URL (#/voucher?...) để
/// tải lại trang (F5) vẫn khôi phục được mã voucher.
const _voucherStorageKey = 'cxshield:voucherOffer';

String? readPersistedVoucherJson() {
  try {
    return html.window.localStorage[_voucherStorageKey];
  } catch (_) {
    return null;
  }
}

void persistVoucherJson(String json) {
  try {
    html.window.localStorage[_voucherStorageKey] = json;
  } catch (_) {
    // Bỏ qua khi storage bị chặn (private mode/quota) — URL vẫn là đường khôi phục chính.
  }
}

void syncVoucherUrl(String query) {
  try {
    // replaceState không phát sự kiện hashchange nên không kích hoạt điều hướng GoRouter.
    html.window.history.replaceState(null, '', '#/voucher?$query');
  } catch (_) {
    // Bỏ qua lỗi history (sandbox iframe…) — localStorage vẫn giữ state.
  }
}
