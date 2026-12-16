# Test Cases — SCRUM-356: [E24.1] Kiểm thử mã nguồn nhật ký thao tác hệ thống

- **Story:** SCRUM-178 [E24.1] Nhật ký Thao tác & Kiểm toán Hệ thống — màn D5-14
- **Task code:** SCRUM-274 (Dang Ngoc Chau)
- **Loại kiểm thử:** Kiểm thử mã nguồn (qa-wb, hộp trắng)
- **Phiên bản kiểm thử:** `dev` @ `e4e0112`
- **Người thực hiện:** Phạm Hữu Đức (nhận lại task từ Huynh Gia Phong ngày 15/12/2026)
- **Ngày thực hiện:** 16/12/2026

## 1. Điều kiện chuẩn bị

1. Backend `dev` cổng 8080 nối Supabase nhóm; web Flutter cổng 3000.
2. Cơ sở thử "QA Kiem Thu 1612" tạo qua màn thiết lập ban đầu bằng tài khoản thử Chủ cơ sở; thêm CN02, Quản lý chi nhánh (CN01) và Thu ngân (CN02) là tài khoản thử. Không đăng nhập Google hộ người dùng, không dùng dữ liệu thật.
3. Gọi API bằng `curl`, lưu request / response vào `evidence/*.txt` (thay Postman collection).

## 2. Danh sách test case

| ID | Tên test case | Các bước / cách kiểm tra | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| WB-01 | Unit test E24.1 | `./mvnw test`, `flutter test` | Đạt hết | AuditLogControllerSecurityTest 2, AuditLogServiceTest 6, Flutter audit_logs_page_test 4 — đạt | **PASS** | evidence/WB_unit_tests.txt | — |
| WB-02 | Ghi log bằng service role, che khoá nhạy cảm | Đọc `AuditLogService.write`, `sanitizeMap` | Không ghi được từ client; token / password bị che | Ghi qua `db.service()`, không có policy INSERT cho authenticated; khoá password/token/secret… bị che | **PASS** | — | — |
| WB-03 | RLS đọc nhật ký theo vai trò | Đối chiếu `database/n5_e24_1_audit_logs.sql` với pg_policies trên Supabase; gọi API theo vai trò | Có policy `audit_logs_select_authorized`; OWNER thấy hết, Quản lý chỉ chi nhánh mình | Lần 1: chưa có policy (migration chưa chạy) → API rỗng (SCRUM-617). Kiểm lại sau khi áp dụng migration (được nhóm đồng ý): OWNER 11 dòng, Quản lý CN01 chỉ 1 dòng CN01, Thu ngân 403 | **PASS** | ../SCRUM-357/evidence/TC-retest_api_sau-migration.txt | SCRUM-617 (Done) |
| WB-04 | Phạm vi thao tác được ghi so với story | `grep auditLogService.record` | Có log xoá/sửa chi nhánh, sửa phản hồi, duyệt voucher | Chỉ có chi nhánh, nhân sự và thao tác PLATFORM_ADMIN | **FAIL** | — | SCRUM-618 |
| WB-05 | Xuất Excel | Đọc `AuditLogController.export`; gọi API | 200 file .xlsx | 400 INVALID_PAGE_SIZE (size 5000 > 100); unit test dùng filter null nên không phát hiện | **FAIL** | ../SCRUM-358/evidence/AUTO_playwright_co-token-lan1.txt | SCRUM-627 |
| WB-06 | Phân quyền xem nhật ký | Gọi API không token, bằng Thu ngân | 401 / 403 | 401; 403 "Chỉ Chủ cơ sở hoặc Quản lý chi nhánh…" | **PASS** | ../SCRUM-354/evidence/TC-06_api_phan-quyen.txt | — |
| WB-07 | Khoảng thời gian ngược | from > to | 400 INVALID_DATE_RANGE | Đúng | **PASS** | ../SCRUM-358/evidence/AUTO_playwright_co-token-lan1.txt | — |
