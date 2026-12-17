# Test Cases — SCRUM-327 ([E26.1] qa-bb)

- **Story cha**: SCRUM-183 (E26.1)
- **Task code**: SCRUM-264
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-327-01 | Mở link QR khảo sát công khai /#/s/MC-BAN846 | Hiển thị đầy đủ 5 sao và nút "Cần hỗ trợ gấp tại bàn? Bấm vào đây" | **PASS** |
| TC-327-02 | Mở màn M1-05 Hỗ trợ khẩn cấp tại bàn | Hiển thị hotline chi nhánh 0909777666, nút Gọi trực tiếp và form yêu cầu gọi lại | **PASS** |
| TC-327-03 | Truy cập M1-05 khi chưa hoàn tất đánh giá (responseId=null) | Nút gửi yêu cầu gọi lại bị vô hiệu hóa kèm cảnh báo hoàn tất đánh giá trước | **PASS** |
| TC-327-04 | Gửi yêu cầu gọi lại SĐT sai định dạng (12345) | Backend trả HTTP 400 từ chối lưu | **PASS** |
| TC-327-05 | Đánh giá 1 sao + gửi yêu cầu gọi lại SĐT 0909888777 | HTTP 200 targetScreen=M1-05; xác minh dòng thật trong Supabase feedbacks (id=7a13d41d-e29e-46e1-ad3d-15d746bccc8c) | **PASS** |
