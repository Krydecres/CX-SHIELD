# Test Cases — SCRUM-543 ([E36.4] qa-wb)

- **Story cha**: SCRUM-481 (E36.4)
- **Task code**: SCRUM-497
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-543-01 | Tài khoản không phải PLATFORM_ADMIN bị chặn toàn bộ list/stats/reply/changeStatus | Trả 403 PLATFORM_ADMIN_REQUIRED; hasAccess() trả false | **PASS** |
| TC-543-02 | PLATFORM_ADMIN lọc ticket theo status=OPEN & severity=URGENT | Trả chính xác ticket khớp bộ lọc | **PASS** |
| TC-543-03 | Luồng xử lý đầy đủ: reply() -> IN_PROGRESS + firstResponseAt -> RESOLVED -> CLOSED (chặn reply thêm) | Chuyển trạng thái và ghi mốc SLA chính xác; trả TICKET_CLOSED khi phản hồi ticket đã đóng | **PASS** |
| TC-543-04 | Từ chối nội dung phản hồi rỗng (400), trạng thái sai (400), ticket không tồn tại (404) | Xử lý lỗi chuẩn xác | **PASS** |
| TC-543-05 | Thống kê SLA stats() đếm tổng, đang mở và tỷ lệ phản hồi | total=2, open=1, responseRate=50.0% | **PASS** |
