# Test Cases — SCRUM-530 ([E35.2] qa-auto)

- **Story cha**: SCRUM-476 (E35.2)
- **Task code**: SCRUM-492
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-530-01 | PushDeepLink.resolve chấp nhận route nội bộ và chặn https://, //host, javascript: | Sanitize deep link an toàn, fallback đúng theo sourceType/sourceId | **PASS** |
| TC-530-02 | Hiển thị badge KHẨN và banner cảnh báo khi pushEnabled=false | Hiển thị đầy đủ trên NotificationInboxPage | **PASS** |
| TC-530-03 | Bấm nút "Đọc tất cả" cập nhật trạng thái toàn bộ thông báo | Gọi markAllRead() 1 lần và đánh dấu read=true | **PASS** |
