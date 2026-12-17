# Test Cases — SCRUM-340: [E12.2] Kiểm thử tự động trả lời đánh giá Google theo mẫu

- **Story:** SCRUM-156 [E12.2] Phản hồi đánh giá lên Google Maps kèm thư viện mẫu — D4-07
- **Task code:** SCRUM-268 (Long Quốc Cường)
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
| TC-01…TC-05 | Nhóm A | Các ca không cần tài khoản (401, JWT giả, không lộ lỗi kỹ thuật, sai phương thức ≠ 500) | `npx playwright test e2e/scrum_268_e12_2_reply_templates.spec.js` | Đạt cả 3 lần | 5/5 đạt × 3 lần (backend smoke) và trên backend thật | **PASS** | evidence/playwright-run-1..3.txt | — |
| TC-06…TC-10 | Nhóm B | Tạo → sửa → xoá mẫu, mẫu rỗng 400, mẫu lạ 404, trả lời đánh giá lạ 404, trả lời rỗng | Chạy với API_TOKEN, BRANCH_ID | Đạt | Bị skip vì thiếu token | **BLOCKED** | — | — |
| CI | CI | Đưa script vào CI | Thêm vào .github/workflows/smoke-test.yml | Workflow chạy script | Đã thêm trên nhánh test; xanh khi PR vào dev | **PASS** | — | — |
