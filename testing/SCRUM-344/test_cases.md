# Test Cases — SCRUM-344 ([E19.2] qa-wb)

- **Story cha**: SCRUM-167 (E19.2)
- **Task code**: SCRUM-270
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-344-01 | Chuẩn hóa SĐT +84987654321 và 0987 654 321 về cùng 0987654321 | normalizePhone() trả về cùng chuỗi chuẩn | **PASS** |
| TC-344-02 | Chống lách giới hạn bằng định dạng +84 khi SĐT nội địa đã đạt hạn mức mặc định 1/30 ngày | Ném ApiException 429 REWARD_FREQUENCY_LIMIT_EXCEEDED, không tạo voucher mới | **PASS** |
| TC-344-03 | Cấu hình hạn mức tùy chỉnh 2 lần / 7 ngày | Cho phép lần 2 (prior=1) và chặn lần 3 (prior=2) với 429 | **PASS** |
| TC-344-04 | Khách đang có voucher ACTIVE gửi lại yêu cầu | Trả lại đúng mã CX-ACTIVE (idempotent), không đếm tần suất mới | **PASS** |
| TC-344-05 | Cơ sở chưa cấu hình chương trình quà | Trả 400 REWARD_NOT_CONFIGURED | **PASS** |
