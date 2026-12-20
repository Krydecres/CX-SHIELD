# Báo Cáo Kiểm Thử Hộp Trắng (`qa-wb`) — SCRUM-419 [E25.3] Thống kê hiệu quả giới thiệu & bảng xếp hạng đại sứ (D5-07)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-419` | **Story:** `SCRUM-182` | **Task code:** `SCRUM-295` (Dong Gun Lê Ngô, PR #101 (bổ sung #119))
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 20/12/2026 (retest PASS sau PR #133)
- **Môi trường:** Backend Spring Boot (`localhost:8080`) kết nối Supabase thật (`rpfuwnwanlbovozkykee`), Flutter 3.47.3, commit `dev@ccbd1e6`
- **Kết quả Unit Test:** Backend `ReferralAnalyticsServiceTest (4/4 PASS)`; Frontend `d5_07_referral_analytics_test.dart (4/4 PASS)`
- **Postman Collection:** `testing/SCRUM-419/postman/SCRUM-419_E25_3.postman_collection.json`

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **6** | **6** | **0** | **0** | Done (đã retest PASS SCRUM-635) |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E25.3 | **PASS** | `testing/SCRUM-419/evidence/TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra phân quyền & cô lập chi nhánh cho Quản lý chi nhánh khi bỏ trống `branchId` | **PASS** | `testing/SCRUM-419/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra lọc `branchId` hợp lệ và chặn `branchId` không thuộc quyền BM / Outsider | **PASS** | `testing/SCRUM-419/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra giá trị biên tham số `days` (1, 30, 365, 0, 366) và công thức tỷ lệ chuyển đổi | **PASS** | `testing/SCRUM-419/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) và không có cảnh báo | **PASS** | `testing/SCRUM-419/evidence/TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #101/#119 | **PASS** | `testing/SCRUM-419/evidence/../postman/SCRUM-419_E25_3.postman_collection.json` |

## 4. Lỗi phát hiện & Ghi chú
- **SCRUM-635 (High — Bảo mật/Phân quyền — ĐÃ SỬA & RETEST ĐẠT → Done):** Sau PR #133 (`ReferralAnalyticsService.getAnalytics`), khi Quản lý chi nhánh không truyền `branchId`, backend tự động giới hạn kết quả về tập chi nhánh được phân quyền theo RLS (`accountRepository.findBranches`), hoàn toàn không lộ dữ liệu hay SĐT khách của chi nhánh khác.
- Toàn bộ dữ liệu kiểm thử (`QA Sprint3 Retest 1912` và 4 tài khoản QA) đã được xóa sạch khỏi Supabase sau khi hoàn tất.
