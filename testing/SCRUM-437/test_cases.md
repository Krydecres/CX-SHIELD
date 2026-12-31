# Test Cases Hộp Trắng (`qa-wb`) — SCRUM-437 [E20.3] Lưu & quản lý tệp ghi âm trong hồ sơ khiếu nại CRM (D4-04 / D4-05)

- **Subtask QA:** `SCRUM-437` (Story `SCRUM-171`, Task code `SCRUM-301`, Dev: Dong Gun Lê Ngô, PR #97)
- **Màn hình / Phạm vi:** D4-04 / D4-05 (`/dashboard/complaints`)
- **Người thực hiện:** Đặng Ngọc Châu (`NgokChou`)
- **Ngày cập nhật:** 30/12/2026 (retest trên nhánh `dev` commit `aa9ac74` sau bản vá `SCRUM-638` của Huỳnh Gia Phong)
- **Chuẩn áp dụng:** `docs/Test-Plan-CX-SHIELD-v2.2.docx` (§5.2) & `docs/thong-nhat-thuat-ngu.md`

## Danh sách Test Cases (6 TCs)

| ID | Tên Test Case | Các bước thực hiện | Kết quả mong đợi | Kết quả thực tế | Trạng thái | Bằng chứng |
|---|---|---|---|---|---|---|
| TC-01 | Chạy unit test Backend & Frontend của E20.3 | Chạy `ComplaintVoiceServiceTest` và `complaint_voice_test.dart` | 100% unit test PASS | BE 7/7 PASS, FE 4/4 PASS | **PASS** | `TC-01_PASS_backend_unit_tests.txt, TC-01_PASS_frontend_unit_tests.txt` |
| TC-02 | Kiểm tra validation định dạng tệp, dung lượng và thời lượng âm thanh | Gửi tệp `.txt` (`text/plain`) và `durationSeconds=-5` tới `POST /voice` | Từ chối HTTP 400/415/422 ngay tại service trước khi chạm DB | Từ chối đúng HTTP 400/415 trước khi ghi file | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-03 | Kiểm tra RBAC & chặn truy cập chéo chi nhánh (complaints/download/delete) | Gọi `GET /complaints` bằng `BM` trên CN01 & CN02; `DELETE /voice` bằng `CS`/`OUTSIDER`; `GET /voice/download` sai `branchId` | BM chỉ xem được CN01 (200), bị chặn CN02 (404); CS/Outsider bị chặn 403/404; sai `branchId` nhận 404 | Phân quyền & cô lập RLS chi nhánh (bản vá `SCRUM-638`) hoạt động chính xác | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-04 | Kiểm tra luồng `POST /voice` hợp lệ, tải xuống `X-Content-Type-Options: nosniff`, thay thế và `DELETE /voice` trên Supabase thật | Gọi `GET /complaints`, `GET /complaints/{id}`, `POST /voice` lần 1 (14s), `GET /voice/download`, `POST /voice` lần 2 (22s), kiểm tra `public.feedbacks`, `DELETE /voice`, kiểm tra lại DB | Tất cả trả HTTP 200; header `X-Content-Type-Options: nosniff`; DB cập nhật `voice_record_url` & `voice_duration_seconds` rồi về `null` khi gỡ | Toàn bộ luồng live trên Supabase PASS 100% (`SCRUM-638` đã được khắc phục hoàn toàn bởi `aa9ac74`) | **PASS** | `TC-02_03_04_PASS_supabase_api_probe.txt` |
| TC-05 | Kiểm tra tĩnh Frontend (`flutter analyze`) cho module khiếu nại & widget ghi âm trên D4-04/D4-05 | Chạy `flutter analyze --no-pub` trên `lib/features/complaints` & `test/complaint_voice_test.dart` | 0 lỗi phân tích tĩnh | `No issues found!` | **PASS** | `TC-05_06_PASS_static_analyze.txt` |
| TC-06 | Kiểm tra Postman Collection & rà soát mã nguồn PR #97 + bản vá `aa9ac74` | Rà soát `SCRUM-437_E20_3.postman_collection.json`, PR #97 và `database/n6_e31_1_compensation_read_access.sql` | Collection đủ POST/GET download/DELETE + lỗi; policy `compensation_requests_select_branch_access` giới hạn đọc theo `has_branch_access` | Collection và mã nguồn hoàn chỉnh, an toàn phân quyền theo chi nhánh | **PASS** | `../postman/SCRUM-437_E20_3.postman_collection.json` |
