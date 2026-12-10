# Test Cases — SCRUM-500: [E32.1] Kiểm thử tự động bật 2FA, đổi mật khẩu và khôi phục tài khoản

- **Story:** SCRUM-466 [E32.1] Xác thực Hai lớp (2FA), Đổi mật khẩu & Khôi phục Tài khoản — màn D6-01
- **Task code:** SCRUM-482 (Hiếu Vũ Đức), đã merge vào `dev`. Trên Jira task code vẫn ở trạng thái Idea, chưa có comment kết quả
- **Loại kiểm thử:** Kiểm thử tự động (qa-auto)
- **Phiên bản kiểm thử:** `dev` @ `bbd8164`
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 10/12/2026

## 1. Điều kiện chuẩn bị

1. `npm ci` ở thư mục gốc (Playwright 1.64.1).
2. Nhóm A (không cần tài khoản): backend `dev` chạy profile smoke giống CI: `./mvnw spring-boot:run -Dspring-boot.run.profiles=smoke`.
3. Nhóm B: backend nối Supabase nhóm và biến môi trường token (xem đầu file script). Không ghi cứng token / mật khẩu trong script.
4. Chạy: `npx playwright test e2e/scrum_482_e32_1_2fa_recovery.spec.js`

## 2. Danh sách test case

| ID | Nhóm | Tên test case | Script | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Tự động | Xem trạng thái 2FA khi chưa đăng nhập → 401 | `e2e/scrum_482_e32_1_2fa_recovery.spec.js` › `TC-01 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-02 | Tự động | Bật 2FA với JWT sai → 401 | `e2e/scrum_482_e32_1_2fa_recovery.spec.js` › `TC-02 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-03 | Tự động | Khôi phục, email rỗng → 400 VALIDATION_ERROR | `e2e/scrum_482_e32_1_2fa_recovery.spec.js` › `TC-03 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-04 | Tự động | Khôi phục, email sai định dạng → 400 | `e2e/scrum_482_e32_1_2fa_recovery.spec.js` › `TC-04 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-05 | Tự động | Email không tồn tại nhận câu trả lời chung | `e2e/scrum_482_e32_1_2fa_recovery.spec.js` › `TC-05 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-06 | Tự động | Mật khẩu mới chỉ có chữ → 400 WEAK_PASSWORD | `e2e/scrum_482_e32_1_2fa_recovery.spec.js` › `TC-06 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-07 | Tự động | Mã OTP sai → 400 INVALID_RECOVERY_CODE | `e2e/scrum_482_e32_1_2fa_recovery.spec.js` › `TC-07 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-08 | Tự động | Tài khoản chưa bật 2FA: enabled=false (cần API_TOKEN) | `e2e/scrum_482_e32_1_2fa_recovery.spec.js` › `TC-08 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-09 | Tự động | Bật 2FA với phiên aal1 → 400 MFA_NOT_VERIFIED (cần API_TOKEN) | `e2e/scrum_482_e32_1_2fa_recovery.spec.js` › `TC-09 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-10 | Tự động | Chính sách mật khẩu 90 ngày (cần API_TOKEN) | `e2e/scrum_482_e32_1_2fa_recovery.spec.js` › `TC-10 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-11 | Tự động | Email có thật / không tồn tại cùng câu trả lời (cần KNOWN_EMAIL; đánh dấu `test.fail` đến khi sửa) | `e2e/scrum_482_e32_1_2fa_recovery.spec.js` › `TC-11 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | SCRUM-585 |

Ghi chú: ca FAIL đã biết được đánh dấu `test.fail(...)` kèm mã bug để CI vẫn xanh; khi dev sửa xong, Playwright báo "expected to fail but passed" → bỏ dòng `test.fail`.
Nhóm B bị BLOCKED vì nhóm chưa có tài khoản thử với token dùng cho script; việc lấy token từ trình duyệt bị công cụ kiểm duyệt quyền chặn. Chạy lại khi có tài khoản thử (đặt biến môi trường như hướng dẫn).

