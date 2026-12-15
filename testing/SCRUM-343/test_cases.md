# Test Cases — SCRUM-343 ([E19.1] qa-auto)

- **Story cha**: SCRUM-166 (E19.1)
- **Task code**: SCRUM-269
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-343-01 | Parse JSON RateLimitSettings và BlockedIp | Map đầy đủ thuộc tính JSON | **PASS** |
| TC-343-02 | OWNER tải và hiển thị cấu hình rate-limit (60/30) & IP bị chặn 198.51.100.88 | Hiển thị đúng trên màn hình | **PASS** |
| TC-343-03 | STAFF không được phép tải dữ liệu chống gian lận | Không gọi API hiển thị IP bị chặn | **PASS** |
| TC-343-04 | FraudProtectionApi gửi đúng 5 REST endpoint GET/PUT/POST/DELETE | Đường dẫn /api/v1/businesses/{id}/security/fraud/* chính xác | **PASS** |
