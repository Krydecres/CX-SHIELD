# Báo Cáo Kiểm Thử Hộp Trắng (`qa-wb`) — SCRUM-419 [E25.3] Thống kê hiệu quả giới thiệu & bảng xếp hạng đại sứ (D5-07)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-419` | **Story:** `SCRUM-182` | **Task code:** `SCRUM-295` (Dong Gun Lê Ngô, PR #101 (bổ sung #119))
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026
- **Môi trường:** Backend Spring Boot (`localhost:8080`) kết nối Supabase thật (`rpfuwnwanlbovozkykee`), Flutter 3.47.3, commit `dev@54799fc`
- **Kết quả Unit Test:** Backend `ReferralAnalyticsServiceTest (3/3 PASS)`; Frontend `referral_analytics_test.dart (3/3 PASS)`
- **Postman Collection:** `testing/SCRUM-419/postman/SCRUM-419_E25_3.postman_collection.json`

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **6** | **5** | **1** | **0** | Blocked (bởi bug High bảo mật SCRUM-635) |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E25.3 | **PASS** | `testing/SCRUM-419/evidence/TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra phân quyền & cô lập chi nhánh cho Quản lý chi nhánh khi bỏ trống `branchId` | **FAIL** | `testing/SCRUM-419/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra lọc `branchId` hợp lệ và chặn `branchId` không thuộc quyền BM / Outsider | **PASS** | `testing/SCRUM-419/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra giá trị biên tham số `days` (1, 30, 365, 0, 366) và công thức tỷ lệ chuyển đổi | **PASS** | `testing/SCRUM-419/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) và không có cảnh báo | **PASS** | `testing/SCRUM-419/evidence/TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #101/#119 | **PASS** | `testing/SCRUM-419/evidence/../postman/SCRUM-419_E25_3.postman_collection.json` |

## 4. Lỗi phát hiện & Ghi chú
- SCRUM-635 (High — Bảo mật/Phân quyền): `GET /api/v1/businesses/{id}/referrals/analytics` khi Quản lý chi nhánh (`BRANCH_MANAGER`) không truyền `branchId` dùng `db.service()` vượt qua RLS, trả về toàn bộ lượt giới thiệu và SĐT khách hàng của chi nhánh khác.
- *Ghi chú môi trường Sprint 3:* Trong quá trình chuẩn bị dữ liệu kiểm thử, phát hiện thêm lỗi hồi quy `SCRUM-637` (Highest — `POST /api/v1/surveys/rate` trả 502 do thiếu hàm `award_loyalty_points` từ `SCRUM-296`) và `SCRUM-638` (Highest — thiếu bảng `compensation_requests` từ `SCRUM-300`); cả hai đã được mở Bug gán cho Huỳnh Gia Phong.
- Toàn bộ dữ liệu kiểm thử (`QA Sprint3 1812` và 4 tài khoản QA) đã được xóa sạch khỏi Supabase sau khi hoàn tất.
