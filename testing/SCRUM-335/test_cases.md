# Test Cases — SCRUM-335: [E12.1] Kiểm thử mã nguồn hộp thư đánh giá Google

- **Story:** SCRUM-155 [E12.1] Hộp thư đánh giá Google Maps đồng bộ tập trung — D4-07
- **Task code:** SCRUM-267 (Long Quốc Cường)
- **Loại kiểm thử:** Kiểm thử mã nguồn (qa-wb, hộp trắng)
- **Phiên bản kiểm thử:** `dev` @ `fac0407`
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 13/12/2026

## 1. Điều kiện chuẩn bị

1. Lấy `dev` @ `fac0407`.
2. `./mvnw test` trong backend, `flutter test` trong frontend.
3. Đọc mã nguồn, đối chiếu chính sách RLS trên Supabase.

## 2. Test case

| ID | Nhóm | Tên test case | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Mã nguồn | Unit test chạy qua | `./mvnw test` | Failures 0 | ReviewInboxServiceTest 13/13 | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-02 | Mã nguồn | Kiểm quyền chi nhánh | Đọc requireBranch | Chi nhánh không có quyền → 404 | Đúng; thiếu branchId → 400 BRANCH_REQUIRED | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-03 | Mã nguồn | Truy cập bảng đánh giá | Đọc ReviewInboxRepository, RLS | Chỉ qua backend | Dùng service role; 3 bảng RLS bật, 0 policy (client không đọc trực tiếp được) | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-04 | Mã nguồn | Đồng bộ khi chưa cấu hình Google Business Profile | Đọc sync() | Báo chưa kết nối, không ghi dữ liệu | Ghi 5 đánh giá mẫu vào google_reviews; test syncImportsSampleReviews… khẳng định hành vi này | **FAIL** | evidence/unit-tests-va-rls.txt | SCRUM-605 |
| TC-05 | Mã nguồn | Giới hạn số dòng và lọc trạng thái | Đọc list() | limit 1..MAX, lọc PENDING/REPLIED | Đúng | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-06 | Mã nguồn | Đồng bộ không tạo trùng | Đọc insertReviewIfAbsent | Theo external_review_id | Đúng | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-07 | Mã nguồn | Cờ tính năng google_review_inbox | Đọc requireBranch, test disabledFlag… | Tắt cờ → 403 FEATURE_DISABLED | Đúng | **PASS** | evidence/unit-tests-va-rls.txt | — |
