# Test Cases — SCRUM-527 ([E35.1] qa-auto)

- **Story cha**: SCRUM-475 (E35.1)
- **Task code**: SCRUM-491
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-527-01 | mobileNavIndexFor ánh xạ đúng 3 tab chính (/today, /complaints, /reviews) | Trả index 0, 1, 2 và -1 cho route ngoài | **PASS** |
| TC-527-02 | MobileNavBar hiển thị đủ tab và callback đúng route khi chạm | Chạm Đánh giá -> callback /reviews | **PASS** |
| TC-527-03 | PushDeviceApi.register() và revoke() gửi đúng REST endpoint | POST /api/v1/push/devices & DELETE /api/v1/push/devices/{id} | **PASS** |
| TC-527-04 | ReviewInboxPage hiển thị an toàn ở viewport di động 430x900 | Render tiêu đề Đánh giá Google không lỗi overflow | **PASS** |
