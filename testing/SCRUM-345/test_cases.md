# Test Cases — SCRUM-345 ([E19.2] qa-bb)

- **Story cha**: SCRUM-167 (E19.2)
- **Task code**: SCRUM-270
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-345-01 | Nhận voucher lần đầu với SĐT 0987654321 | Cấp mã CX-4AFAEA (201 Created), ghi vào bảng vouchers | **PASS** |
| TC-345-02 | Nhận lại cùng SĐT 0987654321 khi voucher còn ACTIVE | Trả lại đúng mã CX-4AFAEA (idempotent) | **PASS** |
| TC-345-03 | Thu ngân đổi mã CX-4AFAEA (USED) rồi khách dùng 0987654321 nhận tiếp trên UI M2-01 | Bị chặn HTTP 429; UI hiển thị banner đỏ "Số điện thoại này đã nhận tối đa 1 ưu đãi trong 30 ngày gần nhất" | **PASS** |
| TC-345-04 | Thử lách giới hạn bằng +84987654321 | Backend chuẩn hóa về 0987654321 và chặn HTTP 429 REWARD_FREQUENCY_LIMIT_EXCEEDED | **PASS** |
| TC-345-05 | Nhập SĐT mới 0987654322 trên UI M2-01 | Cấp mã mới CX-C20E30 thành công; xác minh dòng thật trên Supabase vouchers | **PASS** |
