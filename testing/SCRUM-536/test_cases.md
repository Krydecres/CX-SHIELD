# Test Cases — SCRUM-536: [E36.1] Kiểm thử tự động quản trị cơ sở thuê bao

- **Story:** SCRUM-478 [E36.1] Quản trị Cơ sở Thuê bao, Hạn mức & Trạng thái Dùng thử — màn D6-10
- **Task code:** SCRUM-494 (Hiếu Vũ Đức), đã merge vào `dev`. Trên Jira task code vẫn ở trạng thái Idea, chưa có comment kết quả
- **Loại kiểm thử:** Kiểm thử tự động (qa-auto)
- **Phiên bản kiểm thử:** `dev` @ `bbd8164`
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 10/12/2026

## 1. Điều kiện chuẩn bị

1. `npm ci` ở thư mục gốc (Playwright 1.64.1).
2. Nhóm A (không cần tài khoản): backend `dev` chạy profile smoke giống CI: `./mvnw spring-boot:run -Dspring-boot.run.profiles=smoke`.
3. Nhóm B: backend nối Supabase nhóm và biến môi trường token (xem đầu file script). Không ghi cứng token / mật khẩu trong script.
4. Chạy: `npx playwright test e2e/scrum_494_e36_1_tenants.spec.js`

## 2. Danh sách test case

| ID | Nhóm | Tên test case | Script | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Tự động | Danh sách cơ sở khi chưa đăng nhập → 401 | `e2e/scrum_494_e36_1_tenants.spec.js` › `TC-01 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-02 | Tự động | Thống kê khi chưa đăng nhập → 401 | `e2e/scrum_494_e36_1_tenants.spec.js` › `TC-02 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-03 | Tự động | Gia hạn khi chưa đăng nhập → 401 | `e2e/scrum_494_e36_1_tenants.spec.js` › `TC-03 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-04 | Tự động | Tạm khoá khi chưa đăng nhập → 401 | `e2e/scrum_494_e36_1_tenants.spec.js` › `TC-04 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-05 | Tự động | Mở lại với JWT giả → 401 | `e2e/scrum_494_e36_1_tenants.spec.js` › `TC-05 …` | **PASS** | evidence/playwright-run-1..3.txt, evidence/playwright-report.zip | — |
| TC-06 | Tự động | Không phải PLATFORM_ADMIN → 403 (cần USER_TOKEN) | `e2e/scrum_494_e36_1_tenants.spec.js` › `TC-06 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-07 | Tự động | Danh sách có hạn mức, trạng thái hợp lệ (cần ADMIN_TOKEN) | `e2e/scrum_494_e36_1_tenants.spec.js` › `TC-07 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-08 | Tự động | Tổng thống kê = số dòng (cần ADMIN_TOKEN) | `e2e/scrum_494_e36_1_tenants.spec.js` › `TC-08 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-09 | Tự động | Gia hạn 0 / 3651 ngày → 400 (cần ADMIN_TOKEN) | `e2e/scrum_494_e36_1_tenants.spec.js` › `TC-09 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-10 | Tự động | Cơ sở không tồn tại → 404 (cần ADMIN_TOKEN) | `e2e/scrum_494_e36_1_tenants.spec.js` › `TC-10 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |
| TC-11 | Tự động | Khoá → 409 → mở → 409 (cần ADMIN_TOKEN, TEST_BUSINESS_ID) | `e2e/scrum_494_e36_1_tenants.spec.js` › `TC-11 …` | **BLOCKED** | — (bị bỏ qua: thiếu biến môi trường token) | — |

Ghi chú: ca FAIL đã biết được đánh dấu `test.fail(...)` kèm mã bug để CI vẫn xanh; khi dev sửa xong, Playwright báo "expected to fail but passed" → bỏ dòng `test.fail`.
Nhóm B bị BLOCKED vì nhóm chưa có tài khoản thử với token dùng cho script; việc lấy token từ trình duyệt bị công cụ kiểm duyệt quyền chặn. Chạy lại khi có tài khoản thử (đặt biến môi trường như hướng dẫn).

