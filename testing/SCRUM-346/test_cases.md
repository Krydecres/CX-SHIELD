# Test Cases — SCRUM-346 ([E19.2] qa-auto)

- **Story cha**: SCRUM-167 (E19.2)
- **Task code**: SCRUM-270
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-346-01 | Hiển thị thông báo lỗi 429 khi SĐT vượt tần suất | Hiển thị rõ cảnh báo tối đa 1 ưu đãi / 30 ngày, không hiện màn thành công | **PASS** |
| TC-346-02 | Nhập +84987654321 gửi lên backend và xử lý 429 | Gửi đúng payload và hiển thị cảnh báo giới hạn | **PASS** |
| TC-346-03 | SĐT mới hợp lệ 0987654322 nhận voucher CX-FRESH9 | Hiển thị "Nhận ưu đãi thành công" kèm mã CX-FRESH9 | **PASS** |
| TC-346-04 | validateRewardPhone chặn chuỗi rỗng, chứa chữ, thiếu chữ số | Validate chính xác | **PASS** |
