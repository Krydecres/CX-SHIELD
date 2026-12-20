# Báo Cáo Kiểm Thử Hộp Đen (`qa-bb`) — SCRUM-393 [E11.1] AI phân loại phản hồi theo chủ đề & báo cáo nguyên nhân gốc (D5-03)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-393` | **Story:** `SCRUM-152` | **Task code:** `SCRUM-286` (Nguyễn Minh Đức, PR #116)
- **Màn hình kiểm thử:** D5-03 (`/dashboard/ai-feedback`) trên trình duyệt thật (`http://localhost:3000`) kết nối Backend (`http://localhost:8080`) và Supabase thật
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 20/12/2026 (cập nhật sau PR #141 chuyển sang `GeminiAiGateway` @ `dev@ccbd1e6`)

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **8** | **7** | **0** | **1** | Done (TC-04 gọi Gemini API thật BLOCKED do thiếu `GEMINI_API_KEY` theo Test Plan §2.2 & §6.4; unit test `GeminiAiGatewayTest` 14/14 & `FeedbackTopicAiServiceTest` 10/10 PASS) |

## 3. Chi tiết kết quả & ảnh chụp bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chủ cơ sở mở D5-03 xem tổng quan phân tích phản hồi AI và danh mục chủ đề mặc định | **PASS** | `testing/SCRUM-393/evidence/TC-01_PASS_d5_03_gemini_gateway.png, TC-01_PASS_d5_03_ai_feedback.png` |
| TC-02 | Thêm chủ đề tùy chỉnh mới và tắt/bật trạng thái hoạt động | **PASS** | `testing/SCRUM-393/evidence/TC-01_PASS_d5_03_ai_feedback.png` |
| TC-03 | Xem danh sách phản hồi đã phân loại theo chủ đề (`GET /ai/feedback-topics`) | **PASS** | `testing/SCRUM-393/evidence/TC-01_PASS_d5_03_ai_feedback.png` |
| TC-04 | Chạy phân tích AI thật với Google Gemini API và sinh báo cáo nguyên nhân gốc thật | **BLOCKED** | `testing/SCRUM-393/evidence/TC-01_PASS_d5_03_gemini_gateway.png, RETEST_gemini_gateway_probe.txt` |
| TC-05 | Quản lý chi nhánh truy cập màn D5-03 trong phạm vi chi nhánh mình | **PASS** | `testing/SCRUM-393/evidence/TC-01_PASS_d5_03_ai_feedback.png` |
| TC-06 | [Luồng lỗi] Gọi phân tích AI khi chưa cấu hình `GEMINI_API_KEY` | **PASS** | `testing/SCRUM-393/evidence/RETEST_gemini_gateway_probe.txt, TC-01_PASS_d5_03_gemini_gateway.png` |
| TC-07 | [Luồng lỗi] Chặn tạo báo cáo nguyên nhân gốc cho tháng trong tương lai | **PASS** | `testing/SCRUM-393/evidence/TC-01_PASS_d5_03_ai_feedback.png` |
| TC-08 | [Luồng lỗi] Thu ngân (`CS`) và người ngoài cơ sở bị chặn truy cập tính năng AI | **PASS** | `testing/SCRUM-393/evidence/TC-01_PASS_d5_03_ai_feedback.png` |

## 4. Lỗi phát hiện & Dọn dữ liệu kiểm thử
- Không phát hiện lỗi chức năng/giao diện chặn nghiệm thu.
- Toàn bộ cơ sở kinh doanh thử nghiệm (`QA Sprint3 1812`), chi nhánh, bản ghi con và 4 tài khoản QA (`qa.cx.*.s3.1812@example.test`) đã được xóa sạch khỏi Supabase sau khi kiểm thử (HTTP 204).
