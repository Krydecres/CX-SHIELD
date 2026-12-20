# Test Cases Kiểm Thử Tự Động (`qa-auto`) — SCRUM-421 [E25.3] Thống kê hiệu quả giới thiệu & bảng xếp hạng đại sứ (D5-07)

- **Subtask QA:** `SCRUM-421` (Story `SCRUM-182`, Task code `SCRUM-295`, Dev: Dong Gun Lê Ngô)
- **Tệp script tự động:** `e2e/scrum_295_e25_3_referral_analytics.spec.js` và `frontend/test/d5_07_referral_analytics_automation_test.dart`
- **Tích hợp CI:** `.github/workflows/smoke-test.yml` (chạy tự động Nhóm A trên `SPRING_PROFILES_ACTIVE=smoke`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 20/12/2026 (bổ sung TC-10 hồi quy SCRUM-635 @ `dev@ccbd1e6`)

## Danh sách Test Cases Tự Động (15 TCs)

| ID | Tên Test Case | Trạng thái | Bằng chứng log |
|---|---|---|---|
| TC-01 | Playwright [Nhóm A]: Gọi API thống kê giới thiệu khi chưa đăng nhập trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: JWT giả mạo trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: Header Authorization Bearer rỗng trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: Phương thức POST không được hỗ trợ khi chưa đăng nhập trả 401 | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: Tham số days=0 khi chưa đăng nhập vẫn bị chặn 401 trước controller | **PASS** | `AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: Chủ cơ sở lấy thống kê mặc định 30 ngày khớp công thức tỷ lệ chuyển đổi và thứ hạng đại sứ | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-07 | Playwright [Nhóm B]: Khoảng ngày biên days=1 và days=365 hợp lệ (200); days=0 và days=366 trả 422 INVALID_PERIOD | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-08 | Playwright [Nhóm B]: Người ngoài cơ sở bị chặn 403 BUSINESS_FORBIDDEN | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-09 | Playwright [Nhóm B]: Lọc theo branchId hợp lệ trả 200 và branchId không thuộc quyền BM trả 404 BRANCH_NOT_FOUND | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-10 | Playwright [Nhóm B — SCRUM-635]: Quản lý chi nhánh không truyền branchId chỉ nhận số liệu chi nhánh mình được gán | **PASS** | `AUTO_playwright_supabase_run_1..3.txt` |
| TC-FE-01 | Flutter Widget: Tải D5-07 mặc định 30 ngày hiển thị đủ 4 KPI và bảng xếp hạng đại sứ | **PASS** | `AUTO_flutter_run_1..3.txt` |
| TC-FE-02 | Flutter Widget: Chuyển các kỳ 7 / 90 / 365 ngày gửi đúng query days | **PASS** | `AUTO_flutter_run_1..3.txt` |
| TC-FE-03 | Flutter Widget: Trạng thái rỗng (0 lượt giới thiệu) hiển thị 0.0% và thông báo trống | **PASS** | `AUTO_flutter_run_1..3.txt` |
| TC-FE-04 | Flutter Widget: Luồng sai — lỗi API 403 hiển thị thông báo lỗi quyền rõ ràng | **PASS** | `AUTO_flutter_run_1..3.txt` |
| TC-FE-05 | Flutter Widget: Luồng sai — chưa xác định cơ sở kinh doanh không gọi API và báo lỗi | **PASS** | `AUTO_flutter_run_1..3.txt` |
