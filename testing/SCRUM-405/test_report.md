# Báo Cáo Kiểm Thử Hộp Đen (`qa-bb`) — SCRUM-405 [E11.2] KPI & bảng đua chi nhánh / nhân viên (D5-05)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-405` | **Story:** `SCRUM-153` | **Task code:** `SCRUM-290` (Nguyễn Minh Đức, PR #113)
- **Màn hình kiểm thử:** D5-05 (`/dashboard/kpi-leaderboard`) trên trình duyệt thật (`http://localhost:3000`) kết nối Backend (`http://localhost:8080`) và Supabase thật
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **8** | **8** | **0** | **0** | In Review |

## 3. Chi tiết kết quả & ảnh chụp bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chủ cơ sở mở D5-05 xem bảng đua KPI & cấu hình trọng số | **PASS** | `testing/SCRUM-405/evidence/TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-02 | Cập nhật cấu hình KPI (trọng số, mục tiêu tỷ lệ đánh giá, quỹ thưởng, điểm trừ mở lại) | **PASS** | `testing/SCRUM-405/evidence/TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-03 | Chuyển đổi kỳ xem Tuần (từ Thứ Hai) và Tháng | **PASS** | `testing/SCRUM-405/evidence/TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-04 | Kiểm tra nút Công bố bảng đua (`announce`) | **PASS** | `testing/SCRUM-405/evidence/TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-05 | Thu ngân/Nhân viên xem được bảng đua chi nhánh mình | **PASS** | `testing/SCRUM-405/evidence/TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-06 | [Luồng lỗi] Lưu cấu hình KPI với trọng số không hợp lệ (toàn 0 hoặc âm) | **PASS** | `testing/SCRUM-405/evidence/TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-07 | [Luồng lỗi] Thu ngân cố sửa cấu hình KPI hoặc bấm công bố | **PASS** | `testing/SCRUM-405/evidence/TC-01_PASS_d5_05_kpi_leaderboard.png` |
| TC-08 | [Luồng lỗi] Người ngoài cơ sở hoặc chưa đăng nhập truy cập API KPI | **PASS** | `testing/SCRUM-405/evidence/TC-01_PASS_d5_05_kpi_leaderboard.png` |

## 4. Lỗi phát hiện & Dọn dữ liệu kiểm thử
- Không phát hiện lỗi chức năng/giao diện chặn nghiệm thu.
- Toàn bộ cơ sở kinh doanh thử nghiệm (`QA Sprint3 1812`), chi nhánh, bản ghi con và 4 tài khoản QA (`qa.cx.*.s3.1812@example.test`) đã được xóa sạch khỏi Supabase sau khi kiểm thử (HTTP 204).
