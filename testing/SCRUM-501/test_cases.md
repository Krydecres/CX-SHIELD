# Test Cases — SCRUM-501: [E32.2] Kiểm thử mã nguồn đăng nhập Google giới hạn domain

- **Story:** SCRUM-467 [E32.2] Đăng nhập Doanh nghiệp bằng Google OAuth giới hạn Domain — màn D6-02
- **Task code:** SCRUM-483 (Hiếu Vũ Đức), đã merge vào `dev`. Trên Jira task code vẫn ở trạng thái Idea, chưa có comment kết quả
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
| TC-01 | Mã nguồn | Unit test chạy qua | `dev` @ `bbd8164` | 1. `./mvnw test`<br>2. `flutter test` | Failures: 0 | AccountSecurityServiceTest (ssoDomainFlow, ssoStatus, addSsoDomain_rejectsNonOwner) và SsoEnforcementInterceptorTest 2/2 đạt; toàn bộ 743/743, 399/399 | **PASS** | evidence/mvn-test-all.txt, evidence/flutter-test-all.txt | — |
| TC-02 | Mã nguồn | Mọi nhánh có unit test | AccountSecurityService (phần SSO), SsoEnforcementInterceptor, SsoWebConfig | 1. Đếm nhánh, đối chiếu test | Đủ | Thiếu: `updateSsoEnforce` NO_DOMAIN, `deleteSsoDomain`, `checkDomainPolicy` chuỗi sai, interceptor khi tra cứu lỗi (fail-open), `normalizeDomain` với https:// và @ | **FAIL** | evidence/mvn-test-all.txt, evidence/flutter-test-all.txt | SCRUM-588 |
| TC-03 | Mã nguồn | Chưa đăng nhập bị chặn | Backend dev | 1. GET/POST sso-domains, PUT sso-enforce, GET sso-status không header | 401 | Cả 4 trả 401 | **PASS** | evidence/api-01_no-token-and-bad-input.txt | — |
| TC-04 | Mã nguồn | Chỉ OWNER sửa chính sách, cơ sở khác 404 | Đọc requireBusinessOwner, RLS | 1. Đọc code + unit test<br>2. Đọc policy `sso_domain_policies_manage_owner` | Thành viên khác 403, cơ sở khác 404 | Đúng (unit test addSsoDomain_rejectsNonOwner; RLS chỉ OWNER ghi). Chưa thử bằng tài khoản nhân viên thật vì nhóm chưa có | **PASS** | — | — |
| TC-05 | Mã nguồn | Kiểm tra chính sách domain công khai | Backend dev | 1. `GET /public/auth/domain-policy?email=nv@gmail.com`<br>2. `?email=xx` | 200 hasPolicy=false | Đúng như mong đợi | **PASS** | evidence/api-01_no-token-and-bad-input.txt | — |
| TC-06 | Mã nguồn | Thiếu tham số email trả 400 | Backend dev | 1. `GET /public/auth/domain-policy` không tham số | 400 | 500 "Đã xảy ra lỗi máy chủ: Required request parameter…" | **FAIL** | evidence/api-01_no-token-and-bad-input.txt | SCRUM-559 |
| TC-07 | Mã nguồn | Bật bắt buộc Google không tự khoá người bật | Đọc updateSsoEnforce, SsoWebConfig | 1. Đọc kiểm tra trước khi bật<br>2. Đọc danh sách endpoint được miễn | Kiểm tra email người bật thuộc domain; luôn tắt được | Không kiểm tra; PUT sso-enforce không được miễn → tự khoá (xác nhận bằng TC-09 SCRUM-502) | **FAIL** | — | SCRUM-581 |
| TC-08 | Mã nguồn | Không lộ khoá bí mật | Diff + log | 1. Tìm khoá trong code / log | Không lộ | Token xác minh DNS sinh ngẫu nhiên 12 byte, không có khoá trong code / log | **PASS** | — | — |
