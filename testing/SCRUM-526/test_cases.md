# Test Cases — SCRUM-526 ([E35.1] qa-bb)

- **Story cha**: SCRUM-475 (E35.1)
- **Task code**: SCRUM-491
- **Người thực hiện**: Dong Gun Lê Ngô (QA Tester)
- **Ngày thực hiện**: 2026-12-15
- **Nhánh nền**: `dev` (commit `747746c`)

## Danh sách Test Cases

| Mã TC | Kịch bản kiểm thử | Kết quả mong đợi / thực tế | Kết quả |
|---|---|---|---|
| TC-526-01 | Mở màn Hôm nay (#/today) trên khung di động 430x900 | Hiển thị lời chào, thẻ KPI, mục Cần xử lý và thanh điều hướng đáy 4 tab (Hôm nay / Khiếu nại / Đánh giá / Thêm) | **PASS** |
| TC-526-02 | Chuyển sang tab Đánh giá Google (#/reviews) | Hiển thị bộ lọc Tất cả / Chờ trả lời / Đã trả lời, nút Đồng bộ và Quản lý mẫu trả lời | **PASS** |
| TC-526-03 | Đăng ký & truy vấn thiết bị di động POST/GET /api/v1/push/devices | HTTP 200 OK; lưu dòng thật trong bảng Supabase push_devices | **PASS** |
| TC-526-04 | Đăng ký thiết bị với platform không hợp lệ (WINDOWS_PHONE) | Backend từ chối HTTP 400 Bad Request | **PASS** |
| TC-526-05 | Thu hồi thiết bị DELETE /api/v1/push/devices/qa-pixel8-live-20261215 | HTTP 200 OK; cột revoked_at được cập nhật trong Supabase push_devices | **PASS** |
