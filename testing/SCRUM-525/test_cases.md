# Test Cases — SCRUM-525 ([E35.1] qa-wb)

- **Story cha**: SCRUM-475 (E35.1)
- **Task code**: SCRUM-491
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-525-01 | Đăng ký thiết bị ANDROID/IOS/WEB (không phân biệt hoa thường) | Chuẩn hóa platform viết hoa, trả về đúng danh sách 3 thiết bị | **PASS** |
| TC-525-02 | Từ chối request null, deviceId rỗng hoặc vượt quá 128 ký tự | Trả 400 BAD_REQUEST / DEVICE_ID_REQUIRED | **PASS** |
| TC-525-03 | Từ chối platform không hỗ trợ (WINDOWS_PHONE) | Trả 400 BAD_REQUEST | **PASS** |
| TC-525-04 | Xử lý an toàn khi chưa chạy migration (supportsDeviceId=false) | Trả 400 MOBILE_MIGRATION_REQUIRED | **PASS** |
| TC-525-05 | Thu hồi 1 thiết bị qua revoke() | Chỉ xóa thiết bị được chỉ định, giữ lại các thiết bị khác | **PASS** |
| TC-525-06 | Cô lập danh sách thiết bị giữa 2 tài khoản khác nhau | User khác không thấy thiết bị của User 1 | **PASS** |
