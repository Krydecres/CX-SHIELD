# Test Cases — SCRUM-540: [E36.3] Kiểm thử mã nguồn truy cập hỗ trợ và cờ tính năng

- **Story:** SCRUM-480 [E36.3] Truy cập Hỗ trợ có Kiểm soát & Cờ Tính năng theo Gói — màn D6-12
- **Task code:** SCRUM-496 (Hiếu Vũ Đức), đã merge vào `dev`. Trên Jira task code vẫn ở trạng thái Idea, chưa có comment kết quả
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
| TC-01 | Mã nguồn | Unit test chạy qua | `dev` @ `bbd8164` | 1. `./mvnw test`<br>2. `flutter test` | Failures: 0 | FeatureFlagServiceTest 13/13, SupportAccessServiceTest 12/12; Flutter e36_3 đạt; toàn bộ 743/743, 399/399 | **PASS** | evidence/mvn-test-all.txt, evidence/flutter-test-all.txt | — |
| TC-02 | Mã nguồn | Mọi nhánh có unit test | FeatureFlagService, SupportAccessService, 3 controller, PlatformAdminRepository | 1. Đối chiếu | Đủ | Thiếu test controller, `migrationRequired`, `update` NOTHING_TO_UPDATE, `PlatformAdminRepository` | **FAIL** | evidence/mvn-test-all.txt, evidence/flutter-test-all.txt | SCRUM-588 |
| TC-03 | Mã nguồn | Chưa đăng nhập bị chặn | Backend dev | 1. GET/POST platform/feature-flags, GET/POST platform/support-access, GET feature-flags không header | 401 | Cả 5 trả 401 | **PASS** | evidence/api-01_no-token-and-bad-input.txt | — |
| TC-04 | Mã nguồn | Không phải PLATFORM_ADMIN bị chặn | OWNER thường | 1. Mở /#/platform/flags | 403 | "Chỉ nhân sự vận hành nền tảng mới được quản lý cờ tính năng." | **PASS** | ../SCRUM-541/evidence/TC-14_PASS.jpg | — |
| TC-05 | Mã nguồn | Kiểm tra đầu vào | Unit test + giao diện | 1. Khoá cờ sai regex / trùng<br>2. Lý do < 5 hoặc > 500<br>3. Thời hạn ngoài 5–480 phút<br>4. Ghi đè không / hai đích | 400 / 409 / 422 | INVALID_FLAG_KEY, FLAG_KEY_EXISTS, REASON_REQUIRED, REASON_TOO_LONG, INVALID_DURATION, OVERRIDE_TARGET_REQUIRED đều có test và hiển thị tiếng Việt | **PASS** | ../SCRUM-541/evidence/TC-02_PASS.jpg, TC-03_PASS.jpg, TC-11_PASS.jpg | — |
| TC-06 | Mã nguồn | Thứ tự ưu tiên ghi đè cơ sở > gói > mặc định | Unit test + API | 1. Đọc `resolve()`<br>2. Kiểm chứng bằng `/feature-flags` | Đúng thứ tự | Đúng (businessOverrideWinsOverPlanAndDefault, planOverrideApplies…; TC-05, TC-09 SCRUM-541) | **PASS** | ../SCRUM-541/evidence/TC-08_TC-09_network.txt | — |
| TC-07 | Mã nguồn | Nguồn xác định quyền PLATFORM_ADMIN an toàn | PlatformAdminRepository | 1. Đọc `isPlatformAdmin` | Không tin dữ liệu người dùng tự sửa | Tin `user_metadata.role` | **FAIL** | — | SCRUM-579 |
| TC-08 | Mã nguồn | Phiên hỗ trợ cấp quyền vào cơ sở | Tìm nơi dùng support_access_grants | 1. grep findActive / support-access | Có cơ chế cấp quyền có thời hạn | Không có — chỉ ghi nhật ký | **FAIL** | ../SCRUM-541/evidence/TC-13_FAIL_b_code.txt | SCRUM-583 |
| TC-09 | Mã nguồn | Cờ tính năng được thực thi ở backend / route | Tìm nơi đọc cờ | 1. grep features / FeatureFlagService | Backend hoặc router chặn khi cờ tắt | Chỉ MobileNavBar và màn Today di động đọc cờ | **FAIL** | ../SCRUM-541/evidence/TC-07_FAIL_c_network.txt | SCRUM-584 |
| TC-10 | Mã nguồn | Mọi thay đổi cờ có audit_logs | Supabase | 1. Ghi đè theo cơ sở, theo gói<br>2. Xem audit_logs | Đủ dòng | Ghi đè theo gói, tạo cờ, sửa mặc định không có dòng nào | **FAIL** | ../SCRUM-541/evidence/TC-12_supabase_audit.txt | SCRUM-588 |
| TC-11 | Mã nguồn | Frontend chỉ coi là PLATFORM_ADMIN khi API trả 200 | session_controller.dart | 1. Đọc nhánh bắt lỗi | Chỉ 200 mới bật | `platformAdmin = e.statusCode != 403` → 404/500/503 cũng bật menu quản trị | **FAIL** | — | SCRUM-588 |
| TC-12 | Mã nguồn | Thoát phiên hỗ trợ trả lại chi nhánh của cơ sở mình (thêm 11/12 cho SCRUM-597) | session_controller.dart, admin_shell.dart @ `8b3426c` | 1. Đọc `enterSupportBusiness` / `exitSupportBusiness`<br>2. Chạy `flutter test test/session_controller_test.dart` | Thoát xong `branches` / `selectedBranch` là của cơ sở mình; banner chờ thoát xong mới điều hướng | Ghi nhớ chi nhánh ở lần vào đầu tiên, trả lại khi thoát rồi tải lại hồ sơ; 5 unit test đạt | **PASS** | evidence/retest-11-12/unit-tests.txt | SCRUM-597 |
