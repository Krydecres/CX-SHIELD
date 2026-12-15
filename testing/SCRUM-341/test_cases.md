# Test Cases — SCRUM-341 ([E19.1] qa-wb)

- **Story cha**: SCRUM-166 (E19.1)
- **Task code**: SCRUM-269
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-341-01 | OWNER cập nhật cấu hình rate-limit (30/15 req/phút) | Lưu cấu hình và trả đúng giá trị mới | **PASS** |
| TC-341-02 | STAFF và MANAGER bị chặn xem/cấu hình rate-limit & chặn IP | Trả HTTP 403 FORBIDDEN, không ghi DB | **PASS** |
| TC-341-03 | OWNER cơ sở A bị chặn xem danh sách IP của cơ sở B | Trả HTTP 403 FORBIDDEN | **PASS** |
| TC-341-04 | Chặn IP rỗng -> 400 INVALID_IP; mở chặn ID không tồn tại -> 404 | Xử lý lỗi đúng mã HTTP & error code | **PASS** |
| TC-341-05 | RateLimitIpBlockFilter chặn IP trong danh sách đen trên /api/v1/feedbacks/urgent-callback | Trả 403 IP_BLOCKED và dừng filter chain | **PASS** |
| TC-341-06 | IP hết hạn blockedUntil không còn bị chặn | isBlocked() trả false | **PASS** |
| TC-341-07 | [BUG SCRUM-614 High] Kiểm tra filter áp dụng cho /api/v1/surveys/** và exact POST /api/v1/feedbacks | FAIL (đã log SCRUM-614): shouldNotFilter() bỏ sót /surveys/** và exact /feedbacks | **FAIL** |
| TC-341-08 | [BUG SCRUM-615 Medium] Validate định dạng IPv4/IPv6 & cô lập tenant khi kiểm tra/xóa blocked_ips | FAIL (đã log SCRUM-615): chấp nhận chuỗi rác "not-an-ip-abc" (201) và isBlocked() bỏ qua businessId | **FAIL** |
