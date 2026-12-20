# Báo Cáo Kiểm Thử Hộp Đen (`qa-bb`) — SCRUM-393 [E11.1] AI phân loại phản hồi theo chủ đề & báo cáo nguyên nhân gốc (D5-03)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-393` | **Story:** `SCRUM-152` | **Task code:** `SCRUM-286` (Nguyễn Minh Đức, PR #116)
- **Màn hình kiểm thử:** D5-03 (`/dashboard/ai-feedback`) trên trình duyệt thật (`http://localhost:3000`) kết nối Backend (`http://localhost:8080`) và Supabase thật
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 20/12/2026 (cập nhật sau PR #141 chuyển sang `GeminiAiGateway` @ `dev@ccbd1e6`)

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **8** | **8** | **0** | **0** | Done (đã kiểm thử gọi Google Gemini API thật PASS 100%) |

## 3. Chi tiết kết quả & ảnh chụp bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chủ cơ sở mở D5-03 xem tổng quan phân tích phản hồi AI và danh mục chủ đề mặc định | **PASS** | `testing/SCRUM-393/evidence/TC-01_PASS_d5_03_gemini_gateway.png, TC-01_PASS_d5_03_ai_feedback.png` |
| TC-02 | Thêm chủ đề tùy chỉnh mới và tắt/bật trạng thái hoạt động | **PASS** | `testing/SCRUM-393/evidence/TC-01_PASS_d5_03_ai_feedback.png` |
| TC-03 | Xem danh sách phản hồi đã phân loại theo chủ đề (`GET /ai/feedback-topics`) | **PASS** | `testing/SCRUM-393/evidence/TC-01_PASS_d5_03_ai_feedback.png` |
| TC-04 | Chạy phân tích AI thật với Google Gemini API và sinh báo cáo nguyên nhân gốc thật | **PASS** | `testing/SCRUM-393/evidence/TC-04_PASS_a_d5_03_live_gemini_topics.png, TC-04_PASS_b_d5_03_live_gemini_report.png, TC-04_PASS_live_gemini_analyze_and_report.txt` |
| TC-05 | Quản lý chi nhánh truy cập màn D5-03 trong phạm vi chi nhánh mình | **PASS** | `testing/SCRUM-393/evidence/TC-01_PASS_d5_03_ai_feedback.png` |
| TC-06 | [Luồng lỗi] Gọi phân tích AI khi chưa cấu hình `GEMINI_API_KEY` | **PASS** | `testing/SCRUM-393/evidence/RETEST_gemini_gateway_probe.txt, TC-01_PASS_d5_03_gemini_gateway.png` |
| TC-07 | [Luồng lỗi] Chặn tạo báo cáo nguyên nhân gốc cho tháng trong tương lai | **PASS** | `testing/SCRUM-393/evidence/TC-01_PASS_d5_03_ai_feedback.png` |
| TC-08 | [Luồng lỗi] Thu ngân (`CS`) và người ngoài cơ sở bị chặn truy cập tính năng AI | **PASS** | `testing/SCRUM-393/evidence/TC-01_PASS_d5_03_ai_feedback.png` |

## 4. Lỗi phát hiện & Dọn dữ liệu kiểm thử
- Không phát hiện lỗi chức năng/giao diện chặn nghiệm thu. Đã kiểm chứng gọi Google Gemini API thật (`GEMINI_API_KEY`, model `gemini-3.5-flash-lite` qua IPv4): phân loại chủ đề 3/3 phản hồi tiêu cực (`HTTP 200`) và lập báo cáo nguyên nhân gốc tháng `2026-12` (`HTTP 201`) hiển thị chính xác trên UI D5-03. *(Ghi chú nhỏ về vận hành local: trên mạng Windows có IPv6 chập chờn nên bật `-Djava.net.preferIPv4Stack=true`; khi `gemini-3.8-flash` bị Google báo 503 cao tải tạm thời có thể đặt `AI_MODEL=gemini-3.5-flash-lite` hoặc `gemini-2.5-flash`).*
- Toàn bộ cơ sở kinh doanh thử nghiệm (`QA Gemini AI 2012`), chi nhánh, bản ghi con đã được xóa sạch khỏi Supabase sau khi kiểm thử (HTTP 204).
