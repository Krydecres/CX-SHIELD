# Test Cases — SCRUM-528 ([E35.2] qa-wb)

- **Story cha**: SCRUM-476 (E35.2)
- **Task code**: SCRUM-492
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-528-01 | Tạo thông báo URGENT có deepLink /complaints/{id}, kiểm tra unreadCount và markRead | Đếm chưa đọc chính xác 1 -> 0 sau khi đọc | **PASS** |
| TC-528-02 | User B không thể markRead hoặc delete thông báo riêng của User A | Trả 403 FORBIDDEN | **PASS** |
| TC-528-03 | markAllRead() và delete() trên hộp thư cá nhân | Cập nhật toàn bộ đã đọc và xóa đúng bản ghi | **PASS** |
| TC-528-04 | Chặn tiêu đề rỗng (400) và tạo thông báo sang cơ sở khác (403) | Kiểm tra validation & quyền quản lý cơ sở đúng | **PASS** |
| TC-528-05 | [BUG SCRUM-616 Medium] Cross-tenant IDOR trong markRead() khi thông báo broadcast (userId=null) | FAIL (đã log SCRUM-616): User B ở cơ sở B vẫn markRead được thông báo broadcast của cơ sở A | **FAIL** |
