# Test Cases — SCRUM-397: [E3.2] Kiểm thử tự động so sánh hiệu quả giữa các chi nhánh

- **Story:** SCRUM-130 `[E3.2] So sánh Hiệu quả Phễu giữa các Chi nhánh (Multi-branch)` — màn `D5-02`
- **Task code:** SCRUM-287 (Phạm Hữu Đức) — PR #111 (`651396b`)
- **Loại kiểm thử:** Kiểm thử tự động (`qa-auto`, Playwright API + Flutter Widget Automation) theo Test Plan v2.2 mục 5.4
- **Phiên bản kiểm thử:** `dev` @ `4b01930`
- **Người thực hiện:** Dang Ngoc Chau
- **Ngày thực hiện:** 18/12/2026

## 1. Kịch bản tự động

1. **Playwright API:** `e2e/scrum_287_e3_2_branch_comparison.spec.js` (**12 test case**)
   - **Nhóm A (TC-01..TC-05):** 5 ca không cần tài khoản / DB, chạy trực tiếp trong CI (job `smoke-test`, backend profile `smoke`). Đã tích hợp vào `.github/workflows/smoke-test.yml`.
   - **Nhóm B (TC-06..TC-12):** 7 ca chạy trên máy kiểm thử nối Supabase thật với biến môi trường `OWNER_TOKEN`, `BM_TOKEN`, `CS_TOKEN`, `OUTSIDER_TOKEN`, `BUSINESS_ID`, `BRANCH_ID`, `BRANCH2_ID` (không hardcode mật khẩu/token).
2. **Flutter Widget Automation:** `frontend/test/d5_02_branch_comparison_automation_test.dart` (**7 test case**)
   - Chạy tự động hoàn toàn trong CI (job `frontend-unit-test`), bao phủ luồng chính và luồng biên/sai.

## 2. Cách chạy

```powershell
# 1. Playwright (CI smoke - Nhóm A; đặt thêm env vars khi chạy đủ 12/12 ca trên Supabase thật)
npx playwright test e2e/scrum_287_e3_2_branch_comparison.spec.js --reporter=list

# 2. Flutter Automation (7/7 ca độc lập, chạy cả trên máy và CI)
cd frontend
flutter test --reporter expanded test/d5_02_branch_comparison_automation_test.dart
```

## 3. Danh sách Test Case chi tiết (19/19 PASS)

### A. Playwright API (`e2e/scrum_287_e3_2_branch_comparison.spec.js`)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-01 | Tự động (API - CI) | Gọi API so sánh chi nhánh khi chưa đăng nhập bị từ chối 401 | Backend `:8080` (`smoke` & Supabase) | Gửi `GET /api/v1/businesses/{fake}/branch-comparison` không kèm `Authorization`. | HTTP `401`. | `401` (3/3 smoke + 3/3 Supabase). | **PASS** | `evidence/AUTO_playwright_smoke_run_1.txt`..`_3.txt`, `evidence/AUTO_playwright_supabase_run_1.txt`..`_3.txt` | — |
| TC-02 | Tự động (API - CI) | JWT sai chữ ký / giả mạo bị từ chối 401 | Backend `:8080` | Gửi `GET .../branch-comparison` kèm `Authorization: Bearer abc.def.ghi`. | HTTP `401`. | `401` (3/3 smoke + 3/3 Supabase). | **PASS** | `evidence/AUTO_playwright_supabase_run_1.txt`..`_3.txt` | — |
| TC-03 | Tự động (API - CI) | Header `Authorization: Bearer ` rỗng bị từ chối 401 | Backend `:8080` | Gửi `GET .../branch-comparison` kèm `Authorization: Bearer `. | HTTP `401`. | `401` (3/3 smoke + 3/3 Supabase). | **PASS** | `evidence/AUTO_playwright_supabase_run_1.txt`..`_3.txt` | — |
| TC-04 | Tự động (API - CI) | Gọi phương thức `POST` khi chưa đăng nhập bị từ chối 401 | Backend `:8080` | Gửi `POST /api/v1/businesses/{fake}/branch-comparison` với `{}`. | HTTP `401`. | `401` (3/3 smoke + 3/3 Supabase). | **PASS** | `evidence/AUTO_playwright_supabase_run_1.txt`..`_3.txt` | — |
| TC-05 | Tự động (API - CI) | Tham số ngày sai định dạng khi chưa đăng nhập vẫn bị chặn 401 | Backend `:8080` | Gửi `GET .../branch-comparison?from=not-a-date&to=2026-12-18` không token. | HTTP `401`. | `401` (3/3 smoke + 3/3 Supabase). | **PASS** | `evidence/AUTO_playwright_supabase_run_1.txt`..`_3.txt` | — |
| TC-06 | Tự động (API - DB) | Chủ cơ sở lấy báo cáo mặc định 30 ngày (200) và xếp hạng đúng | Backend nối Supabase + `OWNER_TOKEN`, `BUSINESS_ID` | Gửi `GET .../branch-comparison` bằng `OWNER_TOKEN`, kiểm tra `totals`, `branches`, `rank` 1..n, tổng `scanCount`. | HTTP `200`, `rank` 1..n, `totals.scanCount == sum(branch.scanCount)`. | Đạt 3/3 lần chạy liên tiếp trên Supabase thật. | **PASS** | `evidence/AUTO_playwright_supabase_run_1.txt`..`_3.txt` | — |
| TC-07 | Tự động (API - DB) | Biên khoảng ngày 366 ngày hợp lệ (200) và 367 ngày bị từ chối (400) | Backend nối Supabase + `OWNER_TOKEN`, `BUSINESS_ID` | Gọi `from=2025-12-17&to=2026-12-18` (366 ngày) và `from=2025-12-16&to=2026-12-18` (367 ngày). | 366 ngày → `200`; 367 ngày → `400 INVALID_DATE_RANGE` chứa `"1 năm"`. | Đạt 3/3 lần chạy liên tiếp. | **PASS** | `evidence/AUTO_playwright_supabase_run_1.txt`..`_3.txt` | — |
| TC-08 | Tự động (API - DB) | Ngày bắt đầu sau ngày kết thúc (`from > to`) trả 400 | Backend nối Supabase + `OWNER_TOKEN`, `BUSINESS_ID` | Gọi `from=2026-12-18&to=2026-12-01`. | `400 INVALID_DATE_RANGE` chứa `"Ngày bắt đầu"`. | Đạt 3/3 lần chạy liên tiếp. | **PASS** | `evidence/AUTO_playwright_supabase_run_1.txt`..`_3.txt` | — |
| TC-09 | Tự động (API - DB) | Tham số ngày sai định dạng ISO trả 400 `BAD_REQUEST` | Backend nối Supabase + `OWNER_TOKEN`, `BUSINESS_ID` | Gọi `from=18-12-2026&to=2026-12-18`. | `400 BAD_REQUEST`. | Đạt 3/3 lần chạy liên tiếp. | **PASS** | `evidence/AUTO_playwright_supabase_run_1.txt`..`_3.txt` | — |
| TC-10 | Tự động (API - DB) | Cơ sở không tồn tại / người ngoài cơ sở trả 404 `BUSINESS_NOT_FOUND` | Backend nối Supabase + `OWNER_TOKEN`, `OUTSIDER_TOKEN` | Gọi với `FAKE_BIZ` và gọi `BUSINESS_ID` bằng `OUTSIDER_TOKEN`. | `404 BUSINESS_NOT_FOUND`. | Đạt 3/3 lần chạy liên tiếp. | **PASS** | `evidence/AUTO_playwright_supabase_run_1.txt`..`_3.txt` | — |
| TC-11 | Tự động (API - DB) | Quản lý chi nhánh chỉ thấy đúng chi nhánh được gán qua RLS | Backend nối Supabase + `BM_TOKEN`, `BRANCH_ID`, `BRANCH2_ID` | Gọi `GET .../branch-comparison` bằng `BM_TOKEN`. | `200`, `branches` chỉ chứa `[BRANCH_ID]`, không có `BRANCH2_ID`. | Đạt 3/3 lần chạy liên tiếp. | **PASS** | `evidence/AUTO_playwright_supabase_run_1.txt`..`_3.txt` | — |
| TC-12 | Tự động (API - DB) | Thu ngân chỉ thấy chi nhánh được gán qua RLS | Backend nối Supabase + `CS_TOKEN`, `BRANCH_ID`, `BRANCH2_ID` | Gọi `GET .../branch-comparison` bằng `CS_TOKEN`. | `200`, `branches` chỉ chứa `[BRANCH2_ID]`, không có `BRANCH_ID`. | Đạt 3/3 lần chạy liên tiếp. | **PASS** | `evidence/AUTO_playwright_supabase_run_1.txt`..`_3.txt` | — |

### B. Flutter Widget Automation (`frontend/test/d5_02_branch_comparison_automation_test.dart`)

| ID | Nhóm | Tên test case | Điều kiện đầu vào | Các bước | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng | Bug ID |
| :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- | :-- |
| TC-FE-01 | Tự động (UI - CI) | Tải D5-02 mặc định 30 ngày hiển thị đủ 5 KPI, banner dẫn đầu/dưới TB và bảng 3 chi nhánh | `MockClient` trả payload 3 chi nhánh | Render `BranchComparisonPage`, kiểm tra query `from..to` (29 ngày chênh lệch) và các widget hiển thị. | Hiển thị đủ 5 KPI, banner dẫn đầu `Quận 3 (90%)`, dưới TB `Quận 1 (75%)`, đủ 3 dòng chi nhánh. | Đạt 3/3 lần chạy liên tiếp. | **PASS** | `evidence/AUTO_flutter_run_1.txt`..`_3.txt` | — |
| TC-FE-02 | Tự động (UI - CI) | Đổi bộ lọc sang 7 ngày và 90 ngày gọi lại API đúng số ngày | `BranchComparisonPage` đã tải mặc định | Mở dropdown chọn `"7 ngày qua"` → chọn `"90 ngày qua"`. | Phát sinh request thứ 2 (chênh 6 ngày) và thứ 3 (chênh 89 ngày). | Đạt 3/3 lần chạy liên tiếp. | **PASS** | `evidence/AUTO_flutter_run_1.txt`..`_3.txt` | — |
| TC-FE-03 | Tự động (UI - CI) | Sắp xếp cột Hài lòng và TG xử lý TB giữ chi nhánh trống ở cuối mọi chiều | Payload có `CN03` giá trị tỷ lệ/TG = `null` | Bấm cột `Hài lòng` 2 lần, bấm cột `TG xử lý TB` 2 lần. | Đổi đúng thứ tự `CN01`/`CN02` theo chiều tăng/giảm; `CN03` luôn ở vị trí cuối. | Đạt 3/3 lần chạy liên tiếp (0 warning). | **PASS** | `evidence/AUTO_flutter_run_1.txt`..`_3.txt` | — |
| TC-FE-04 | Tự động (UI - CI) | 1 chi nhánh / mọi chi nhánh đạt trung bình hiện banner tích cực | Payload 1 chi nhánh (`BRANCH_MANAGER`) | Render `BranchComparisonPage`. | Hiện banner `"Dẫn đầu: Quận 1 (80% hài lòng)"` và `"Mọi chi nhánh đều đạt hoặc vượt mức hài lòng trung bình."`. | Đạt 3/3 lần chạy liên tiếp. | **PASS** | `evidence/AUTO_flutter_run_1.txt`..`_3.txt` | — |
| TC-FE-05 | Tự động (UI - CI) | Mọi chi nhánh chưa có đánh giá hiện thông báo trống và ký hiệu `—` | Payload mọi `satisfactionRate = null` | Render `BranchComparisonPage`. | Hiện `"Chưa có lượt đánh giá nào trong khoảng thời gian này."`, không hiện banner dẫn đầu, hiện `—`. | Đạt 3/3 lần chạy liên tiếp. | **PASS** | `evidence/AUTO_flutter_run_1.txt`..`_3.txt` | — |
| TC-FE-06 | Tự động (UI - CI) | Luồng sai: lỗi API 400 hiện thông báo tiếng Việt và nút Tải lại phục hồi | Lần gọi 1 trả `400 INVALID_DATE_RANGE`, lần 2 trả `200` | Render màn hình → kiểm tra banner lỗi → bấm `"Tải lại"`. | Hiện `"Khoảng thời gian không được vượt quá 1 năm."`; sau khi bấm `"Tải lại"`, tải lại thành công. | Đạt 3/3 lần chạy liên tiếp. | **PASS** | `evidence/AUTO_flutter_run_1.txt`..`_3.txt` | — |
| TC-FE-07 | Tự động (UI - CI) | Kiểm tra biên `formatDuration` cho `null`, phút, giờ, ngày | Hàm `formatDuration` | Gọi với `null`, `0`, `59.4`, `60`, `150`, `1440`, `2160`. | Trả đúng `'—'`, `'0 phút'`, `'59 phút'`, `'1 giờ'`, `'2,5 giờ'`, `'1 ngày'`, `'1,5 ngày'`. | Đạt 3/3 lần chạy liên tiếp. | **PASS** | `evidence/AUTO_flutter_run_1.txt`..`_3.txt` | — |
