# Test Cases Hộp Trắng (`qa-wb`) — SCRUM-437 [E20.3] Lưu & quản lý tệp ghi âm trong hồ sơ khiếu nại CRM (D4-04 / D4-05)

- **Subtask QA:** `SCRUM-437` (Story `SCRUM-171`, Task code `SCRUM-301`, Dev: Dong Gun Lê Ngô, PR #97)
- **Màn hình / Phạm vi:** D4-04 / D4-05 (`/dashboard/complaints`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 20/12/2026 (retest trên nhánh `dev` commit `ccbd1e6`)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§5.2) & `docs/thong-nhat-thuat-ngu.md`

## Danh sách Test Cases (6 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E20.3 | Chạy `ComplaintVoiceServiceTest` và `complaint_voice_test.dart` | 100% unit test PASS | BE 7/7 PASS, FE 3/3 PASS | **PASS** | `TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra validation định dạng tệp, dung lượng và thời lượng âm thanh | Gửi tệp `.txt` (`text/plain`) và `durationSeconds=-5` tới `POST /voice` | Từ chối HTTP 400/415/422 ngay tại service trước khi chạm DB | Từ chối đúng HTTP 400/415 trước khi ghi file | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra RBAC & chặn truy cập chéo chi nhánh (download/delete) | Gọi `DELETE /voice` bằng `CS`/`OUTSIDER` và `GET /voice/download` bằng sai `branchId` | CS/Outsider nhận 403/404; sai `branchId` nhận 404 | Chặn phân quyền & cô lập chi nhánh chính xác | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra luồng `POST /voice` hợp lệ và bảo vệ chống path traversal + `X-Content-Type-Options: nosniff` | Rà mã nguồn `ComplaintVoiceService` + gọi probe `POST /voice` trên Supabase | Mã nguồn chuẩn hóa tên file + trả `X-Content-Type-Options: nosniff`; tuy nhiên gọi live trên Supabase vẫn bị chặn 403 (`SQLSTATE 42501: permission denied for table compensation_requests`) do `n6_e31_1_compensation_delivery.sql` `REVOKE ALL FROM authenticated` trong khi `ComplaintRepository.findTickets` chạy bằng `db.user(token)` (SCRUM-638 reopened) | Code E20.3 đúng bảo mật; live probe vẫn bị chặn bởi SCRUM-638 | **BLOCKED** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) cho widget ghi âm trên D4-04/D4-05 | Chạy `flutter analyze --no-pub` | 0 lỗi phân tích tĩnh | 0 issues | **PASS** | `TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #97 | Tạo `SCRUM-437_E20_3.postman_collection.json` và review PR #97 | Collection đủ POST/GET download/DELETE + lỗi; xác nhận E20.3 không tự gây lỗi 502 mà bị ảnh hưởng bởi migration thiếu từ SCRUM-300 | Collection hoàn chỉnh; đã liên kết blocker SCRUM-638 | **PASS** | `../postman/SCRUM-437_E20_3.postman_collection.json` |
