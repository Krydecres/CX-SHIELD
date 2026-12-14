# Test Cases — SCRUM-534: [E36.1] Kiểm thử mã nguồn quản trị cơ sở thuê bao

- **Story:** SCRUM-478 [E36.1] Quản trị Cơ sở Thuê bao, Hạn mức & Trạng thái Dùng thử — màn D6-10
- **Task code:** SCRUM-494 (Hiếu Vũ Đức), đã merge vào `dev`. Trên Jira task code vẫn ở trạng thái Idea, chưa có comment kết quả
- **Loại kiểm thử:** Kiểm thử mã nguồn (qa-wb, hộp trắng)
- **Phiên bản kiểm thử:** `dev` @ `bbd8164`
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 10/12/2026

## 1. Điều kiện chuẩn bị

1. Backend `dev` cổng 8080 với `backend/.env` nhóm; web Flutter cổng 3000 (`--dart-define-from-file=config/app.json`).
2. Tài khoản `pdu***@gmail.com` (Google, OWNER Krydecres Stores). Nhóm chưa có tài khoản PLATFORM_ADMIN thử nghiệm (duy nhất là tài khoản của Hiếu), nên quyền PLATFORM_ADMIN được cấp **chỉ trên backend máy kiểm thử** qua `CXSHIELD_PLATFORM_ADMIN_EMAILS=<email tài khoản kiểm thử>` (cấu hình `cxshield.platform.admin-emails` có sẵn trong code). Ca kiểm tra chặn người không có quyền chạy lại khi tắt cấu hình này.
3. Gọi API bằng `curl`, lưu nguyên request / response vào `evidence/*.txt` (thay Postman collection: lệnh chạy lại được y hệt).
4. Dữ liệu thử tạo trên Supabase nhóm (thuê bao thử, domain thử, ghi đè cờ, phiên hỗ trợ) đều đã xoá / trả lại sau kiểm thử; audit_logs được giữ làm bằng chứng.

## 2. Danh sách test case

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Mã nguồn | Unit test chạy qua | `dev` @ `bbd8164` | 1. `./mvnw test`<br>2. `flutter test` | Failures: 0 | TenantAdminServiceTest 14/14; Flutter e36_1_platform_tenants_test đạt; toàn bộ 743/743, 399/399 | **PASS** | evidence/mvn-test-all.txt, evidence/flutter-test-all.txt | — |
| TC-02 | Mã nguồn | Mọi nhánh có unit test | TenantAdminService, TenantAdminController, PlatformAdminRepository | 1. Đối chiếu | Đủ | Không có test cho `PlatformAdminRepository.isPlatformAdmin` và controller | **FAIL** | evidence/mvn-test-all.txt, evidence/flutter-test-all.txt | SCRUM-588 |
| TC-03 | Mã nguồn | Chưa đăng nhập bị chặn | Backend dev | 1. GET tenants, stats; POST extend, suspend không header | 401 | Cả 4 trả 401 | **PASS** | evidence/api-01_no-token-and-bad-input.txt | — |
| TC-04 | Mã nguồn | Không phải PLATFORM_ADMIN bị chặn | OWNER thường (tắt allowlist) | 1. Mở /#/platform/tenants | 403 PLATFORM_ADMIN_REQUIRED, thông báo tiếng Việt | `GET /platform/tenants` 403, `/stats` 403, banner "Chỉ nhân sự vận hành nền tảng mới được quản trị cơ sở thuê bao." | **PASS** | ../SCRUM-535/evidence/TC-11_PASS.jpg | — |
| TC-05 | Mã nguồn | Kiểm tra đầu vào và mã lỗi | Unit test + giao diện | 1. extend 0 / 3651 ngày<br>2. cơ sở không tồn tại<br>3. khoá 2 lần<br>4. gia hạn khi chưa có thuê bao | 400 / 404 / 409 / 404 | INVALID_DAYS 400; TENANT_NOT_FOUND 404; ALREADY_SUSPENDED 409; SUBSCRIPTION_NOT_FOUND 404 ("Cơ sở này chưa có thuê bao để gia hạn.") | **PASS** | ../SCRUM-535/evidence/TC-05_PASS.jpg | — |
| TC-06 | Mã nguồn | Mọi thao tác ghi đều có audit_logs | Supabase | 1. Gia hạn, khoá, mở lại<br>2. Xem audit_logs | Có before/after, lý do, actor_role | Đủ 3 dòng với before/after và lý do | **PASS** | ../SCRUM-535/evidence/TC-07_TC-09_supabase_audit.txt | — |
| TC-07 | Mã nguồn | Nguồn xác định quyền PLATFORM_ADMIN an toàn | PlatformAdminRepository | 1. Đọc `isPlatformAdmin` | Chỉ dùng nguồn người dùng không tự sửa được | Tin `user_metadata.role` (người dùng tự ghi được qua `auth.updateUser`) | **FAIL** | — | SCRUM-579 |
| TC-08 | Mã nguồn | Trạng thái SUSPENDED được thực thi | Tìm trong backend / frontend / database | 1. grep SUSPENDED | Có chặn truy cập | Chỉ TenantAdminService và SaasMetricsService đọc; không chặn ở đâu (xác nhận bằng TC-08 SCRUM-535) | **FAIL** | — | SCRUM-580 |
| TC-09 | Mã nguồn | Không lộ khoá bí mật | Diff + log | 1. Tìm service role key | Chỉ dùng phía server | Đúng; không in khoá ra log | **PASS** | — | — |
| TC-10 | Mã nguồn | Đặt tên, cấu trúc thư mục | Diff SCRUM-494 | 1. Đối chiếu quy ước | Đúng | `features/e36_1_platform_tenants`, package `platform`, test cùng package | **PASS** | — | — |
