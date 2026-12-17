# Test Cases — SCRUM-331: [E18.1] Kiểm thử tự động ngưỡng cảnh báo khủng hoảng

- **Story:** SCRUM-164 [E18.1] Thiết lập ngưỡng cảnh báo khủng hoảng — D4-06
- **Task code:** SCRUM-265 (Long Quốc Cường)
- **Loại kiểm thử:** Kiểm thử tự động (qa-auto)
- **Phiên bản kiểm thử:** `dev` @ `fac0407`
- **Người thực hiện:** Phạm Hữu Đức
- **Ngày thực hiện:** 13/12/2026

## 1. Điều kiện chuẩn bị

1. `npm ci`.
2. Chạy backend (CI: profile smoke; thử thêm với backend thật).
3. Nhóm B cần biến môi trường API_TOKEN, BRANCH_ID (FEEDBACK_ID cho E18.2) của tài khoản OWNER thử nghiệm.

## 2. Test case

| ID | Nhóm | Tên test case | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01…TC-05 | Nhóm A | Các ca không cần tài khoản (401, JWT giả, không lộ lỗi kỹ thuật, sai phương thức ≠ 500) | `npx playwright test e2e/scrum_265_e18_1_crisis_rule.spec.js` | Đạt cả 3 lần | 5/5 đạt × 3 lần (backend smoke) và trên backend thật | **PASS** | evidence/playwright-run-1..3.txt | — |
| TC-06…TC-11 | Nhóm B | Đọc mặc định, lưu hợp lệ, 0 / 1441 / 101 / thiếu trường → 400, trả lại cấu hình cũ | Chạy với API_TOKEN, BRANCH_ID | Đạt | Bị skip vì thiếu token | **BLOCKED** | — | — |
| CI | CI | Đưa script vào CI | Thêm vào .github/workflows/smoke-test.yml | Workflow chạy script | Đã thêm trên nhánh test; xanh khi PR vào dev | **PASS** | — | — |
