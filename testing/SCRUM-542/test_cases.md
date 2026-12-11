# Test Cases — SCRUM-542: [E36.3] Kiểm thử tự động truy cập hỗ trợ và cờ tính năng

- **Story:** SCRUM-480 [E36.3] Truy cập Hỗ trợ có Kiểm soát & Cờ Tính năng theo Gói — màn D6-12
- **Task code:** SCRUM-496 (Hiếu Vũ Đức), đã merge vào `dev`. Trên Jira task code vẫn ở trạng thái Idea, chưa có comment kết quả
- **Loại kiểm thử:** Kiểm thử tự động (qa-auto)
- **Phiên bản kiểm thử:** `dev` @ `bbd8164`
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 10/12/2026

## 1. Điều kiện chuẩn bị

1. `npm ci` ở thư mục gốc (Playwright 1.64.1).
2. Nhóm A (không cần tài khoản): backend `dev` chạy profile smoke giống CI: `./mvnw spring-boot:run -Dspring-boot.run.profiles=smoke`.
3. Nhóm B: backend nối Supabase nhóm và biến môi trường token (xem đầu file script). Không ghi cứng token / mật khẩu trong script.
4. Chạy: `npx playwright test e2e/scrum_496_e36_3_flags_support.spec.js`

## 2. Danh sách test case

| ID | Nhóm | Tên test case | Script | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Tự động | Quản lý cờ khi chưa đăng nhập → 401 | `e2e/scrum_496_e36_3_flags_support.spec.js` › `TC-01 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-02 | Tự động | Tạo cờ khi chưa đăng nhập → 401 | `e2e/scrum_496_e36_3_flags_support.spec.js` › `TC-02 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-03 | Tự động | Cờ hiệu lực khi chưa đăng nhập → 401 | `e2e/scrum_496_e36_3_flags_support.spec.js` › `TC-03 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-04 | Tự động | Mở phiên hỗ trợ khi chưa đăng nhập → 401 | `e2e/scrum_496_e36_3_flags_support.spec.js` › `TC-04 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-05 | Tự động | Kết thúc phiên với JWT giả → 401 | `e2e/scrum_496_e36_3_flags_support.spec.js` › `TC-05 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-06 | Tự động | Không phải PLATFORM_ADMIN tạo cờ → 403 (cần USER_TOKEN) | `e2e/scrum_496_e36_3_flags_support.spec.js` › `TC-06 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-07 | Tự động | Không phải PLATFORM_ADMIN mở phiên → 403, vẫn đọc cờ hiệu lực (cần USER_TOKEN) | `e2e/scrum_496_e36_3_flags_support.spec.js` › `TC-07 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-08 | Tự động | Khoá cờ sai định dạng → 400 (cần ADMIN_TOKEN) | `e2e/scrum_496_e36_3_flags_support.spec.js` › `TC-08 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-09 | Tự động | Ghi đè không / hai đích → 400 (cần ADMIN_TOKEN) | `e2e/scrum_496_e36_3_flags_support.spec.js` › `TC-09 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-10 | Tự động | Lý do < 5 ký tự → 400 (cần ADMIN_TOKEN, TEST_BUSINESS_ID) | `e2e/scrum_496_e36_3_flags_support.spec.js` › `TC-10 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-11 | Tự động | Cơ sở không tồn tại → 404 (cần ADMIN_TOKEN) | `e2e/scrum_496_e36_3_flags_support.spec.js` › `TC-11 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-12 | Tự động | Mở 5 phút → ACTIVE → kết thúc → ENDED (cần ADMIN_TOKEN, TEST_BUSINESS_ID) | `e2e/scrum_496_e36_3_flags_support.spec.js` › `TC-12 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |

Ghi chú: ca FAIL đã biết được đánh dấu `test.fail(...)` kèm mã bug để CI vẫn xanh; khi dev sửa xong, Playwright báo "expected to fail but passed" → bỏ dòng `test.fail`.
Nhóm B bị BLOCKED vì nhóm chưa có tài khoản thử với token dùng cho script; việc lấy token từ trình duyệt bị công cụ kiểm duyệt quyền chặn. Chạy lại khi có tài khoản thử (đặt biến môi trường như hướng dẫn).

