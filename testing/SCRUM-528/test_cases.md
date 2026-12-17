# Test Cases — SCRUM-528 ([E35.2] qa-wb — Retest Passed)

- **Story cha**: SCRUM-476 (E35.2) | **Task code**: SCRUM-492
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày retest**: 2026-12-16 | **Nhánh nền**: `dev` (commit `e4e0112`)

## Danh sách Test Cases (5/5 PASS)

| Mã TC | Kịch bản kiểm thử | Kết quả thực tế sau fix (`e4e0112`) | Kết quả |
|---|---|---|---|
| TC-528-01 | Tạo thông báo URGENT có deepLink `/complaints/{id}`, kiểm tra unreadCount và markRead | Đếm chưa đọc 1 -> 0 sau khi đọc | **PASS** |
| TC-528-02 | User B không thể markRead hoặc delete thông báo riêng của User A | Trả HTTP 403 FORBIDDEN | **PASS** |
| TC-528-03 | `markAllRead()` và `delete()` trên hộp thư cá nhân | Cập nhật toàn bộ đã đọc và xóa đúng bản ghi | **PASS** |
| TC-528-04 | [Retest SCRUM-616] Chặn tiêu đề rỗng (400), tạo chéo cơ sở (403) và gửi target `userId` không thuộc cơ sở (422 `RECIPIENT_NOT_IN_BUSINESS`) | Xác minh đầy đủ cả unit test lẫn live API trên `localhost:8080` | **PASS** |
| TC-528-05 | [Retest SCRUM-616] Chặn cross-tenant `markRead()` trên thông báo broadcast (`userId=null`) | User B (cơ sở B) bị chặn **403 FORBIDDEN**; User A (thành viên ACTIVE cơ sở A) đánh dấu đọc thành công | **PASS** |
