/// SCRUM-549: lưu/khôi phục voucher trên nền tảng không có web storage là no-op.
String? readPersistedVoucherJson() => null;

void persistVoucherJson(String json) {}

void syncVoucherUrl(String query) {}
