# Test Cases Hộp Đen (`qa-bb`) — SCRUM-420 [E25.3] Thống kê hiệu quả giới thiệu & bảng xếp hạng đại sứ (D5-07)

- **Subtask QA:** `SCRUM-420` (Story `SCRUM-182`, Task code `SCRUM-295`, Dev: Dong Gun Lê Ngô, PR #101 (bổ sung #119))
- **Màn hình / Phạm vi:** D5-07 (`/dashboard/referrals/analytics`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 20/12/2026 (retest trên ứng dụng chạy thật `:8080` + `:3000` + Supabase thật @ `dev@ccbd1e6`)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§6 — tối thiểu 8 TC, gồm ≥ 3 luồng lỗi)

## Danh sách Test Cases (8 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chủ cơ sở mở D5-07 xem tổng quan 4 chỉ số KPI và bảng xếp hạng đại sứ | Đăng nhập `OWNER`, mở D5-07 trên `http://localhost:3000` | Hiển thị đủ 4 thẻ KPI (Lượt giới thiệu, Chuyển đổi, Tỷ lệ chuyển đổi, Đại sứ nổi bật) và bảng đại sứ | Hiển thị chính xác, khớp dữ liệu Supabase | **PASS** | `TC-01_PASS_d5_07_referral_analytics.png` |
| TC-02 | Chuyển đổi khoảng thời gian 7 / 30 / 90 / 365 ngày trên UI | Chọn lần lượt các kỳ 7, 30, 90, 365 ngày | Gọi lại API với `days` tương ứng và cập nhật số liệu | Cập nhật chính xác theo từng kỳ | **PASS** | `TC-01_PASS_d5_07_referral_analytics.png` |
| TC-03 | Chủ cơ sở lọc theo từng chi nhánh (CN01 / CN02) | Chọn lọc CN01 và CN02 | Số liệu KPI và danh sách đại sứ thay đổi đúng theo chi nhánh | Lọc đúng theo chi nhánh được chọn | **PASS** | `TC-01_PASS_supabase_db.txt` |
| TC-04 | Đối chiếu trực tiếp số liệu hiển thị với bảng `referrals` và `referral_clicks` trên Supabase | So sánh tổng lượt click, lượt giới thiệu và tỷ lệ chuyển đổi trên UI với truy vấn Supabase | Số liệu khớp 100% | Khớp số liệu Supabase tại thời điểm kiểm thử | **PASS** | `TC-01_PASS_supabase_db.txt` |
| TC-05 | [Luồng lỗi — Bảo mật] Quản lý chi nhánh xem thống kê khi bỏ trống `branchId` | Đăng nhập `BRANCH_MANAGER` (chỉ quản lý CN01) và mở D5-07 / gọi API không truyền `branchId` | Chỉ thấy dữ liệu CN01 (`QA1912CN1`), không thấy SĐT/đại sứ của CN02 | Đã sửa ở PR #133 (`SCRUM-635`): UI D5-07 và API chỉ hiển thị đúng 1 đại sứ `Nguyễn Đại Sứ CN01` (`QA1912CN1`), không lộ CN02 | **PASS** | `TC-05_PASS_retest_d5_07_bm_isolated.png, TC-01_PASS_supabase_db.txt` |
| TC-06 | [Luồng lỗi] Quản lý chi nhánh cố truyền `branchId` của chi nhánh khác (CN02) | Gửi request với `branchId=CN02` bằng token BM CN01 | Bị chặn HTTP 404 `BRANCH_NOT_FOUND` | Bị chặn đúng 404 | **PASS** | `TC-01_PASS_supabase_db.txt` |
| TC-07 | [Luồng lỗi] Tham số `days` ngoài biên (`days=0`, `days=366`) | Gọi API với `days=0` và `days=366` | Trả 422 `INVALID_PERIOD` | Trả 422 đúng mã lỗi | **PASS** | `TC-01_PASS_supabase_db.txt` |
| TC-08 | [Luồng lỗi] Người ngoài cơ sở (Outsider) hoặc chưa đăng nhập truy cập API | Gọi không token hoặc token Outsider | Chưa đăng nhập trả 401; Outsider trả 403 `BUSINESS_FORBIDDEN` | Đúng 401 và 403 | **PASS** | `TC-01_PASS_supabase_db.txt` |
