# Test Cases — SCRUM-317: [E2.3] Kiểm thử mã nguồn danh sách khiếu nại nội bộ

- **Story:** SCRUM-128 [E2.3] Danh sách khiếu nại nội bộ (1–3 sao) & trạng thái xử lý — D4-04
- **Task code:** SCRUM-261 (Long Quốc Cường)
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
| TC-01 | Mã nguồn | Unit test chạy qua | `./mvnw test` | Failures 0 | ComplaintServiceTest 8/8, toàn bộ 912/912 | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-02 | Mã nguồn | Chỉ lấy phản hồi 1–3 sao của chi nhánh | Đọc ComplaintRepository.findByBranch | Lọc star_rating ≤ 3 và branch_id | `where r.star_rating <= 3` theo chi nhánh | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-03 | Mã nguồn | Kiểm quyền chi nhánh trước khi đọc | Đọc ComplaintService.requireBranch | Chi nhánh không có quyền → 404 | findBranch theo RLS, không có → BRANCH_NOT_FOUND | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-04 | Mã nguồn | Chỉ OWNER/BRANCH_MANAGER được ghi ticket | Xem pg_policies incident_tickets, ticket_logs | INSERT/UPDATE giới hạn vai trò | Policy *_managers dùng has_branch_access(OWNER, BRANCH_MANAGER) | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-05 | Mã nguồn | Trạng thái chuẩn hoá | Đọc STATUSES, normalize | Chỉ 4 trạng thái, giá trị lạ bị từ chối | NEW/IN_PROGRESS/RESOLVED/CLOSED_WITH_NOTE; rejectsUnknownStatus đạt | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-06 | Mã nguồn | Hạn SLA theo trạng thái | Đọc slaHoursFor, test marksOverdue… | NEW 24h, IN_PROGRESS 72h, đóng không tính | Đúng như mong đợi | **PASS** | evidence/unit-tests-va-rls.txt | — |
| TC-07 | Mã nguồn | Danh sách giao diện hiển thị số sao và quá hạn | Đọc complaints_page.dart, so với API | Có số sao và nhãn quá hạn | API có starRating/overdue nhưng danh sách không thể hiện | **FAIL** | evidence/unit-tests-va-rls.txt | SCRUM-608 |
