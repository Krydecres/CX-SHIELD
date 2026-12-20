# Báo Cáo Kiểm Thử Hộp Trắng (`qa-wb`) — SCRUM-437 [E20.3] Lưu & quản lý tệp ghi âm trong hồ sơ khiếu nại CRM (D4-04 / D4-05)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-437` | **Story:** `SCRUM-171` | **Task code:** `SCRUM-301` (Dong Gun Lê Ngô, PR #97)
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 20/12/2026 (retest trên `dev@ccbd1e6`)
- **Môi trường:** Backend Spring Boot (`localhost:8080`) kết nối Supabase thật (`rpfuwnwanlbovozkykee`), Flutter 3.47.3, commit `dev@ccbd1e6`
- **Kết quả Unit Test:** Backend `ComplaintVoiceServiceTest (7/7 PASS)`; Frontend `complaint_voice_test.dart (3/3 PASS)`
- **Postman Collection:** `testing/SCRUM-437/postman/SCRUM-437_E20_3.postman_collection.json`

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **6** | **5** | **0** | **1** | Blocked (code E20.3 đạt UT 10/10; luồng live trên Supabase còn bị chặn 403 bởi SCRUM-638 từ E31.1) |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E20.3 | **PASS** | `testing/SCRUM-437/evidence/TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra validation định dạng tệp, dung lượng và thời lượng âm thanh | **PASS** | `testing/SCRUM-437/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra RBAC & chặn truy cập chéo chi nhánh (download/delete) | **PASS** | `testing/SCRUM-437/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra luồng `POST /voice` hợp lệ và bảo vệ chống path traversal + `X-Content-Type-Options: nosniff` | **BLOCKED** | `testing/SCRUM-437/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) cho widget ghi âm trên D4-04/D4-05 | **PASS** | `testing/SCRUM-437/evidence/TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #97 | **PASS** | `testing/SCRUM-437/evidence/../postman/SCRUM-437_E20_3.postman_collection.json` |

## 4. Lỗi phát hiện & Ghi chú
- **SCRUM-638 (Highest — Blocker từ SCRUM-300 / Huỳnh Gia Phong — RETEST CHƯA ĐẠT, chuyển lại `To Do`):** Sau PR #134, bảng `public.compensation_requests` đã tồn tại trên Supabase nên không còn trả 502, nhưng dòng 64 của `database/n6_e31_1_compensation_delivery.sql` thực hiện `REVOKE ALL ON public.compensation_requests FROM anon, authenticated;` trong khi `ComplaintRepository.findTickets` (dòng 54–62) truy vấn `LEFT JOIN compensation_requests` bằng phiên `db.user(token)` (`role = authenticated`). Do đó hễ chi nhánh có >= 1 khiếu nại, `OWNER` / `BRANCH_MANAGER` gọi `GET /complaints`, `GET /complaints/{id}` hoặc `POST /voice` đều bị PostgreSQL trả `42501 permission denied for table compensation_requests` → HTTP `403 FORBIDDEN`.
- Toàn bộ dữ liệu kiểm thử (`QA Sprint3 Retest 1912`) đã được xóa sạch khỏi Supabase sau khi hoàn tất.
