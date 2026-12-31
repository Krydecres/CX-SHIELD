# Test Report — SCRUM-397: [E3.2] Kiểm thử tự động so sánh hiệu quả giữa các chi nhánh

## 1. Mục tiêu và phạm vi

Tự động hóa kiểm thử luồng chính, phân quyền RLS và luồng sai cho Story **SCRUM-130** `[E3.2] So sánh Hiệu quả Phễu giữa các Chi nhánh (Multi-branch)` — màn **D5-02**, task code **SCRUM-287** (Phạm Hữu Đức, PR #111), tích hợp vào CI phục vụ kiểm thử hồi quy.

- Script API Playwright: `e2e/scrum_287_e3_2_branch_comparison.spec.js` (đã thêm vào `.github/workflows/smoke-test.yml`)
- Script UI Flutter: `frontend/test/d5_02_branch_comparison_automation_test.dart` (tự động chạy trong job `frontend-unit-test` của CI)
- Bảng test case: `testing/SCRUM-397/test_cases.md`

## 2. Môi trường kiểm thử

| Thành phần | Cấu hình |
| :-- | :-- |
| Mã nguồn | `dev` @ `4b01930` (nhánh `test/SCRUM-395-397-e3-2-branch-comparison`) |
| Backend | OpenJDK 21, Spring Boot cổng 8080 (chạy cả chế độ `smoke` CI và nối Supabase thật `rpfuwnwanlbovozkykee`) |
| Frontend | Flutter stable (`flutter test`) |
| Node / Playwright | Node.js v24.19.0, `@playwright/test` (`npm ci`) |

## 3. Bảng tổng hợp kết quả

| Bộ test | Tổng ca | Đạt (3/3 lần chạy liên tiếp) | Bỏ qua | Lỗi | Bằng chứng |
| :-- | :-: | :-: | :-: | :-: | :-- |
| Playwright API — chế độ CI `smoke` (không token) | 12 | 5 (Nhóm A) | 7 (Nhóm B) | 0 | `evidence/AUTO_playwright_smoke_run_1.txt`..`_3.txt` |
| Playwright API — đầy đủ trên Supabase thật (có token thử) | 12 | **12** (Nhóm A + B) | 0 | 0 | `evidence/AUTO_playwright_supabase_run_1.txt`..`_3.txt` |
| Flutter UI Automation (`d5_02_branch_comparison_automation_test.dart`) | 7 | **7** | 0 | 0 | `evidence/AUTO_flutter_run_1.txt`..`_3.txt` |
| **Tổng cộng (đầy đủ)** | **19** | **19** | **0** | **0** | |

## 4. Độ ổn định & tích hợp CI

- Đã chạy **3 lần liên tiếp** cho cả 3 chế độ:
  - Playwright `smoke` (không token): `5 passed, 7 skipped` cả 3 lần.
  - Playwright nối Supabase thật (có token thử): **`12 passed` cả 3 lần** (23.3s / 21.9s / 27.8s).
  - Flutter UI automation: **`7 passed` cả 3 lần**, 0 warning.
- Đã bổ sung `e2e/scrum_287_e3_2_branch_comparison.spec.js` vào `.github/workflows/smoke-test.yml` (Test Plan v2.2 mục 8.5).

## 5. Danh sách bug

Không phát hiện bug qua kịch bản tự động.

## 6. Kết luận

**Đạt điều kiện kết thúc (Test Plan v2.2 mục 10.2)** — 19/19 test case automation PASS ổn định 3/3 lần chạy liên tiếp, đã đưa vào CI.
