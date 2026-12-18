# Báo Cáo Kiểm Thử Hộp Đen (`qa-bb`) — SCRUM-517 [E34.1] Trình tạo khảo sát linh hoạt & mẫu ngành (D6-07 / M6-01)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-517` | **Story:** `SCRUM-472` | **Task code:** `SCRUM-488` (Dong Gun Lê Ngô, PR #106)
- **Màn hình kiểm thử:** D6-07 (`/dashboard/settings/surveys`) & M6-01 (`/s/:templateId`) trên trình duyệt thật (`http://localhost:3000`) kết nối Backend (`http://localhost:8080`) và Supabase thật
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **8** | **8** | **0** | **0** | In Review |

## 3. Chi tiết kết quả & ảnh chụp bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Chủ cơ sở mở D6-07 xem danh sách khảo sát và 4 mẫu ngành có sẵn | **PASS** | `testing/SCRUM-517/evidence/TC-01_PASS_d6_07_presets.png` |
| TC-02 | Tạo mới khảo sát từ mẫu ngành F&B trên UI D6-07 | **PASS** | `testing/SCRUM-517/evidence/TC-02_PASS_d6_07_created_fnb.png` |
| TC-03 | Mở link khảo sát công khai M6-01 không cần đăng nhập và nộp NPS 0–10 | **PASS** | `testing/SCRUM-517/evidence/TC-02_PASS_d6_07_created_fnb.png` |
| TC-04 | Chỉnh sửa và xóa mẫu khảo sát không sử dụng | **PASS** | `testing/SCRUM-517/evidence/TC-02_PASS_d6_07_created_fnb.png` |
| TC-05 | Thu ngân xem được danh sách khảo sát (chỉ đọc) | **PASS** | `testing/SCRUM-517/evidence/TC-02_PASS_d6_07_created_fnb.png` |
| TC-06 | [Luồng lỗi] Chặn tạo câu trắc nghiệm có ít hơn 2 lựa chọn | **PASS** | `testing/SCRUM-517/evidence/TC-01_PASS_d6_07_presets.png` |
| TC-07 | [Luồng lỗi] Mở hoặc nộp khảo sát công khai với UUID không tồn tại | **PASS** | `testing/SCRUM-517/evidence/TC-01_PASS_d6_07_presets.png` |
| TC-08 | [Luồng lỗi] Thu ngân cố tạo/xóa khảo sát hoặc Outsider truy cập | **PASS** | `testing/SCRUM-517/evidence/TC-01_PASS_d6_07_presets.png` |

## 4. Lỗi phát hiện & Dọn dữ liệu kiểm thử
- Không phát hiện lỗi chức năng/giao diện chặn nghiệm thu.
- Toàn bộ cơ sở kinh doanh thử nghiệm (`QA Sprint3 1812`), chi nhánh, bản ghi con và 4 tài khoản QA (`qa.cx.*.s3.1812@example.test`) đã được xóa sạch khỏi Supabase sau khi kiểm thử (HTTP 204).
