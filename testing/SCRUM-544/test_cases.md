# Test Cases — SCRUM-544 ([E36.4] qa-bb)

- **Story cha**: SCRUM-481 (E36.4)
- **Task code**: SCRUM-497
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-544-01 | Truy cập /api/v1/platform/support-tickets không có JWT | Backend từ chối HTTP 401 Unauthorized | **PASS** |
| TC-544-02 | OWNER gọi GET /api/v1/platform/support-tickets/access | Trả HTTP 200 {"platformAdmin": false} | **PASS** |
| TC-544-03 | OWNER gọi trực tiếp GET /api/v1/platform/support-tickets | Backend chặn HTTP 403 PLATFORM_ADMIN_REQUIRED | **PASS** |
| TC-544-04 | OWNER truy cập màn D6-13 (#/platform/support-tickets) trên trình duyệt | UI hiển thị cảnh báo đỏ "Tài khoản này không có quyền PLATFORM_ADMIN...", không lộ dữ liệu ticket của các cơ sở khác | **PASS** |
