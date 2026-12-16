# Test Cases — SCRUM-352: [E7.2] Kiểm thử tự động quản lý chi nhánh

- **Story:** SCRUM-141 [E7.2] Quản lý Danh mục Chi nhánh & Cơ sở Kinh doanh Tập trung — màn D3-03
- **Task code:** SCRUM-272 (Dang Ngoc Chau)
- **Loại kiểm thử:** Kiểm thử tự động (qa-auto, Playwright API)
- **Phiên bản kiểm thử:** `dev` @ `e4e0112`
- **Người thực hiện:** Phạm Hữu Đức (nhận lại task từ Huynh Gia Phong ngày 15/12/2026)
- **Ngày thực hiện:** 16/12/2026

## 1. Kịch bản tự động

- **Script:** `e2e/scrum_272_e7_2_branches.spec.js` (Playwright, gọi API backend; `playwright.config.js` dùng `API_BASE_URL`, mặc định `http://localhost:8080`).
- **Nhóm A (3 ca)** không cần tài khoản, không ghi CSDL → chạy trong CI (job `smoke-test`, backend profile `smoke`).
- **Nhóm B (5 ca)** cần backend nối CSDL và token của tài khoản THỬ qua biến môi trường (xem đầu file script). Không hardcode token / mật khẩu.
- Ca ứng với lỗi đã biết được đánh dấu `test.fail(true, 'SCRUM-xxx …')`: đang lỗi thì báo "expected failure"; khi dev sửa xong, ca sẽ báo "unexpected pass" → bỏ dòng `test.fail` tương ứng.

## 2. Cách chạy

```
npx playwright test e2e/scrum_272_e7_2_branches.spec.js
# Nhóm B (máy kiểm thử): đặt OWNER_TOKEN, BM_TOKEN, CS_TOKEN, BUSINESS_ID, BRANCH_ID, BRANCH2_ID, … trước khi chạy
```
