# Test Cases — SCRUM-545 ([E36.4] qa-auto)

- **Story cha**: SCRUM-481 (E36.4)
- **Task code**: SCRUM-497
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-545-01 | access() trả false cho OWNER và true cho PLATFORM_ADMIN | Gọi đúng /api/v1/platform/support-tickets/access | **PASS** |
| TC-545-02 | list(status, severity) và stats() parse đầy đủ dữ liệu ticket & SLA | Parse chính xác businessName, title, total, open, overdue, responseRate | **PASS** |
| TC-545-03 | reply() và setStatus() gửi đúng endpoint POST /reply và POST /status | Cập nhật trạng thái IN_PROGRESS và CLOSED | **PASS** |
| TC-545-04 | Ném ApiException(403) khi non-admin gọi list() | Xử lý mã lỗi 403 chính xác | **PASS** |
