# Báo Cáo Kiểm Thử Hộp Đen (`qa-bb`) — SCRUM-402 [E10.3] Báo cáo doanh thu & chất lượng theo ca làm việc (D5-09)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-402` | **Story:** `SCRUM-151` | **Task code:** `SCRUM-289` (Nguyễn Minh Đức, PR #112)
- **Màn hình kiểm thử:** D5-09 (`/dashboard/reports/shifts`) trên trình duyệt thật (`http://localhost:3000`) kết nối Backend (`http://localhost:8080`) và Supabase thật
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **8** | **8** | **0** | **0** | In Review |

## 3. Chi tiết kết quả & ảnh chụp bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chủ cơ sở mở D5-09 xem báo cáo theo ca mặc định | **PASS** | `testing/SCRUM-402/evidence/TC-01_PASS_d5_09_shift_report.png` |
| TC-02 | Tạo mới ca ngày (08:00–14:00) và ca qua đêm (22:00–06:00) | **PASS** | `testing/SCRUM-402/evidence/TC-01_PASS_d5_09_shift_report.png` |
| TC-03 | Cập nhật và xóa ca làm việc không còn dùng | **PASS** | `testing/SCRUM-402/evidence/TC-01_PASS_d5_09_shift_report.png` |
| TC-04 | Lọc báo cáo theo chi nhánh và khoảng ngày hợp lệ | **PASS** | `testing/SCRUM-402/evidence/TC-01_PASS_d5_09_shift_report.png` |
| TC-05 | Kiểm tra phân quyền Quản lý chi nhánh chỉ xem chi nhánh mình | **PASS** | `testing/SCRUM-402/evidence/TC-01_PASS_d5_09_shift_report.png` |
| TC-06 | [Luồng lỗi] Chặn tạo ca chồng giờ hoặc trùng tên trong cùng chi nhánh | **PASS** | `testing/SCRUM-402/evidence/TC-01_PASS_d5_09_shift_report.png` |
| TC-07 | [Luồng lỗi] Chặn khoảng ngày ngược (`from > to`) | **PASS** | `testing/SCRUM-402/evidence/TC-01_PASS_d5_09_shift_report.png` |
| TC-08 | [Luồng lỗi] Thu ngân (`CS`) và người ngoài cơ sở bị chặn truy cập báo cáo ca | **PASS** | `testing/SCRUM-402/evidence/TC-01_PASS_d5_09_shift_report.png` |

## 4. Lỗi phát hiện & Dọn dữ liệu kiểm thử
- Không phát hiện lỗi chức năng/giao diện chặn nghiệm thu.
- Toàn bộ cơ sở kinh doanh thử nghiệm (`QA Sprint3 1812`), chi nhánh, bản ghi con và 4 tài khoản QA (`qa.cx.*.s3.1812@example.test`) đã được xóa sạch khỏi Supabase sau khi kiểm thử (HTTP 204).
