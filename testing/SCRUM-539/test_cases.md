# Test Cases — SCRUM-539: [E36.2] Kiểm thử tự động chỉ số doanh thu SaaS

- **Story:** SCRUM-479 [E36.2] Bảng điều khiển Doanh thu & Chỉ số Tăng trưởng SaaS (MRR / Churn / ARPU) — màn D6-11
- **Task code:** SCRUM-495 (Hiếu Vũ Đức)
- **Loại kiểm thử:** Kiểm thử tự động (qa-auto, Playwright API)
- **Phiên bản kiểm thử:** `dev` @ `e4e0112`
- **Người thực hiện:** Phạm Hữu Đức (nhận lại task từ Huynh Gia Phong ngày 15/12/2026)
- **Ngày thực hiện:** 16/12/2026

## 1. Kịch bản tự động

- **Script:** `e2e/scrum_495_e36_2_saas_metrics.spec.js` (Playwright, gọi API backend; `playwright.config.js` dùng `API_BASE_URL`, mặc định `http://localhost:8080`).
- **Nhóm A (3 ca)** không cần tài khoản, không ghi CSDL → chạy trong CI (job `smoke-test`, backend profile `smoke`).
- **Nhóm B (7 ca)** cần backend nối CSDL và token của tài khoản THỬ qua biến môi trường (xem đầu file script). Không hardcode token / mật khẩu.
- Ca ứng với lỗi đã biết được đánh dấu `test.fail(true, 'SCRUM-xxx …')`: đang lỗi thì báo "expected failure"; khi dev sửa xong, ca sẽ báo "unexpected pass" → bỏ dòng `test.fail` tương ứng.

## 2. Cách chạy

```
npx playwright test e2e/scrum_495_e36_2_saas_metrics.spec.js
# Nhóm B (máy kiểm thử): đặt OWNER_TOKEN, BM_TOKEN, CS_TOKEN, BUSINESS_ID, BRANCH_ID, BRANCH2_ID, … trước khi chạy
```
