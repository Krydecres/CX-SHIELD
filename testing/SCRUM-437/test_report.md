# Báo Cáo Kiểm Thử Hộp Trắng (`qa-wb`) — SCRUM-437 [E20.3] Lưu & quản lý tệp ghi âm trong hồ sơ khiếu nại CRM (D4-04 / D4-05)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-437` | **Story:** `SCRUM-171` | **Task code:** `SCRUM-301` (Dong Gun Lê Ngô, PR #97)
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 30/12/2026 (retest trên `dev@aa9ac74`)
- **Môi trường:** Backend Spring Boot (`localhost:8080`) kết nối Supabase thật (`rpfuwnwanlbovozkykee`), Flutter 3.47.3, commit `dev@aa9ac74`
- **Kết quả Unit Test:** Backend `ComplaintVoiceServiceTest (7/7 PASS)`; Frontend `complaint_voice_test.dart (4/4 PASS)`; `flutter analyze` module khiếu nại (`0 issues`)
- **Postman Collection:** `testing/SCRUM-437/postman/SCRUM-437_E20_3.postman_collection.json`

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **6** | **6** | **0** | **0** | **Done** (`SCRUM-638` đã được khắc phục hoàn toàn trên `dev@aa9ac74` & Supabase thật; toàn bộ 6/6 TC PASS) |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E20.3 | **PASS** | `testing/SCRUM-437/evidence/TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra validation định dạng tệp, dung lượng và thời lượng âm thanh | **PASS** | `testing/SCRUM-437/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra RBAC & chặn truy cập chéo chi nhánh (complaints/download/delete) | **PASS** | `testing/SCRUM-437/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra luồng `POST /voice` hợp lệ, tải xuống `X-Content-Type-Options: nosniff`, thay thế và `DELETE /voice` trên Supabase thật | **PASS** | `testing/SCRUM-437/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) cho module khiếu nại & widget ghi âm trên D4-04/D4-05 | **PASS** | `testing/SCRUM-437/evidence/TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #97 + bản vá `aa9ac74` | **PASS** | `testing/SCRUM-437/postman/SCRUM-437_E20_3.postman_collection.json` |

## 4. Xác minh lại lỗi & Dọn dữ liệu kiểm thử
- **SCRUM-638 (Highest — RETEST ĐẠT → Done):** Bản vá `aa9ac74` (`database/n6_e31_1_compensation_read_access.sql`) đã cấp `GRANT SELECT ON public.compensation_requests TO authenticated` kèm RLS policy `compensation_requests_select_branch_access` dựa trên `private.has_branch_access(f.branch_id, NULL::text[])` và đã được áp dụng trên Supabase. Kiểm thử lại live xác nhận: `OWNER` gọi `GET /complaints` (200), `GET /complaints/{id}` (200), `POST /voice` (200), `GET /voice/download` (200 + `nosniff`), thay thế tệp (200), `DELETE /voice` (200); `BRANCH_MANAGER` chỉ đọc được chi nhánh được gán CN01 (200) và bị chặn chéo chi nhánh CN02 (404).
- Toàn bộ dữ liệu kiểm thử (`QA Sprint3 Retest 3012`) và các tệp `.wav` tạm đã được xóa sạch khỏi Supabase và thư mục cục bộ sau khi hoàn tất.
