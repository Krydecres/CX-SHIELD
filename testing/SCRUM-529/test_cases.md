# Test Cases — SCRUM-529 ([E35.2] qa-bb)

- **Story cha**: SCRUM-476 (E35.2)
- **Task code**: SCRUM-492
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-529-01 | Tạo thông báo URGENT qua API và mở hộp thư X6-01 (#/notifications) | Hiển thị badge KHẨN, tiêu đề "QA E35.2 Urgent Alert", banner trạng thái FCM và liên kết "Mở hồ sơ" | **PASS** |
| TC-529-02 | Kiểm tra unread-count và đánh dấu đã đọc POST /api/v1/push/notifications/{id}/read | HTTP 200 OK; cột read_at cập nhật trên Supabase push_notifications | **PASS** |
| TC-529-03 | Mở deep link /#/complaints/a4756a94-f742-4ef8-8a7a-d8dcf1783187 | Điều hướng đúng vào hồ sơ Chi tiết khiếu nại D4-05 hiển thị đầy đủ nội dung & bản STT | **PASS** |
| TC-529-04 | Truy cập hộp thư thông báo khi chưa đăng nhập | Chuyển hướng về màn Đăng nhập / API trả 401 | **PASS** |
