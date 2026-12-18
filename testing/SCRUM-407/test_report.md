# Báo Cáo Kiểm Thử Hộp Trắng (`qa-wb`) — SCRUM-407 [E11.3] Bản tin tổng hợp AI định kỳ cho Chủ cơ sở (D5-04)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-407` | **Story:** `SCRUM-154` | **Task code:** `SCRUM-291` (Nguyễn Minh Đức, PR #117)
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026
- **Môi trường:** Backend Spring Boot (`localhost:8080`) kết nối Supabase thật (`rpfuwnwanlbovozkykee`), Flutter 3.47.3, commit `dev@54799fc`
- **Kết quả Unit Test:** Backend `DigestServiceTest (10/10 PASS)`; Frontend `ai_digest_screen_test.dart (3/3 PASS)`
- **Postman Collection:** `testing/SCRUM-407/postman/SCRUM-407_E11_3.postman_collection.json`

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **6** | **6** | **0** | **0** | In Review |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E11.3 | **PASS** | `testing/SCRUM-407/evidence/TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra đọc/lưu cấu hình bản tin (`GET/PUT /ai/digest-settings`) & validate email người nhận thêm | **PASS** | `testing/SCRUM-407/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra xử lý an toàn khi gọi tạo bản tin lúc thiếu `ANTHROPIC_API_KEY` | **PASS** | `testing/SCRUM-407/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra RBAC nghiêm ngặt: CHỈ `OWNER` được truy cập | **PASS** | `testing/SCRUM-407/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) cho D5-04 | **PASS** | `testing/SCRUM-407/evidence/TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #117 | **PASS** | `testing/SCRUM-407/evidence/../postman/SCRUM-407_E11_3.postman_collection.json` |

## 4. Lỗi phát hiện & Ghi chú
- Không phát hiện bug chức năng/bảo mật trong phạm vi hộp trắng.
- *Ghi chú môi trường Sprint 3:* Trong quá trình chuẩn bị dữ liệu kiểm thử, phát hiện thêm lỗi hồi quy `SCRUM-637` (Highest — `POST /api/v1/surveys/rate` trả 502 do thiếu hàm `award_loyalty_points` từ `SCRUM-296`) và `SCRUM-638` (Highest — thiếu bảng `compensation_requests` từ `SCRUM-300`); cả hai đã được mở Bug gán cho Huỳnh Gia Phong.
- Toàn bộ dữ liệu kiểm thử (`QA Sprint3 1812` và 4 tài khoản QA) đã được xóa sạch khỏi Supabase sau khi hoàn tất.
