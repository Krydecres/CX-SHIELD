# Test Cases — SCRUM-355: [E7.3] Kiểm thử tự động phân quyền vai trò và nhân sự (RBAC)

- **Story:** SCRUM-142 [E7.3] Phân quyền Vai trò Người dùng & Quản lý Phân bổ Nhân sự (RBAC) — màn D3-04
- **Task code:** SCRUM-273 (Dang Ngoc Chau)
- **Loại kiểm thử:** Kiểm thử tự động (qa-auto, Playwright API)
- **Phiên bản kiểm thử:** `dev` @ `e4e0112`
- **Người thực hiện:** Phạm Hữu Đức (nhận lại task từ Huynh Gia Phong ngày 15/12/2026)
- **Ngày thực hiện:** 16/12/2026

## 1. Kịch bản tự động

- **Script:** `e2e/scrum_273_e7_3_staff.spec.js` (Playwright, gọi API backend; `playwright.config.js` dùng `API_BASE_URL`, mặc định `http://localhost:8080`).
- **Nhóm A (3 ca)** không cần tài khoản, không ghi CSDL → chạy trong CI (job `smoke-test`, backend profile `smoke`).
- **Nhóm B (6 ca)** cần backend nối CSDL và token của tài khoản THỬ qua biến môi trường (xem đầu file script). Không hardcode token / mật khẩu.
- Ca ứng với lỗi đã biết được đánh dấu `test.fail(true, 'SCRUM-xxx …')`: đang lỗi thì báo "expected failure"; khi dev sửa xong, ca sẽ báo "unexpected pass" → bỏ dòng `test.fail` tương ứng.

## 2. Cách chạy

```
npx playwright test e2e/scrum_273_e7_3_staff.spec.js
# Nhóm B (máy kiểm thử): đặt OWNER_TOKEN, BM_TOKEN, CS_TOKEN, BUSINESS_ID, BRANCH_ID, BRANCH2_ID, … trước khi chạy
```
