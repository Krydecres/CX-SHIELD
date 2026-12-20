# Test Cases Hộp Trắng (`qa-wb`) — SCRUM-419 [E25.3] Thống kê hiệu quả giới thiệu & bảng xếp hạng đại sứ (D5-07)

- **Subtask QA:** `SCRUM-419` (Story `SCRUM-182`, Task code `SCRUM-295`, Dev: Dong Gun Lê Ngô, PR #101 (bổ sung #119))
- **Màn hình / Phạm vi:** D5-07 (`/dashboard/referrals/analytics`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 20/12/2026 (retest trên nhánh `dev` commit `ccbd1e6` — đã xác minh fix SCRUM-635)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§5.2) & `docs/thong-nhat-thuat-ngu.md`

## Danh sách Test Cases (6 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E25.3 | Chạy `ReferralAnalyticsServiceTest` và `d5_07_referral_analytics_test.dart` | 100% unit test PASS | BE 4/4 PASS, FE 4/4 PASS | **PASS** | `TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra phân quyền & cô lập chi nhánh cho Quản lý chi nhánh khi bỏ trống `branchId` | Đăng nhập `BRANCH_MANAGER` (chỉ quản lý CN01), gọi `GET /api/v1/businesses/{id}/referrals/analytics?days=30` không truyền `branchId` | Chỉ trả về số liệu thuộc CN01 (tự động ép scope chi nhánh được gán) | Đã sửa ở PR #133 (`SCRUM-635`): API tự lọc theo `accountRepository.findBranches(token, businessId)`, chỉ trả đúng 1 mã `QA1912CN1` của CN01, không lộ dữ liệu/SĐT CN02 | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra lọc `branchId` hợp lệ và chặn `branchId` không thuộc quyền BM / Outsider | Gọi API với `OWNER`, `BM` truyền `branchId=CN02`, và `OUTSIDER` | OWNER 200; BM truyền CN02 trả 404 `BRANCH_NOT_FOUND`; Outsider trả 403 `BUSINESS_FORBIDDEN` | Đúng kỳ vọng khi có truyền `branchId` và với Outsider | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra giá trị biên tham số `days` (1, 30, 365, 0, 366) và công thức tỷ lệ chuyển đổi | Gọi API với `days=1`, `days=30`, `days=365`, `days=0`, `days=366` | 1/30/365 trả 200 và `conversionRate = converted/total*100`; 0 và 366 trả 422 `INVALID_PERIOD` | Đúng biên và công thức toán học | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) và không có cảnh báo | Chạy `flutter analyze --no-pub` cho màn `d5_07_referral_analytics_screen.dart` | 0 lỗi/cảnh báo phân tích tĩnh | 0 issues | **PASS** | `TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #101/#119 | Đối chiếu `SCRUM-419_E25_3.postman_collection.json` và review `ReferralAnalyticsService` | Collection đầy đủ; phát hiện lỗi vượt quyền `db.service()` đã báo cáo | Collection hoàn chỉnh; đã mở Bug High SCRUM-635 cho Dong Gun | **PASS** | `../postman/SCRUM-419_E25_3.postman_collection.json` |
