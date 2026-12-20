# Báo Cáo Kiểm Thử Hộp Đen (`qa-bb`) — SCRUM-408 [E11.3] Bản tin tổng hợp AI định kỳ cho Chủ cơ sở (D5-04)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-408` | **Story:** `SCRUM-154` | **Task code:** `SCRUM-291` (Nguyễn Minh Đức, PR #117)
- **Màn hình kiểm thử:** D5-04 (`/dashboard/ai-digest`) trên trình duyệt thật (`http://localhost:3000`) kết nối Backend (`http://localhost:8080`) và Supabase thật
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 20/12/2026 (cập nhật sau PR #141 chuyển sang `GeminiAiGateway` @ `dev@ccbd1e6`)

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **8** | **6** | **0** | **2** | Done (TC-03/TC-04 gọi Gemini API & SMTP thật BLOCKED do thiếu `GEMINI_API_KEY` & `MAIL_HOST` theo Test Plan §2.2 & §6.4; unit test `GeminiAiGatewayTest` 14/14 & `DigestServiceTest` 10/10 PASS) |

## 3. Chi tiết kết quả & ảnh chụp bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chủ cơ sở mở D5-04 xem danh sách bản tin và cấu hình lịch gửi định kỳ | **PASS** | `testing/SCRUM-408/evidence/TC-01_PASS_d5_04_gemini_gateway.png, TC-01_PASS_d5_04_ai_digest_owner.png` |
| TC-02 | Chủ cơ sở cập nhật và lưu cấu hình lịch gửi bản tin định kỳ | **PASS** | `testing/SCRUM-408/evidence/TC-01_PASS_d5_04_gemini_gateway.png` |
| TC-03 | Tạo bản tin AI thật bằng Google Gemini API | **BLOCKED** | `testing/SCRUM-408/evidence/TC-01_PASS_d5_04_gemini_gateway.png, RETEST_gemini_gateway_probe.txt` |
| TC-04 | Gửi email bản tin thật tới Chủ cơ sở & danh sách người nhận thêm | **BLOCKED** | `testing/SCRUM-408/evidence/TC-01_PASS_d5_04_gemini_gateway.png, RETEST_gemini_gateway_probe.txt` |
| TC-05 | [Luồng lỗi] Lưu cấu hình với email người nhận thêm sai định dạng | **PASS** | `testing/SCRUM-408/evidence/TC-01_PASS_d5_04_ai_digest_owner.png` |
| TC-06 | [Luồng lỗi] Tạo bản tin khi chưa cấu hình `GEMINI_API_KEY` | **PASS** | `testing/SCRUM-408/evidence/RETEST_gemini_gateway_probe.txt, TC-01_PASS_d5_04_gemini_gateway.png` |
| TC-07 | [Luồng lỗi — Bảo mật] Quản lý chi nhánh (`BRANCH_MANAGER`) bị chặn mở D5-04 | **PASS** | `testing/SCRUM-408/evidence/TC-07_PASS_d5_04_bm_denied.png` |
| TC-08 | [Luồng lỗi — Bảo mật] Thu ngân (`CS`) và người ngoài cơ sở bị chặn truy cập API bản tin | **PASS** | `testing/SCRUM-408/evidence/TC-07_PASS_d5_04_bm_denied.png` |

## 4. Lỗi phát hiện & Dọn dữ liệu kiểm thử
- Không phát hiện lỗi chức năng/giao diện chặn nghiệm thu.
- Toàn bộ cơ sở kinh doanh thử nghiệm (`QA Sprint3 1812`), chi nhánh, bản ghi con và 4 tài khoản QA (`qa.cx.*.s3.1812@example.test`) đã được xóa sạch khỏi Supabase sau khi kiểm thử (HTTP 204).
