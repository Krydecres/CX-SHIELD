# Test Cases — SCRUM-341 ([E19.1] qa-wb — Retest Passed)

- **Story cha**: SCRUM-166 (E19.1) | **Task code**: SCRUM-269
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày retest**: 2026-12-16 | **Nhánh nền**: `dev` (commit `e4e0112`)

## Danh sách Test Cases (8/8 PASS)

| Mã TC | Kịch bản kiểm thử | Kết quả thực tế sau fix (`e4e0112`) | Kết quả |
|---|---|---|---|
| TC-341-01 | OWNER cập nhật cấu hình rate-limit (30/15 req/phút) | Lưu cấu hình và trả đúng giá trị mới | **PASS** |
| TC-341-02 | STAFF & MANAGER bị chặn xem/cấu hình chống gian lận | Trả HTTP 403 FORBIDDEN, không ghi DB | **PASS** |
| TC-341-03 | OWNER cơ sở A bị chặn xem danh sách IP của cơ sở B | Trả HTTP 403 FORBIDDEN | **PASS** |
| TC-341-04 | Chặn IP rỗng hoặc sai định dạng `"not-an-ip-abc"` (Retest SCRUM-615) | Trả HTTP 400 `INVALID_IP_ADDRESS`, không ghi DB; mở chặn ID không tồn tại -> 404 | **PASS** |
| TC-341-05 | Filter chặn IP trên `GET /api/v1/surveys/qr/MC-BAN846` (Retest SCRUM-614) | Trả HTTP 403 `IP_BLOCKED` và dừng filter chain | **PASS** |
| TC-341-06 | IP hết hạn `blockedUntil` không còn bị chặn | `isBlocked()` trả `false` | **PASS** |
| TC-341-07 | `shouldNotFilter()` bao phủ `/surveys/**`, exact `POST /feedbacks`, `/public/**` và giữ mở `OPTIONS` (Retest SCRUM-614) | Khớp 100% thiết kế bảo vệ công khai | **PASS** |
| TC-341-08 | Cô lập tenant trong `isBlocked()` & `deleteBlock()` (Retest SCRUM-615) | Chặn IP cơ sở A chỉ chặn ở A, không chặn cơ sở B; SQL xóa lọc chặt `business_id = ?` | **PASS** |
