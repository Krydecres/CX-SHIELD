# Báo Cáo Kiểm Thử Hộp Trắng (`qa-wb`) — SCRUM-516 [E34.1] Trình tạo khảo sát linh hoạt & mẫu ngành (D6-07 / M6-01)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-516` | **Story:** `SCRUM-472` | **Task code:** `SCRUM-488` (Dong Gun Lê Ngô, PR #106)
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026
- **Môi trường:** Backend Spring Boot (`localhost:8080`) kết nối Supabase thật (`rpfuwnwanlbovozkykee`), Flutter 3.47.3, commit `dev@54799fc`
- **Kết quả Unit Test:** Backend `SurveyBuilderServiceTest (3/3 PASS)`; Frontend `survey_builder_test.dart (3/3 PASS)`
- **Postman Collection:** `testing/SCRUM-516/postman/SCRUM-516_E34_1.postman_collection.json`

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **6** | **6** | **0** | **0** | In Review |

## 3. Chi tiết kết quả & bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E34.1 | **PASS** | `testing/SCRUM-516/evidence/TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra lấy 4 mẫu ngành (`FNB`, `RETAIL`, `SPA`, `HOTEL`) & tạo mẫu khảo sát từ preset | **PASS** | `testing/SCRUM-516/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra biểu mẫu công khai `GET /public/surveys/{id}` và `POST /public/surveys/{id}/submit` kèm NPS 0–10 & rẽ nhánh | **PASS** | `testing/SCRUM-516/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra validation 422 (< 2 lựa chọn trắc nghiệm), 404 UUID không tồn tại và RBAC (`CS` chỉ xem) | **PASS** | `testing/SCRUM-516/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) cho D6-07 và M6-01 | **PASS** | `testing/SCRUM-516/evidence/TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #106 | **PASS** | `testing/SCRUM-516/evidence/../postman/SCRUM-516_E34_1.postman_collection.json` |

## 4. Lỗi phát hiện & Ghi chú
- Không phát hiện bug chức năng/bảo mật trong phạm vi hộp trắng.
- *Ghi chú môi trường Sprint 3:* Trong quá trình chuẩn bị dữ liệu kiểm thử, phát hiện thêm lỗi hồi quy `SCRUM-637` (Highest — `POST /api/v1/surveys/rate` trả 502 do thiếu hàm `award_loyalty_points` từ `SCRUM-296`) và `SCRUM-638` (Highest — thiếu bảng `compensation_requests` từ `SCRUM-300`); cả hai đã được mở Bug gán cho Huỳnh Gia Phong.
- Toàn bộ dữ liệu kiểm thử (`QA Sprint3 1812` và 4 tài khoản QA) đã được xóa sạch khỏi Supabase sau khi hoàn tất.
