# Test Cases — SCRUM-503: [E32.2] Kiểm thử tự động đăng nhập Google giới hạn domain

- **Story:** SCRUM-467 [E32.2] Đăng nhập Doanh nghiệp bằng Google OAuth giới hạn Domain — màn D6-02
- **Task code:** SCRUM-483 (Hiếu Vũ Đức), đã merge vào `dev`. Trên Jira task code vẫn ở trạng thái Idea, chưa có comment kết quả
- **Loại kiểm thử:** Kiểm thử tự động (qa-auto)
- **Phiên bản kiểm thử:** `dev` @ `bbd8164`
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 10/12/2026

## 1. Điều kiện chuẩn bị

1. `npm ci` ở thư mục gốc (Playwright 1.64.1).
2. Nhóm A (không cần tài khoản): backend `dev` chạy profile smoke giống CI: `./mvnw spring-boot:run -Dspring-boot.run.profiles=smoke`.
3. Nhóm B: backend nối Supabase nhóm và biến môi trường token (xem đầu file script). Không ghi cứng token / mật khẩu trong script.
4. Chạy: `npx playwright test e2e/scrum_483_e32_2_sso_domain.spec.js`

## 2. Danh sách test case

| ID | Nhóm | Tên test case | Script | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Tự động | gmail.com không có chính sách | `e2e/scrum_483_e32_2_sso_domain.spec.js` › `TC-01 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-02 | Tự động | Chuỗi không phải email trả hasPolicy=false | `e2e/scrum_483_e32_2_sso_domain.spec.js` › `TC-02 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-03 | Tự động | Thiếu tham số email trả 400 (đánh dấu `test.fail` đến khi sửa) | `e2e/scrum_483_e32_2_sso_domain.spec.js` › `TC-03 …` | **FAIL** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | SCRUM-559 |
| TC-04 | Tự động | Danh sách domain khi chưa đăng nhập → 401 | `e2e/scrum_483_e32_2_sso_domain.spec.js` › `TC-04 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-05 | Tự động | Bật bắt buộc khi chưa đăng nhập → 401 | `e2e/scrum_483_e32_2_sso_domain.spec.js` › `TC-05 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-06 | Tự động | Trạng thái SSO khi chưa đăng nhập → 401 | `e2e/scrum_483_e32_2_sso_domain.spec.js` › `TC-06 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-07 | Tự động | Domain sai định dạng → 400 (cần API_TOKEN, BUSINESS_ID) | `e2e/scrum_483_e32_2_sso_domain.spec.js` › `TC-07 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-08 | Tự động | Domain hợp lệ được chuẩn hoá, PENDING (cần token) | `e2e/scrum_483_e32_2_sso_domain.spec.js` › `TC-08 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-09 | Tự động | Trùng domain → 409 (cần token) | `e2e/scrum_483_e32_2_sso_domain.spec.js` › `TC-09 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-10 | Tự động | Xác minh khi chưa có TXT → 400 (cần token) | `e2e/scrum_483_e32_2_sso_domain.spec.js` › `TC-10 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-11 | Tự động | Bật bắt buộc khi chưa VERIFIED → 400 (cần token) | `e2e/scrum_483_e32_2_sso_domain.spec.js` › `TC-11 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-12 | Tự động | Xoá domain → 204 (cần token) | `e2e/scrum_483_e32_2_sso_domain.spec.js` › `TC-12 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |

Ghi chú: ca FAIL đã biết được đánh dấu `test.fail(...)` kèm mã bug để CI vẫn xanh; khi dev sửa xong, Playwright báo "expected to fail but passed" → bỏ dòng `test.fail`.
Nhóm B bị BLOCKED vì nhóm chưa có tài khoản thử với token dùng cho script; việc lấy token từ trình duyệt bị công cụ kiểm duyệt quyền chặn. Chạy lại khi có tài khoản thử (đặt biến môi trường như hướng dẫn).

