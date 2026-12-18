# Test Cases Hộp Đen (`qa-bb`) — SCRUM-438 [E20.3] Lưu & quản lý tệp ghi âm trong hồ sơ khiếu nại CRM (D4-04 / D4-05)

- **Subtask QA:** `SCRUM-438` (Story `SCRUM-171`, Task code `SCRUM-301`, Dev: Dong Gun Lê Ngô, PR #97)
- **Màn hình / Phạm vi:** D4-04 / D4-05 (`/dashboard/complaints`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 18/12/2026 (ứng dụng chạy thật `:8080` + `:3000` + Supabase thật)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§6 — tối thiểu 8 TC, gồm ≥ 3 luồng lỗi)

## Danh sách Test Cases (8 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Mở màn hình D4-04 Danh sách khiếu nại và chọn hồ sơ để xem phần ghi âm | Đăng nhập `OWNER`, mở D4-04 trên `http://localhost:3000` | Hiển thị danh sách khiếu nại và mở chi tiết D4-05 | Màn D4-04 báo lỗi HTTP 502 do thiếu bảng `compensation_requests` trên Supabase (SCRUM-638) | **BLOCKED** | `TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-02 | Đính kèm tệp âm thanh `.wav`/`.mp3` hợp lệ kèm thời lượng và bản gỡ băng | Tải lên tệp audio hợp lệ từ chi tiết khiếu nại | Lưu thành công, hiện thanh phát lại và thời lượng | Bị chặn bởi SCRUM-638 (API trả 502 khi đọc lại chi tiết khiếu nại) | **BLOCKED** | `TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-03 | Tải xuống tệp ghi âm đã lưu kèm header an toàn `X-Content-Type-Options: nosniff` | Bấm tải tệp ghi âm trên D4-05 / gọi `GET /voice/download` | Trả 200 kèm nội dung audio và header `nosniff` | Bị chặn do chưa đính kèm thành công (SCRUM-638) | **BLOCKED** | `TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-04 | Gỡ tệp ghi âm khỏi hồ sơ khiếu nại | Bấm gỡ tệp (`DELETE /voice`) và kiểm tra UI + DB | Xóa tệp khỏi đĩa và cập nhật `voice_record_url = null` | Bị chặn do chưa đính kèm thành công (SCRUM-638) | **BLOCKED** | `TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-05 | Thay thế tệp ghi âm cũ bằng tệp mới trên cùng hồ sơ | Tải lên tệp mới ghi đè tệp cũ | Tệp cũ được dọn sạch, lưu tệp mới thành công | Bị chặn bởi SCRUM-638 | **BLOCKED** | `TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-06 | [Luồng lỗi] Chặn tải lên tệp sai định dạng (`.txt`) không phải âm thanh | Gửi multipart `malicious.txt` (`text/plain`) | Bị chặn HTTP 400/415 trước khi lưu | Chặn thành công HTTP 400/415 (đã xác minh qua API & Playwright TC-07) | **PASS** | `TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-07 | [Luồng lỗi] Chặn thời lượng âm (`durationSeconds = -5`) | Gửi multipart với `durationSeconds = -5` | Bị chặn HTTP 400/422 | Chặn thành công HTTP 400 (đã xác minh qua API & Playwright TC-07) | **PASS** | `TC-01_BLOCKED_d4_04_502_scrum638.png` |
| TC-08 | [Luồng lỗi] Thu ngân (`CS`), người ngoài cơ sở và sai `branchId` bị chặn truy cập tệp ghi âm | Gọi `DELETE /voice` bằng CS/Outsider và `GET /voice/download` sai chi nhánh | Trả 403/404, không lộ tệp âm thanh | Chặn chính xác 403/404 (đã xác minh qua API & Playwright TC-08) | **PASS** | `TC-01_BLOCKED_d4_04_502_scrum638.png` |
