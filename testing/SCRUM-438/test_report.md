# Báo Cáo Kiểm Thử Hộp Đen (`qa-bb`) — SCRUM-438 [E20.3] Lưu & quản lý tệp ghi âm trong hồ sơ khiếu nại CRM (D4-04 / D4-05)

## 1. Thông tin chung
- **Subtask QA:** `SCRUM-438` | **Story:** `SCRUM-171` | **Task code:** `SCRUM-301` (Dong Gun Lê Ngô, PR #97)
- **Màn hình kiểm thử:** D4-04 / D4-05 (`/dashboard/complaints`) trên trình duyệt thật (`http://localhost:3000`) kết nối Backend (`http://localhost:8080`) và Supabase thật
- **Người kiểm thử:** Đặng Ngọc Châu (`NgokChou`) | **Ngày:** 30/12/2026 (retest trên `dev@aa9ac74`)

## 2. Tổng hợp kết quả
| Tổng test case | PASS | FAIL | BLOCKED | Trạng thái đề xuất |
|---:|---:|---:|---:|---|
| **8** | **8** | **0** | **0** | **Done** (`SCRUM-638` đã được khắc phục hoàn toàn; 8/8 TC PASS trên giao diện thật & Supabase) |

## 3. Chi tiết kết quả & ảnh chụp bằng chứng
| ID | Tên Test Case | Trạng thái | Bằng chứng |
|---|---|---|---|
| TC-01 | Mở màn hình D4-04 Danh sách khiếu nại và chọn hồ sơ để xem phần ghi âm | **PASS** | `testing/SCRUM-438/evidence/TC-01_PASS_d4_04_complaints_voice_list.png` |
| TC-02 | Đính kèm tệp âm thanh `.wav`/`.mp3` hợp lệ kèm thời lượng và bản gỡ băng | **PASS** | `testing/SCRUM-438/evidence/TC-02_05_PASS_d4_05_voice_crm_detail.png` |
| TC-03 | Tải xuống tệp ghi âm đã lưu kèm header an toàn `X-Content-Type-Options: nosniff` | **PASS** | `testing/SCRUM-438/evidence/TC-02_05_PASS_d4_05_voice_crm_detail.png` |
| TC-04 | Gỡ tệp ghi âm khỏi hồ sơ khiếu nại | **PASS** | `testing/SCRUM-438/evidence/TC-02_05_PASS_d4_05_voice_crm_detail.png` |
| TC-05 | Thay thế tệp ghi âm cũ bằng tệp mới trên cùng hồ sơ | **PASS** | `testing/SCRUM-438/evidence/TC-02_05_PASS_d4_05_voice_crm_detail.png` |
| TC-06 | [Luồng lỗi] Chặn tải lên tệp sai định dạng (`.txt`) không phải âm thanh | **PASS** | `testing/SCRUM-437/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-07 | [Luồng lỗi] Chặn thời lượng âm (`durationSeconds = -5`) | **PASS** | `testing/SCRUM-437/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-08 | [Luồng lỗi] Thu ngân (`CS`), người ngoài cơ sở và sai `branchId` bị chặn truy cập tệp ghi âm | **PASS** | `testing/SCRUM-437/evidence/TC-02_03_04_PASS_supabase_api_probe.txt` |

## 4. Xác minh lại lỗi & Dọn dữ liệu kiểm thử
- **SCRUM-638 (Highest — RETEST ĐẠT → Done):** Sau bản vá `aa9ac74` (`database/n6_e31_1_compensation_read_access.sql`) áp dụng lên Supabase, màn hình D4-04 (`Khiếu nại nội bộ`) và D4-05 (`Chi tiết khiếu nại`) tải hoàn toàn sạch lỗi (HTTP 200), hiển thị đầy đủ chip lọc `Có tệp ghi âm (1)`, badge `Có ghi âm`, trình phát âm thanh (HTTP 206), thời lượng `00:18`, 3 nút `Tải tệp ghi âm` / `Thay tệp ghi âm` / `Gỡ tệp ghi âm` và bản gỡ băng tiếng Việt.
- Toàn bộ dữ liệu kiểm thử (`QA Sprint3 Retest 3012`) và các tệp `.wav` tạm đã được xóa sạch khỏi Supabase và thư mục cục bộ sau khi hoàn tất.
