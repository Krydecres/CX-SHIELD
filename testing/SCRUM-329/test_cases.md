# Test Cases — SCRUM-329: [E18.1] Kiểm thử mã nguồn ngưỡng cảnh báo khủng hoảng

- **Story:** SCRUM-164 [E18.1] Thiết lập ngưỡng cảnh báo khủng hoảng — D4-06
- **Task code:** SCRUM-265 (Long Quốc Cường)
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
| TC-01 | Mã nguồn | Unit test chạy qua | `./mvnw test` | Failures 0 | AlertRuleServiceTest 2/2 (chỉ phủ mặc định và cập nhật; chưa có test tạo mới, không có quyền) | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-02 | Mã nguồn | Kiểm tra phạm vi giá trị | Đọc SaveCrisisRuleRequest | 1–100 phản hồi, 1–1440 phút, 0–100% | @Min/@Max/@DecimalMin/@DecimalMax đúng | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-03 | Mã nguồn | Chỉ OWNER/BRANCH_MANAGER được lưu | Xem pg_policies alert_rules | INSERT/UPDATE giới hạn vai trò | alert_rules_insert/update_managers | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-04 | Mã nguồn | Bộ cảnh báo dùng ngưỡng | Đọc AlertDispatcher | Dùng số phản hồi, khoảng thời gian, % hài lòng | AlertDispatcher đọc thresholdCount, timeWindowMinutes, satisfactionThreshold | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-05 | Mã nguồn | Giá trị mặc định | Đọc defaults() | 3 / 30 phút / 70% | Đúng như story | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-06 | Mã nguồn | Không tạo trùng quy tắc | Đọc save() | Cập nhật quy tắc LOW_RATING hiện có | findLowRatingRule rồi update, không có thì insert | **PASS** | evidence/unit-tests-va-rls.txt | — |
