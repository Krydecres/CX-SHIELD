# Test Cases — SCRUM-328 ([E26.1] qa-auto)

- **Story cha**: SCRUM-183 (E26.1)
- **Task code**: SCRUM-264
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-328-01 | Hiển thị hotline và kích hoạt tel:0909777666 khi bấm Gọi Trực Tiếp | URI tel: được gọi chính xác | **PASS** |
| TC-328-02 | Gửi SĐT VN hợp lệ 0909888777 qua form gọi lại | Gọi API với đúng responseId & SĐT, hiển thị "Đã gửi yêu cầu khẩn cấp!" | **PASS** |
| TC-328-03 | Nhập SĐT sai định dạng 12345 | Hiển thị lỗi validation "Số điện thoại Việt Nam không hợp lệ.", không gọi API | **PASS** |
| TC-328-04 | Thiếu hotline & responseId=null | Hiển thị "Chưa có hotline được cấu hình" và vô hiệu nút gửi yêu cầu gọi lại | **PASS** |
