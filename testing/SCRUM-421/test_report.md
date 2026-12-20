# Báo Cáo Kiểm Thử Tự Động (`qa-auto`) — SCRUM-421 [E25.3] Thống kê hiệu quả giới thiệu & bảng xếp hạng đại sứ (D5-07)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-421` | **Story:** `SCRUM-182` | **Task code:** `SCRUM-295`
- **Script tự động:** `e2e/scrum_295_e25_3_referral_analytics.spec.js` và `frontend/test/d5_07_referral_analytics_automation_test.dart`
- **Tích hợp CI:** Đã đăng ký vào `.github/workflows/smoke-test.yml`
- **Playwright (Supabase thật):** 10/10 PASS × 3 lần liên tiếp (Supabase thật — gồm TC-10 hồi quy SCRUM-635)
- **Playwright (CI `smoke` profile — không env token):** 5/5 PASS, 5 skipped (Nhóm B cần env token)
- **Flutter Widget Automation (3 lần liên tiếp):** 5/5 PASS × 3 lần liên tiếp (Flutter Widget)
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 20/12/2026 (retest @ `dev@ccbd1e6`)

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **15** | **15** | **0** | **0** | Done |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Playwright [Nhóm A]: Gọi API thống kê giới thiệu khi chưa đăng nhập trả 401 | **PASS** | `testing/SCRUM-421/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-02 | Playwright [Nhóm A]: JWT giả mạo trả 401 | **PASS** | `testing/SCRUM-421/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-03 | Playwright [Nhóm A]: Header Authorization Bearer rỗng trả 401 | **PASS** | `testing/SCRUM-421/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-04 | Playwright [Nhóm A]: Phương thức POST không được hỗ trợ khi chưa đăng nhập trả 401 | **PASS** | `testing/SCRUM-421/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-05 | Playwright [Nhóm A]: Tham số days=0 khi chưa đăng nhập vẫn bị chặn 401 trước controller | **PASS** | `testing/SCRUM-421/evidence/AUTO_playwright_smoke.txt, AUTO_playwright_supabase_run_1..3.txt` |
| TC-06 | Playwright [Nhóm B]: Chủ cơ sở lấy thống kê mặc định 30 ngày khớp công thức tỷ lệ chuyển đổi và thứ hạng đại sứ | **PASS** | `testing/SCRUM-421/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-07 | Playwright [Nhóm B]: Khoảng ngày biên days=1 và days=365 hợp lệ (200); days=0 và days=366 trả 422 INVALID_PERIOD | **PASS** | `testing/SCRUM-421/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-08 | Playwright [Nhóm B]: Người ngoài cơ sở bị chặn 403 BUSINESS_FORBIDDEN | **PASS** | `testing/SCRUM-421/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-09 | Playwright [Nhóm B]: Lọc theo branchId hợp lệ trả 200 và branchId không thuộc quyền BM trả 404 BRANCH_NOT_FOUND | **PASS** | `testing/SCRUM-421/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-10 | Playwright [Nhóm B — SCRUM-635]: Quản lý chi nhánh không truyền branchId chỉ nhận số liệu chi nhánh mình được gán | **PASS** | `testing/SCRUM-421/evidence/AUTO_playwright_supabase_run_1..3.txt` |
| TC-FE-01 | Flutter Widget: Tải D5-07 mặc định 30 ngày hiển thị đủ 4 KPI và bảng xếp hạng đại sứ | **PASS** | `testing/SCRUM-421/evidence/AUTO_flutter_run_1..3.txt` |
| TC-FE-02 | Flutter Widget: Chuyển các kỳ 7 / 90 / 365 ngày gửi đúng query days | **PASS** | `testing/SCRUM-421/evidence/AUTO_flutter_run_1..3.txt` |
| TC-FE-03 | Flutter Widget: Trạng thái rỗng (0 lượt giới thiệu) hiển thị 0.0% và thông báo trống | **PASS** | `testing/SCRUM-421/evidence/AUTO_flutter_run_1..3.txt` |
| TC-FE-04 | Flutter Widget: Luồng sai — lỗi API 403 hiển thị thông báo lỗi quyền rõ ràng | **PASS** | `testing/SCRUM-421/evidence/AUTO_flutter_run_1..3.txt` |
| TC-FE-05 | Flutter Widget: Luồng sai — chưa xác định cơ sở kinh doanh không gọi API và báo lỗi | **PASS** | `testing/SCRUM-421/evidence/AUTO_flutter_run_1..3.txt` |

## 4. Đánh giá độ ổn định & Lỗi phát hiện
- Không phát hiện lỗi / không flaky qua 3 lần chạy liên tiếp.
- Đã kiểm chứng chạy lại trên profile `smoke` (giống hệt GitHub Actions CI) với 0 lỗi.
