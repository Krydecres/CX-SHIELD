# Test Cases — SCRUM-498: [E32.1] Kiểm thử mã nguồn bật 2FA, đổi mật khẩu và khôi phục tài khoản

- **Story:** SCRUM-466 [E32.1] Xác thực Hai lớp (2FA), Đổi mật khẩu & Khôi phục Tài khoản — màn D6-01
- **Task code:** SCRUM-482 (Hiếu Vũ Đức), đã merge vào `dev`. Trên Jira task code vẫn ở trạng thái Idea, chưa có comment kết quả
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
| TC-01 | Mã nguồn | Toàn bộ unit test backend và Flutter chạy qua | `dev` @ `bbd8164` | 1. `cd backend && ./mvnw test`<br>2. `cd frontend && flutter test` | `Tests run: N, Failures: 0, Errors: 0`; `All tests passed!` | Backend 743/743 (AccountSecurityServiceTest 8, AccountRecoveryServiceTest 5, PasswordPolicyServiceTest 3, ClientIpResolverTest 3, RevokedSessionInterceptorTest 3). Flutter 399/399 | **PASS** | evidence/mvn-test-all.txt, evidence/flutter-test-all.txt | — |
| TC-02 | Mã nguồn | Mọi nhánh if/else, ngoại lệ có unit test | Đọc AccountSecurityService, AccountRecoveryService, PasswordPolicyService, AccountSecurityController | 1. Đếm nhánh<br>2. Đối chiếu tên test | Mỗi nhánh có ít nhất 1 test | Thiếu: test controller (401/400 validation), `markChanged`, `requireStrongAuth` khi mã dự phòng quá 15 phút, `regenerateRecoveryCodes` khi chưa bật 2FA, `PasswordChangeService`; Flutter không có widget test cho D6-01 | **FAIL** | evidence/mvn-test-all.txt, evidence/flutter-test-all.txt | SCRUM-588 |
| TC-03 | Mã nguồn | Chưa đăng nhập bị chặn | Backend dev | 1. `GET/DELETE /api/v1/security/2fa`, `POST /security/2fa/enable`, `GET /security/password-policy`, `POST /security/password-changed` không header | 401 | Cả 5 trả 401 | **PASS** | evidence/api-01_no-token-and-bad-input.txt | — |
| TC-04 | Mã nguồn | Backend kiểm tra email khi yêu cầu khôi phục | Backend dev | 1. `POST /public/auth/recovery/request` body `{}`<br>2. body `{"email":"khong-phai-email"}` | 400 kèm thông báo tiếng Việt | 400 `VALIDATION_ERROR`: "Vui lòng nhập email." / "Email không hợp lệ." | **PASS** | evidence/api-01_no-token-and-bad-input.txt | — |
| TC-05 | Mã nguồn | Backend chặn mật khẩu mới yếu khi khôi phục | Backend dev | 1. `POST /public/auth/recovery/verify` newPassword `abc`<br>2. newPassword `abcdefgh` | 400 | 400 "Mật khẩu mới phải từ 8 đến 72 ký tự." / 400 `WEAK_PASSWORD` "Mật khẩu mới cần có cả chữ và số." | **PASS** | evidence/api-01_no-token-and-bad-input.txt | — |
| TC-06 | Mã nguồn | Mã OTP khôi phục sai bị từ chối | Backend dev | 1. `POST /public/auth/recovery/verify` code `123456`, mật khẩu hợp lệ | 400 `INVALID_RECOVERY_CODE`, không đổi mật khẩu | Đúng như mong đợi. Code có giới hạn 5 lần sai / mã, 3 yêu cầu / 10 phút | **PASS** | evidence/api-01_no-token-and-bad-input.txt | — |
| TC-07 | Mã nguồn | Không lộ khoá bí mật, mã dự phòng / OTP | Đọc diff + log backend | 1. Tìm SUPABASE_SERVICE_ROLE_KEY, mã OTP trong code / log<br>2. Xem cách lưu mã | Không có khoá trong code / log; mã lưu dạng băm | Mã dự phòng và OTP lưu SHA-256 có salt, so sánh `MessageDigest.isEqual`; `password_recovery_codes` không có policy RLS (chỉ service role); log không in mã | **PASS** | evidence/backend-dev.log | — |
| TC-08 | Mã nguồn | Tài khoản đã bật 2FA thì backend chỉ nhận phiên aal2 | Đọc SecurityConfig, interceptor, AccountSecurityService | 1. Tìm kiểm tra claim `aal` cho API nghiệp vụ | API nghiệp vụ từ chối JWT aal1 của tài khoản đã bật 2FA | Chỉ các API bật/tắt 2FA, mã dự phòng, thu hồi phiên đọc `aal`. Ai có mật khẩu (JWT aal1) gọi được toàn bộ API khác — 2FA chỉ chặn ở giao diện | **FAIL** | — | SCRUM-582 |
| TC-09 | Mã nguồn | RLS bảng two_factor_settings | database/n6_e32_account_security.sql | 1. Đọc policy `two_factor_settings_own` | Người dùng chỉ đọc; ghi qua backend | Policy `FOR ALL` cho chính chủ → PATCH được `last_verified_at` qua PostgREST, vượt `requireStrongAuth()` | **FAIL** | — | SCRUM-582 |
| TC-10 | Mã nguồn | API khôi phục không tiết lộ email đã đăng ký | Backend dev + Supabase nhóm | 1. Yêu cầu khôi phục với email không tồn tại<br>2. Với email có thật (chưa có SĐT) | Hai câu trả lời giống nhau | (1) "Nếu tài khoản tồn tại…" (2) "Tài khoản chưa có số điện thoại nhận SMS…" → dò được email | **FAIL** | evidence/api-02_recovery-email-enumeration.txt | SCRUM-585 |
| TC-11 | Mã nguồn | Mốc đổi mật khẩu chỉ cập nhật khi đổi thật | Đọc PasswordPolicyService.markChanged | 1. Đọc luồng `POST /security/password-changed` | Không gia hạn được khi chưa đổi mật khẩu | Endpoint ghi `password_changed_at = now()` vô điều kiện | **FAIL** | — | SCRUM-587 |
| TC-12 | Mã nguồn | Chính sách mật khẩu thống nhất | Đọc D6-01 và AccountRecoveryService | 1. So sánh điều kiện mật khẩu mới | Một chính sách | Đổi mật khẩu: ≥10 ký tự, chữ hoa + số; khôi phục SMS: 8–72 ký tự, chữ + số | **FAIL** | — | SCRUM-587 |
| TC-13 | Mã nguồn | Đặt tên, cấu trúc thư mục | Diff SCRUM-482 | 1. Đối chiếu quy ước đang dùng (`features/<mã màn>_…`, package theo miền, test cùng package) | Đúng quy ước | `features/d6_01_account_security`, `backend/.../security`, test trong `src/test/.../security` | **PASS** | — | — |
