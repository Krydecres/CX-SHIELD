# Báo Cáo Kiểm Thử Hộp Trắng (`qa-wb`) — SCRUM-392 [E11.1] AI phân loại phản hồi theo chủ đề & báo cáo nguyên nhân gốc (D5-03)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-392` | **Story:** `SCRUM-152` | **Task code:** `SCRUM-286` (Nguyễn Minh Đức, PR #116)
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026
- **Môi trường:** Backend Spring Boot (`localhost:8080`) kết nối Supabase thật (`rpfuwnwanlbovozkykee`), Flutter 3.47.3, commit `dev@54799fc`
- **Kết quả Unit Test:** Backend `ClaudeAiGatewayTest (2/2), FeedbackTopicAiServiceTest (10/10) — 12/12 PASS`; Frontend `ai_feedback_screen_test.dart (3/3 PASS)`
- **Postman Collection:** `testing/SCRUM-392/postman/SCRUM-392_E11_1.postman_collection.json`

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **6** | **6** | **0** | **0** | In Review |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E11.1 (bao gồm mock Claude AI gateway) | **PASS** | `testing/SCRUM-392/evidence/TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra quản lý danh mục chủ đề mặc định (9 chủ đề) và thêm/tắt chủ đề tùy chỉnh | **PASS** | `testing/SCRUM-392/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra xử lý an toàn khi thiếu `ANTHROPIC_API_KEY` và chặn báo cáo tháng tương lai | **PASS** | `testing/SCRUM-392/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra phân quyền cho `OWNER`, `BM`, `CS`, `OUTSIDER` | **PASS** | `testing/SCRUM-392/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) cho D5-03 | **PASS** | `testing/SCRUM-392/evidence/TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #116 | **PASS** | `testing/SCRUM-392/evidence/../postman/SCRUM-392_E11_1.postman_collection.json` |

## 4. Lỗi phát hiện & Ghi chú
- Không phát hiện bug chức năng/bảo mật trong phạm vi hộp trắng.
- *Ghi chú môi trường Sprint 3:* Trong quá trình chuẩn bị dữ liệu kiểm thử, phát hiện thêm lỗi hồi quy `SCRUM-637` (Highest — `POST /api/v1/surveys/rate` trả 502 do thiếu hàm `award_loyalty_points` từ `SCRUM-296`) và `SCRUM-638` (Highest — thiếu bảng `compensation_requests` từ `SCRUM-300`); cả hai đã được mở Bug gán cho Huỳnh Gia Phong.
- Toàn bộ dữ liệu kiểm thử (`QA Sprint3 1812` và 4 tài khoản QA) đã được xóa sạch khỏi Supabase sau khi hoàn tất.
