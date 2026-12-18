# Báo Cáo Kiểm Thử Hộp Đen (`qa-bb`) — SCRUM-438 [E20.3] Lưu & quản lý tệp ghi âm trong hồ sơ khiếu nại CRM (D4-04 / D4-05)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-438` | **Story:** `SCRUM-171` | **Task code:** `SCRUM-301` (Dong Gun Lê Ngô, PR #97)
- **Màn hình kiểm thử:** D4-04 / D4-05 (`/dashboard/complaints`) trên trình duyệt thật (`http://localhost:3000`) kết nối Backend (`http://localhost:8080`) và Supabase thật
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 18/12/2026

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **8** | **3** | **0** | **5** | Blocked (bởi bug Highest SCRUM-638) |

## 3. Chi tiết kết quả & ảnh chụp bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Mở màn hình D4-04 Danh sách khiếu nại và chọn hồ sơ để xem phần ghi âm | **BLOCKED** | `testing/SCRUM-438/evidence/TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-02 | Đính kèm tệp âm thanh `.wav`/`.mp3` hợp lệ kèm thời lượng và bản gỡ băng | **BLOCKED** | `testing/SCRUM-438/evidence/TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-03 | Tải xuống tệp ghi âm đã lưu kèm header an toàn `X-Content-Type-Options: nosniff` | **BLOCKED** | `testing/SCRUM-438/evidence/TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-04 | Gỡ tệp ghi âm khỏi hồ sơ khiếu nại | **BLOCKED** | `testing/SCRUM-438/evidence/TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-05 | Thay thế tệp ghi âm cũ bằng tệp mới trên cùng hồ sơ | **BLOCKED** | `testing/SCRUM-438/evidence/TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-06 | [Luồng lỗi] Chặn tải lên tệp sai định dạng (`.txt`) không phải âm thanh | **PASS** | `testing/SCRUM-438/evidence/TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-07 | [Luồng lỗi] Chặn thời lượng âm (`durationSeconds = -5`) | **PASS** | `testing/SCRUM-438/evidence/TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-08 | [Luồng lỗi] Thu ngân (`CS`), người ngoài cơ sở và sai `branchId` bị chặn truy cập tệp ghi âm | **PASS** | `testing/SCRUM-438/evidence/TC-01_BLOCKED_d4_04_502_scrum638.png` |

## 4. Lỗi phát hiện & Dọn dữ liệu kiểm thử
- SCRUM-638 (Highest — Blocker): Màn hình D4-04 danh sách/chi tiết khiếu nại trả HTTP 502 (`relation "compensation_requests" does not exist`) trên Supabase thật, chặn toàn bộ luồng mở hồ sơ khiếu nại và đính kèm/phát/gỡ tệp ghi âm trên UI.
- Toàn bộ cơ sở kinh doanh thử nghiệm (`QA Sprint3 1812`), chi nhánh, bản ghi con và 4 tài khoản QA (`qa.cx.*.s3.1812@example.test`) đã được xóa sạch khỏi Supabase sau khi kiểm thử (HTTP 204).
